import http from 'k6/http';
import { check } from 'k6';
import { Counter, Rate, Trend } from 'k6/metrics';
import { SharedArray } from 'k6/data';

export const SUMMARY_TREND_STATS = ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)', 'p(99.9)'];
const DEFAULT_EXPECTED_STATUSES = [200, 201, 204, 400, 404, 409, 503];

export function loadTokens(arrayName, envKey, validateFn) {
  return new SharedArray(arrayName, () => {
    const filePath = __ENV[envKey];
    if (!filePath) {
      throw new Error(`${envKey} environment variable is required`);
    }
    const parsed = JSON.parse(open(filePath));
    if (validateFn) {
      validateFn(parsed);
    }
    return [parsed];
  });
}

function authParams(token, endpoint, extraHeaders) {
  const headers = {
    'Content-Type': 'application/json',
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  if (extraHeaders && typeof extraHeaders === 'object') {
    for (const [key, value] of Object.entries(extraHeaders)) {
      if (value !== undefined && value !== null) {
        headers[key] = String(value);
      }
    }
  }
  return {
    headers,
    tags: { endpoint },
  };
}

function parseJsonBody(res) {
  if (res.status === 204 || !res.body) {
    return null;
  }
  try {
    return res.json();
  } catch (_) {
    return null;
  }
}

function hasRetryAfterHeader(res) {
  if (!res.headers) {
    return false;
  }
  const value = res.headers['Retry-After'] || res.headers['retry-after'];
  return value !== undefined && value !== null && String(value).trim().length > 0;
}

function hasNoStoreCacheControl(res) {
  if (!res.headers) {
    return false;
  }
  const value = res.headers['Cache-Control'] || res.headers['cache-control'];
  return value !== undefined && value !== null && String(value).toLowerCase().includes('no-store');
}

function metricCount(metrics, name) {
  const m = metrics[name];
  return m && m.values ? Number(m.values.count || 0) : 0;
}

function roundNum(value, decimals = 3) {
  if (value === null || value === undefined || Number.isNaN(Number(value))) {
    return 0.0;
  }
  const factor = 10 ** decimals;
  return Math.round(Number(value) * factor) / factor;
}

export function createCollector({
  experimentId,
  round,
  profile,
  baseUrl,
  summaryPath = 'http_metrics.json',
  endpointDefs,
  errorMap,
  extraCounters = [],
  expectedStatuses = DEFAULT_EXPECTED_STATUSES,
  internalErrorMetric = 'err_500_internal',
}) {
  const expectedStatusSet = new Set(expectedStatuses);
  http.setResponseCallback(http.expectedStatuses(...expectedStatuses));

  const txSuccess = new Counter('tx_success_total');
  const txRejectedExpected = new Counter('tx_rejected_expected_total');
  const txUnknownError = new Counter('tx_unknown_error_total');
  const internalErrorCounter = new Counter(internalErrorMetric);

  const errorCounters = Object.fromEntries(
    Object.entries(errorMap).map(([pair, cfg]) => [pair, new Counter(cfg.metric)])
  );
  const extraCounterMap = Object.fromEntries(
    extraCounters.map((cfg) => [cfg.name, { key: cfg.name, metric: cfg.metric, counter: new Counter(cfg.metric) }])
  );
  const allCounters = [
    txSuccess,
    txRejectedExpected,
    txUnknownError,
    internalErrorCounter,
    ...Object.values(errorCounters),
    ...Object.values(extraCounterMap).map((c) => c.counter),
  ];

  const endpoints = Object.keys(endpointDefs);
  const epMetrics = Object.fromEntries(
    endpoints.map((ep) => [
      ep,
      {
        durationName: `ep_${ep}_duration`,
        httpFailName: `ep_${ep}_http_fail`,
        checkOkName: `ep_${ep}_check_ok`,
        duration: new Trend(`ep_${ep}_duration`, true),
        httpFail: new Rate(`ep_${ep}_http_fail`),
        checkOk: new Rate(`ep_${ep}_check_ok`),
      },
    ])
  );

  function classifyAndCheck(res, ep) {
    const def = endpointDefs[ep];
    if (!def) {
      throw new Error(`Unknown endpoint definition: ${ep}`);
    }
    const okStatuses = def.ok || [];
    const bizKeys = def.biz || [];
    const protectKeys = def.protect || [];
    const body = parseJsonBody(res);
    const code = body && typeof body.code === 'string' ? body.code : null;
    const exactPair = `${res.status}:${code || ''}`;
    const wildcardPair = `${res.status}:*`;
    const matchedKey = errorMap[exactPair] ? exactPair : (errorMap[wildcardPair] ? wildcardPair : null);
    const errCfg = matchedKey ? errorMap[matchedKey] : null;
    let contractOk = false;

    if (okStatuses.includes(res.status)) {
      txSuccess.add(1);
      contractOk = def.validateOk ? Boolean(def.validateOk(body, res)) : true;
    } else if (errCfg && errCfg.kind === 'biz' && bizKeys.includes(matchedKey)) {
      txRejectedExpected.add(1);
      errorCounters[matchedKey].add(1);
      contractOk = true;
    } else if (errCfg && errCfg.kind === 'protect' && protectKeys.includes(matchedKey)) {
      txRejectedExpected.add(1);
      errorCounters[matchedKey].add(1);
      const needsRetryAfter = errCfg.requireRetryAfter !== false;
      contractOk = (!needsRetryAfter || hasRetryAfterHeader(res)) && hasNoStoreCacheControl(res);
    } else if (errCfg && errCfg.kind === 'db') {
      txRejectedExpected.add(1);
      errorCounters[matchedKey].add(1);
      contractOk = res.status !== 503 || hasRetryAfterHeader(res);
    } else if (errCfg && errCfg.kind === 'gateway') {
      errorCounters[matchedKey].add(1);
      txUnknownError.add(1);
      contractOk = false;
    } else if (res.status === 500) {
      internalErrorCounter.add(1);
      txUnknownError.add(1);
      contractOk = false;
    } else {
      txUnknownError.add(1);
      contractOk = false;
    }

    const epMetric = epMetrics[ep];
    epMetric.duration.add(res.timings ? res.timings.duration : 0, { endpoint: ep });
    epMetric.httpFail.add(!expectedStatusSet.has(res.status), { endpoint: ep });
    epMetric.checkOk.add(contractOk, { endpoint: ep });

    check(res, { [`${ep} valid RFC 9110 contract`]: () => contractOk }, { endpoint: ep });
    return { status: res.status, code, body, headers: res.headers || {} };
  }

  function serializePayload(payload) {
    if (payload === null || payload === undefined) {
      return null;
    }
    return typeof payload === 'string' ? payload : JSON.stringify(payload);
  }

  function call(ep, url, payload, token, extraHeaders) {
    const def = endpointDefs[ep];
    if (!def) {
      throw new Error(`Unknown endpoint definition: ${ep}`);
    }
    const bodyStr = serializePayload(payload);
    const res = http.request(def.method, url, bodyStr, authParams(token, ep, extraHeaders));
    return classifyAndCheck(res, ep);
  }

  function batch(items) {
    const requests = items.map(([ep, url, payload, token, extraHeaders]) => {
      const def = endpointDefs[ep];
      if (!def) {
        throw new Error(`Unknown endpoint definition: ${ep}`);
      }
      return [
        def.method,
        url,
        serializePayload(payload),
        authParams(token, ep, extraHeaders),
      ];
    });
    const responses = http.batch(requests);
    return responses.map((res, i) => classifyAndCheck(res, items[i][0]));
  }

  function initCounters() {
    for (const counter of allCounters) {
      counter.add(0);
    }
  }

  function inc(extraName, amount = 1) {
    const entry = extraCounterMap[extraName];
    if (!entry) {
      throw new Error(`Unknown extra counter: ${extraName}`);
    }
    entry.counter.add(amount);
  }

  function buildSummary(data) {
    const metrics = data.metrics || {};
    const droppedIterations = metricCount(metrics, 'dropped_iterations');

    const endpointsReport = {};
    for (const ep of endpoints) {
      const mDef = epMetrics[ep];
      const durVals = (metrics[mDef.durationName] && metrics[mDef.durationName].values) || {};
      const failVals = (metrics[mDef.httpFailName] && metrics[mDef.httpFailName].values) || {};
      const checkVals = (metrics[mDef.checkOkName] && metrics[mDef.checkOkName].values) || {};
      const checkPasses = Number(checkVals.passes || 0);
      const checkFails = Number(checkVals.fails || 0);
      const count = checkPasses + checkFails;

      endpointsReport[ep] = {
        count,
        p95_ms: roundNum(durVals['p(95)']),
        p99_ms: roundNum(durVals['p(99)']),
        p999_ms: roundNum(durVals['p(99.9)']),
        http_fail_rate: roundNum(failVals.rate, 6),
        check_pass_rate: roundNum(count > 0 ? checkPasses / count : 1.0, 6),
      };
    }

    const byErrorCode = Object.fromEntries(
      Object.values(errorMap).map((cfg) => [cfg.key, metricCount(metrics, cfg.metric)])
    );
    byErrorCode['500_INTERNAL_ERROR'] = metricCount(metrics, internalErrorMetric);

    const counters = {
      tx_success_total: metricCount(metrics, 'tx_success_total'),
      tx_rejected_expected_total: metricCount(metrics, 'tx_rejected_expected_total'),
      tx_unknown_error_total: metricCount(metrics, 'tx_unknown_error_total'),
    };
    for (const extra of extraCounters) {
      counters[extra.name] = metricCount(metrics, extra.metric);
    }
    counters.by_error_code = byErrorCode;

    const report = {
      dropped_iterations: droppedIterations,
      counters,
      endpoints: endpointsReport,
      meta: {
        round,
        profile,
        base_url: baseUrl,
        http_reqs_total: metricCount(metrics, 'http_reqs'),
      },
    };

    const extraLine = extraCounters.map((c) => ` ${c.name}=${counters[c.name]}`).join('');
    const summaryLines = [
      `[${experimentId} k6] round=${round} profile=${profile} dropped=${droppedIterations} reqs=${report.meta.http_reqs_total}`,
      `  tx: ok=${counters.tx_success_total} expected_rej=${counters.tx_rejected_expected_total} unknown=${counters.tx_unknown_error_total}${extraLine}`,
    ];

    return {
      [summaryPath]: JSON.stringify(report, null, 2),
      stdout: `${summaryLines.join('\n')}\n`,
    };
  }

  return { initCounters, inc, call, batch, buildSummary };
}
