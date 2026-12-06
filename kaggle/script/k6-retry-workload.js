import http from "k6/http";
import { check, sleep } from "k6";
import { Counter, Rate, Trend } from "k6/metrics";

/**
 * ByteMe Phase 2 — Azure Retry Workload & Reusable Client Retry Helpers (T1.7 / V5)
 *
 * Implements Shared Contract 6.5:
 *  - Cancel immediately on non-transient 4xx business errors (400/401/403/404/409 business)
 *  - Retry immediately (max 1 time) on transient network errors (status === 0) for idempotent calls
 *  - Retry after delay with Retry-After (for 429/503) or Exponential Backoff + Full Jitter (502/504/409 CONCURRENT_UPDATE)
 *  - Enforce client Retry Budget <= 20% to prevent Retry Storms (V5)
 */

export const DEFAULT_RETRY_CONFIG = {
  baseUrl: __ENV.BASE_URL || "http://localhost:8080",
  maxAttempts: Number(__ENV.RETRY_MAX_ATTEMPTS || 3),
  baseDelayMs: Number(__ENV.RETRY_BASE_DELAY_MS || 50),
  maxDelayMs: Number(__ENV.RETRY_MAX_DELAY_MS || 500),
  retryBudgetRatio: Number(__ENV.RETRY_BUDGET_RATIO || 0.20),
  retryBudgetMinRetries: Number(__ENV.RETRY_BUDGET_MIN_RETRIES || 5),
};

export function createRetryMetrics() {
  return {
    retryAmplification: new Rate("byteme_retry_amplification"),
    duplicateOrders: new Counter("byteme_duplicate_orders"),
    retryAfterHonored: new Rate("byteme_retry_after_honored"),
    clientRetryAttempts: new Counter("byteme_client_retry_attempts"),
    clientRetryBudgetRejected: new Counter("byteme_client_retry_budget_rejected"),
    client4xxCanceled: new Counter("byteme_client_4xx_canceled"),
    http2xx: new Counter("byteme_http_2xx"),
    http409: new Counter("byteme_http_409"),
    http429: new Counter("byteme_http_429"),
    http503: new Counter("byteme_http_503"),
    http5xx: new Counter("byteme_http_5xx"),
    retryLatencyMs: new Trend("byteme_retry_latency_ms"),
  };
}

const SHARED_METRICS = createRetryMetrics();

export function createRetryBudget(
  maxRatio = DEFAULT_RETRY_CONFIG.retryBudgetRatio,
  minRetries = DEFAULT_RETRY_CONFIG.retryBudgetMinRetries
) {
  return {
    maxRatio: Math.max(0, maxRatio),
    minRetries: Math.max(0, minRetries),
    logicalRequests: 0,
    retries: 0,
    recordLogicalRequest() {
      this.logicalRequests += 1;
    },
    canRetry() {
      const allowedByRatio = Math.floor(this.logicalRequests * this.maxRatio);
      const allowed = Math.max(this.minRetries, allowedByRatio);
      return this.retries < allowed;
    },
    consumeRetry() {
      if (!this.canRetry()) {
        return false;
      }
      this.retries += 1;
      return true;
    },
  };
}

const VU_BUDGET = createRetryBudget();

export function parseRetryAfterSeconds(response) {
  if (!response || !response.headers) {
    return 0;
  }
  const raw = response.headers["Retry-After"] || response.headers["retry-after"];
  if (!raw) {
    return 0;
  }
  const parsed = Number.parseFloat(String(raw).trim());
  return Number.isFinite(parsed) && parsed > 0 ? parsed : 0;
}

export function computeBackoffSeconds(
  retryNumber,
  baseDelayMs = DEFAULT_RETRY_CONFIG.baseDelayMs,
  maxDelayMs = DEFAULT_RETRY_CONFIG.maxDelayMs
) {
  const safeBase = Math.max(0, baseDelayMs);
  const safeCap = Math.max(safeBase, maxDelayMs);
  const expMs = Math.min(safeCap, safeBase * Math.pow(2, Math.max(0, retryNumber - 1)));
  // Full Jitter: random uniform in [0, expMs]
  return (Math.random() * expMs) / 1000.0;
}

function safeJsonBody(response) {
  if (!response || !response.body) {
    return null;
  }
  try {
    return JSON.parse(response.body);
  } catch (_) {
    return null;
  }
}

function classifyOutcome(response, idempotent) {
  if (!response) {
    return idempotent ? "RETRY_IMMEDIATELY" : "CANCEL";
  }
  const status = response.status;
  if (status === 0) {
    return idempotent ? "RETRY_IMMEDIATELY" : "CANCEL";
  }
  if (status >= 200 && status < 400) {
    return "SUCCESS";
  }
  if (status === 429 || status === 503) {
    return "RETRY_AFTER_HEADER";
  }
  if (status === 502 || status === 504) {
    return idempotent ? "RETRY_BACKOFF" : "CANCEL";
  }
  if (status === 409) {
    const body = safeJsonBody(response);
    if (body && body.code === "CONCURRENT_UPDATE" && idempotent) {
      return "RETRY_BACKOFF";
    }
    return "CANCEL";
  }
  if (status >= 400 && status < 500) {
    return "CANCEL";
  }
  return "CANCEL";
}

function recordStatusMetrics(metrics, response) {
  if (!response) {
    metrics.http5xx.add(1);
    return;
  }
  const s = response.status;
  if (s >= 200 && s < 300) {
    metrics.http2xx.add(1);
  } else if (s === 409) {
    metrics.http409.add(1);
  } else if (s === 429) {
    metrics.http429.add(1);
  } else if (s === 503) {
    metrics.http503.add(1);
  } else if (s >= 500 || s === 0) {
    metrics.http5xx.add(1);
  }
  if (response.timings && typeof response.timings.duration === "number") {
    metrics.retryLatencyMs.add(response.timings.duration);
  }
}

/**
 * Executes an HTTP request factory following Azure Retry Pattern rules.
 */
export function executeWithAzureRetry(requestFn, options = {}) {
  const maxAttempts = Math.max(1, options.maxAttempts || DEFAULT_RETRY_CONFIG.maxAttempts);
  const baseDelayMs = options.baseDelayMs ?? DEFAULT_RETRY_CONFIG.baseDelayMs;
  const maxDelayMs = options.maxDelayMs ?? DEFAULT_RETRY_CONFIG.maxDelayMs;
  const idempotent = Boolean(options.idempotent);
  const budget = options.budget || VU_BUDGET;
  const metrics = options.metrics || SHARED_METRICS;

  budget.recordLogicalRequest();
  let immediateRetriesUsed = 0;
  let lastResponse = null;

  for (let attempt = 1; attempt <= maxAttempts; attempt++) {
    metrics.retryAmplification.add(attempt > 1);
    lastResponse = requestFn(attempt);
    recordStatusMetrics(metrics, lastResponse);

    const decision = classifyOutcome(lastResponse, idempotent);
    if (decision === "SUCCESS") {
      return { response: lastResponse, attempts: attempt, retried: attempt > 1, canceled: false, budgetRejected: false };
    }
    if (decision === "CANCEL") {
      if (lastResponse && lastResponse.status >= 400 && lastResponse.status < 500) {
        metrics.client4xxCanceled.add(1);
      }
      return { response: lastResponse, attempts: attempt, retried: attempt > 1, canceled: true, budgetRejected: false };
    }
    if (attempt >= maxAttempts) {
      return { response: lastResponse, attempts: attempt, retried: attempt > 1, canceled: false, budgetRejected: false };
    }
    if (!budget.consumeRetry()) {
      metrics.clientRetryBudgetRejected.add(1);
      return { response: lastResponse, attempts: attempt, retried: attempt > 1, canceled: false, budgetRejected: true };
    }

    metrics.clientRetryAttempts.add(1);

    if (decision === "RETRY_IMMEDIATELY" && immediateRetriesUsed === 0) {
      immediateRetriesUsed += 1;
      continue;
    }

    let waitSeconds = computeBackoffSeconds(attempt, baseDelayMs, maxDelayMs);
    if (decision === "RETRY_AFTER_HEADER") {
      const retryAfter = parseRetryAfterSeconds(lastResponse);
      if (retryAfter > 0) {
        waitSeconds = Math.max(retryAfter, waitSeconds);
      }
      metrics.retryAfterHonored.add(waitSeconds >= retryAfter);
    }
    if (waitSeconds > 0) {
      sleep(waitSeconds);
    }
  }

  return { response: lastResponse, attempts: maxAttempts, retried: true, canceled: false, budgetRejected: false };
}

export const options = {
  scenarios: {
    menu_read_retry: {
      executor: "ramping-vus",
      exec: "menuReadRetry",
      startVUs: 5,
      stages: [
        { duration: "15s", target: 20 },
        { duration: "30s", target: 50 },
        { duration: "15s", target: 0 },
      ],
    },
    idempotent_checkout_replay: {
      executor: "constant-vus",
      exec: "idempotentCheckoutReplay",
      vus: 10,
      duration: "45s",
    },
    auth_retry_after_probe: {
      executor: "constant-vus",
      exec: "authRetryAfterProbe",
      vus: 15,
      duration: "45s",
    },
    non_retryable_cancel: {
      executor: "constant-vus",
      exec: "nonRetryableCancel",
      vus: 2,
      duration: "30s",
    },
  },
  thresholds: {
    byteme_retry_amplification: ["rate<=0.20"],
    byteme_duplicate_orders: ["count==0"],
    byteme_retry_after_honored: ["rate==1.0"],
  },
};

export function setup() {
  const baseUrl = DEFAULT_RETRY_CONFIG.baseUrl;
  const loginRes = http.post(
    `${baseUrl}/api/auth/token`,
    JSON.stringify({
      email: "an.customer@byteme.example",
      password: "ByteMeDemo!2026",
    }),
    { headers: { "Content-Type": "application/json" } }
  );
  const token = loginRes.status === 200 ? JSON.parse(loginRes.body).accessToken : null;
  return { baseUrl, token };
}

export function menuReadRetry(data) {
  const baseUrl = (data && data.baseUrl) || DEFAULT_RETRY_CONFIG.baseUrl;
  const result = executeWithAzureRetry(
    () => http.get(`${baseUrl}/api/foods?categoryId=1`),
    { idempotent: true }
  );
  check(result.response, {
    "GET /api/foods returns 200": (r) => r && r.status === 200,
  });
  sleep(0.1);
}

export function idempotentCheckoutReplay(data) {
  if (!data || !data.token) {
    sleep(0.2);
    return;
  }
  const baseUrl = data.baseUrl;
  const idemKey = `k6-retry-${__VU}-${__ITER}`;
  const headers = {
    "Content-Type": "application/json",
    Authorization: `Bearer ${data.token}`,
  };

  // Ensure cart has an item with large seed stock (foodId=11, stock=100) before checkout.
  http.post(
    `${baseUrl}/api/cart/items`,
    JSON.stringify({ foodId: 11, quantity: 1 }),
    { headers }
  );

  const checkoutPayload = JSON.stringify({
    orderType: "DINE_IN",
    tableNumber: `B${String((__VU % 9) + 1).padStart(2, "0")}`,
    paymentMethod: "CASH",
    note: "k6 retry workload idempotency check",
  });

  const checkoutHeaders = Object.assign({}, headers, { "Idempotency-Key": idemKey });
  const first = executeWithAzureRetry(
    () => http.post(`${baseUrl}/api/orders`, checkoutPayload, { headers: checkoutHeaders }),
    { idempotent: true }
  );

  if (first.response && first.response.status === 201) {
    const firstOrder = safeJsonBody(first.response);
    // Simulate client timeout after server commit and replay with the same Idempotency-Key.
    const replay = executeWithAzureRetry(
      () => http.post(`${baseUrl}/api/orders`, checkoutPayload, { headers: checkoutHeaders }),
      { idempotent: true }
    );
    const replayOrder = safeJsonBody(replay.response);
    const sameOrder = Boolean(firstOrder && replayOrder && firstOrder.id === replayOrder.id);
    if (!sameOrder && replay.response && replay.response.status === 201) {
      SHARED_METRICS.duplicateOrders.add(1);
    }
    check(replay.response, {
      "Idempotent replay returns 201 with same order.id": (r) => r && r.status === 201 && sameOrder,
    });
  }
  sleep(0.2);
}

export function authRetryAfterProbe(data) {
  const baseUrl = (data && data.baseUrl) || DEFAULT_RETRY_CONFIG.baseUrl;
  const result = executeWithAzureRetry(
    () =>
      http.post(
        `${baseUrl}/api/auth/token`,
        JSON.stringify({
          email: "binh.customer@byteme.example",
          password: "ByteMeDemo!2026",
        }),
        { headers: { "Content-Type": "application/json" } }
      ),
    { idempotent: true }
  );
  check(result.response, {
    "Auth probe returns controlled status (200/429/503)": (r) =>
      r && (r.status === 200 || r.status === 429 || r.status === 503),
  });
  sleep(0.1);
}

export function nonRetryableCancel(data) {
  const baseUrl = (data && data.baseUrl) || DEFAULT_RETRY_CONFIG.baseUrl;
  // Intentionally hit a non-existent food ID (404) — Azure Cancel rule must perform 0 retries.
  const result = executeWithAzureRetry(
    () => http.get(`${baseUrl}/api/foods/999999`),
    { idempotent: true }
  );
  check(result, {
    "4xx error canceled immediately without retry": (res) =>
      res.canceled === true && res.attempts === 1 && res.response.status === 404,
  });
  sleep(0.2);
}

export default function (data) {
  menuReadRetry(data);
}

function metricCount(data, name) {
  return data.metrics && data.metrics[name] && data.metrics[name].values
    ? data.metrics[name].values.count || 0
    : 0;
}

export function handleSummary(data) {
  const c2xx = metricCount(data, "byteme_http_2xx");
  const c409 = metricCount(data, "byteme_http_409");
  const c429 = metricCount(data, "byteme_http_429");
  const c503 = metricCount(data, "byteme_http_503");
  const c5xx = metricCount(data, "byteme_http_5xx");
  const retries = metricCount(data, "byteme_client_retry_attempts");
  const budgetRejected = metricCount(data, "byteme_client_retry_budget_rejected");
  const duplicates = metricCount(data, "byteme_duplicate_orders");
  const ampRate =
    data.metrics && data.metrics.byteme_retry_amplification && data.metrics.byteme_retry_amplification.values
      ? data.metrics.byteme_retry_amplification.values.rate || 0
      : 0;

  const summary = [
    "=== ByteMe k6 Retry Workload Summary (T1.7 / V5) ===",
    `2xx=${c2xx} | 409=${c409} | 429=${c429} | 503=${c503} | 5xx=${c5xx}`,
    `ClientRetries=${retries} | BudgetRejected=${budgetRejected} | RetryAmplificationRate=${(ampRate * 100).toFixed(2)}% | DuplicateOrders=${duplicates}`,
  ].join("\n");

  return {
    stdout: `${summary}\n`,
  };
}
