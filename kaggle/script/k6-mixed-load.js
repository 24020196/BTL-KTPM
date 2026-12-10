import http from "k6/http";
import { check, sleep } from "k6";
import { Counter, Rate, Trend } from "k6/metrics";
import {
  DEFAULT_RETRY_CONFIG,
  executeWithAzureRetry,
  idempotentCheckoutReplay,
  nonRetryableCancel,
} from "./k6-retry-workload.js";

/**
 * ByteMe Phase 2 — Mixed-Load k6 Suite & Segregated Reporting Framework (T3.6 / V1 / V4 / V5)
 *
 * Integrates TV1's Azure Retry Workload helpers (k6-retry-workload.js) with:
 *  1. menu_read           : GET /api/foods, /api/foods?categoryId=, /api/foods/{id} (primary read path)
 *  2. menu_search         : GET /api/foods/search?q=...
 *  3. checkout_contention : POST /api/cart/items -> POST /api/orders with Idempotency-Key + contention
 *  4. idempotent_replay   : Reused from TV1 k6-retry-workload.js (verifies 0 duplicate orders)
 *  5. auth_flood          : Burst POST /api/auth/token & /api/auth/register triggering 429 & 503 AUTH_BUSY
 *  6. non_retryable_4xx   : Reused from TV1 k6-retry-workload.js (verifies 0 retries on 4xx)
 *  7. employee_ops        : GET /api/orders?status=PENDING (verifies EMPLOYEE headroom under load)
 *  8. admin_ops           : GET /actuator/metrics/... (verifies ADMIN pool & bulkhead visibility)
 *
 * Environment variables:
 *  - BASE_URL         : Target Gatekeeper/Backend URL (default: http://localhost:8080)
 *  - PROFILE          : "full" (default, 50->200->500 VUs matching Phase 1) or "smoke" (fast ~25s check)
 *  - WRITE_REPORT     : "true" to also write Markdown & JSON summary files
 *  - REPORT_MD_PATH   : Custom path for Markdown report (default: k6-mixed-load-report.md)
 *  - REPORT_JSON_PATH : Custom path for JSON report (default: k6-mixed-load-summary.json)
 */

const PROFILE = (__ENV.PROFILE || "full").toLowerCase();

const MIXED_METRICS = {
  menuReadDuration: new Trend("byteme_menu_read_duration", true),
  menuSearchDuration: new Trend("byteme_menu_search_duration", true),
  checkoutDuration: new Trend("byteme_checkout_duration", true),
  opsDuration: new Trend("byteme_ops_duration", true),
  validReqDuration: new Trend("byteme_valid_req_duration", true),
  menuReadOk: new Rate("byteme_menu_read_ok"),
  opsOk: new Rate("byteme_ops_ok"),
  auth2xx: new Counter("byteme_auth_2xx"),
  auth429Limited: new Counter("byteme_auth_429_limited"),
  auth503Busy: new Counter("byteme_auth_503_busy"),
  bulkhead503Overloaded: new Counter("byteme_bulkhead_503_overloaded"),
  checkout409Business: new Counter("byteme_checkout_409_business"),
  unexpected5xx: new Counter("byteme_unexpected_5xx"),
};

const CATEGORIES = [1, 2, 3, 4, 5, 6];
const FALLBACK_ACTIVE_FOOD_IDS = [1, 2, 3, 4, 5, 7, 8, 9, 10, 11, 13, 14, 15, 16, 17, 18];
const SEARCH_TERMS = ["pho", "bun", "com", "banh", "tra", "ca phe", "chay"];
const CONTENTION_FOOD_IDS = [1, 2, 3, 7, 11];

function buildScenarios(profile) {
  if (profile === "smoke") {
    return {
      menu_read: {
        executor: "constant-vus",
        exec: "menuRead",
        vus: 10,
        duration: "20s",
      },
      menu_search: {
        executor: "constant-vus",
        exec: "menuSearch",
        vus: 3,
        duration: "20s",
      },
      checkout_contention: {
        executor: "constant-vus",
        exec: "checkoutContention",
        vus: 4,
        duration: "20s",
      },
      idempotent_replay: {
        executor: "constant-vus",
        exec: "idempotentReplay",
        vus: 2,
        duration: "20s",
      },
      auth_flood: {
        executor: "constant-vus",
        exec: "authFlood",
        vus: 5,
        duration: "20s",
      },
      non_retryable_4xx: {
        executor: "constant-vus",
        exec: "nonRetryable4xx",
        vus: 1,
        duration: "15s",
      },
      employee_ops: {
        executor: "constant-vus",
        exec: "employeeOps",
        vus: 2,
        duration: "20s",
      },
      admin_ops: {
        executor: "constant-vus",
        exec: "adminOps",
        vus: 1,
        duration: "20s",
      },
    };
  }

  // Default "full" profile: scales 50 -> 200 -> 500 total VUs to match Phase 1 Kaggle baseline.
  return {
    menu_read: {
      executor: "ramping-vus",
      exec: "menuRead",
      startVUs: 30,
      stages: [
        { duration: "30s", target: 30 },
        { duration: "45s", target: 120 },
        { duration: "60s", target: 300 },
        { duration: "30s", target: 300 },
        { duration: "15s", target: 0 },
      ],
    },
    menu_search: {
      executor: "ramping-vus",
      exec: "menuSearch",
      startVUs: 5,
      stages: [
        { duration: "30s", target: 5 },
        { duration: "45s", target: 20 },
        { duration: "60s", target: 50 },
        { duration: "30s", target: 50 },
        { duration: "15s", target: 0 },
      ],
    },
    checkout_contention: {
      executor: "ramping-vus",
      exec: "checkoutContention",
      startVUs: 5,
      stages: [
        { duration: "30s", target: 5 },
        { duration: "45s", target: 20 },
        { duration: "60s", target: 50 },
        { duration: "30s", target: 50 },
        { duration: "15s", target: 0 },
      ],
    },
    idempotent_replay: {
      executor: "constant-vus",
      exec: "idempotentReplay",
      vus: 20,
      duration: "165s",
    },
    auth_flood: {
      executor: "ramping-vus",
      exec: "authFlood",
      startVUs: 5,
      stages: [
        { duration: "30s", target: 10 },
        { duration: "45s", target: 40 },
        { duration: "60s", target: 75 },
        { duration: "30s", target: 75 },
        { duration: "15s", target: 0 },
      ],
    },
    non_retryable_4xx: {
      executor: "constant-vus",
      exec: "nonRetryable4xx",
      vus: 5,
      duration: "150s",
    },
    employee_ops: {
      executor: "constant-vus",
      exec: "employeeOps",
      vus: 6,
      duration: "165s",
    },
    admin_ops: {
      executor: "constant-vus",
      exec: "adminOps",
      vus: 2,
      duration: "165s",
    },
  };
}

export const options = {
  summaryTrendStats: ["avg", "min", "med", "max", "p(90)", "p(95)", "p(99)"],
  scenarios: buildScenarios(PROFILE),
  thresholds: {
    byteme_menu_read_duration: ["p(95)<500", "p(99)<1200"],
    byteme_ops_duration: ["p(95)<500", "p(99)<1200"],
    byteme_valid_req_duration: ["p(95)<500", "p(99)<1200"],
    byteme_menu_read_ok: ["rate>=0.99"],
    byteme_ops_ok: ["rate>=0.99"],
    byteme_retry_amplification: ["rate<=0.20"],
    byteme_duplicate_orders: ["count==0"],
    byteme_retry_after_honored: ["rate==1.0"],
    byteme_unexpected_5xx: ["count==0"],
  },
};

function safeJson(response) {
  if (!response || !response.body) {
    return null;
  }
  try {
    return JSON.parse(response.body);
  } catch (_) {
    return null;
  }
}

function loginCustomer(baseUrl, email) {
  const res = http.post(
    `${baseUrl}/api/auth/token`,
    JSON.stringify({ email, password: "ByteMeDemo!2026" }),
    { headers: { "Content-Type": "application/json" } }
  );
  if (res.status !== 200) {
    return null;
  }
  const body = safeJson(res);
  return body ? body.accessToken : null;
}

function recordUnexpected5xx(response) {
  if (!response) {
    MIXED_METRICS.unexpected5xx.add(1);
    return;
  }
  if (response.status === 0 || (response.status >= 500 && response.status !== 503)) {
    MIXED_METRICS.unexpected5xx.add(1);
  }
}

export function setup() {
  const baseUrl = DEFAULT_RETRY_CONFIG.baseUrl;
  const replayToken = loginCustomer(baseUrl, "an.customer@byteme.example");
  const contentionToken = loginCustomer(baseUrl, "chi.customer@byteme.example");
  const employeeToken = loginCustomer(baseUrl, "huong.employee@byteme.example");
  const adminToken = loginCustomer(baseUrl, "admin@byteme.example");

  let foodIds = FALLBACK_ACTIVE_FOOD_IDS;
  const menuRes = http.get(`${baseUrl}/api/foods`);
  if (menuRes.status === 200) {
    const parsed = safeJson(menuRes);
    if (Array.isArray(parsed) && parsed.length > 0) {
      foodIds = parsed.map((f) => f.id).filter((id) => Number.isInteger(id));
    }
  }

  return {
    baseUrl,
    token: replayToken,
    contentionToken: contentionToken || replayToken,
    employeeToken,
    adminToken,
    foodIds,
  };
}

export function menuRead(data) {
  const baseUrl = (data && data.baseUrl) || DEFAULT_RETRY_CONFIG.baseUrl;
  const foodIds = (data && data.foodIds && data.foodIds.length > 0) ? data.foodIds : FALLBACK_ACTIVE_FOOD_IDS;

  const choice = (__VU + __ITER) % 3;
  let url;
  if (choice === 0) {
    url = `${baseUrl}/api/foods`;
  } else if (choice === 1) {
    const categoryId = CATEGORIES[(__VU + __ITER) % CATEGORIES.length];
    url = `${baseUrl}/api/foods?categoryId=${categoryId}`;
  } else {
    const foodId = foodIds[(__VU + __ITER) % foodIds.length];
    url = `${baseUrl}/api/foods/${foodId}`;
  }

  const result = executeWithAzureRetry(() => http.get(url), { idempotent: true });
  const res = result.response;
  const ok = Boolean(res && res.status === 200);
  MIXED_METRICS.menuReadOk.add(ok);
  if (res && res.timings) {
    MIXED_METRICS.menuReadDuration.add(res.timings.duration);
    if (ok) {
      MIXED_METRICS.validReqDuration.add(res.timings.duration);
    }
  }
  recordUnexpected5xx(res);
  check(res, { "menu_read returns 200": (r) => r && r.status === 200 });
  sleep(0.05);
}

export function menuSearch(data) {
  const baseUrl = (data && data.baseUrl) || DEFAULT_RETRY_CONFIG.baseUrl;
  const term = SEARCH_TERMS[(__VU + __ITER) % SEARCH_TERMS.length];
  const result = executeWithAzureRetry(
    () => http.get(`${baseUrl}/api/foods/search?q=${encodeURIComponent(term)}`),
    { idempotent: true }
  );
  const res = result.response;
  if (res && res.timings) {
    MIXED_METRICS.menuSearchDuration.add(res.timings.duration);
    if (res.status === 200) {
      MIXED_METRICS.validReqDuration.add(res.timings.duration);
    }
  }
  if (res && res.status === 503) {
    MIXED_METRICS.bulkhead503Overloaded.add(1);
  }
  recordUnexpected5xx(res);
  check(res, {
    "menu_search returns 200 or controlled 429/503": (r) =>
      r && (r.status === 200 || r.status === 429 || r.status === 503),
  });
  sleep(0.1);
}

export function checkoutContention(data) {
  const token = data && data.contentionToken;
  if (!token) {
    sleep(0.2);
    return;
  }
  const baseUrl = data.baseUrl;
  const headers = {
    "Content-Type": "application/json",
    Authorization: `Bearer ${token}`,
  };
  const foodId = CONTENTION_FOOD_IDS[(__VU + __ITER) % CONTENTION_FOOD_IDS.length];

  const addRes = http.post(
    `${baseUrl}/api/cart/items`,
    JSON.stringify({ foodId, quantity: 1 }),
    { headers }
  );
  if (addRes.status !== 200 && addRes.status !== 201) {
    if (addRes.status === 409) {
      MIXED_METRICS.checkout409Business.add(1);
    } else if (addRes.status === 503) {
      MIXED_METRICS.bulkhead503Overloaded.add(1);
    } else {
      recordUnexpected5xx(addRes);
    }
    sleep(0.15);
    return;
  }

  const idemKey = `k6-mixed-${__VU}-${__ITER}`;
  const checkoutHeaders = Object.assign({}, headers, { "Idempotency-Key": idemKey });
  const payload = JSON.stringify({
    orderType: "DINE_IN",
    tableNumber: `B${String((__VU % 9) + 1).padStart(2, "0")}`,
    paymentMethod: "CASH",
    note: "k6 mixed-load contention checkout",
  });

  const result = executeWithAzureRetry(
    () => http.post(`${baseUrl}/api/orders`, payload, { headers: checkoutHeaders }),
    { idempotent: true }
  );
  const res = result.response;
  if (res && res.timings) {
    MIXED_METRICS.checkoutDuration.add(res.timings.duration);
    if (res.status === 201) {
      MIXED_METRICS.validReqDuration.add(res.timings.duration);
    }
  }
  if (res && res.status === 409) {
    MIXED_METRICS.checkout409Business.add(1);
  } else if (res && res.status === 503) {
    MIXED_METRICS.bulkhead503Overloaded.add(1);
  }
  recordUnexpected5xx(res);
  check(res, {
    "checkout returns 201 or controlled 400/409/429/503": (r) =>
      r && (r.status === 201 || r.status === 400 || r.status === 409 || r.status === 429 || r.status === 503),
  });
  sleep(0.15);
}

export function idempotentReplay(data) {
  idempotentCheckoutReplay(data);
}

export function authFlood(data) {
  const baseUrl = (data && data.baseUrl) || DEFAULT_RETRY_CONFIG.baseUrl;
  const isRegister = (__VU + __ITER) % 4 === 0;

  let result;
  if (isRegister) {
    const uniqueSuffix = `${__VU}-${__ITER}-${Date.now()}`;
    const phoneDigits = String((10000000 + ((__VU * 9973 + __ITER * 37) % 89999999))).padStart(8, "0");
    const payload = JSON.stringify({
      fullName: `Flood User ${__VU}`,
      email: `flood-${uniqueSuffix}@k6.example`,
      phone: `09${phoneDigits}`,
      password: "FloodPassword123!",
      confirmPassword: "FloodPassword123!",
    });
    result = executeWithAzureRetry(
      () => http.post(`${baseUrl}/api/auth/register`, payload, { headers: { "Content-Type": "application/json" } }),
      { idempotent: false }
    );
  } else {
    const email = (__ITER % 2 === 0)
      ? "binh.customer@byteme.example"
      : `flood-login-${__VU}-${__ITER}@k6.example`;
    const payload = JSON.stringify({
      email,
      password: "Wrong-Flood-Password",
    });
    result = executeWithAzureRetry(
      () => http.post(`${baseUrl}/api/auth/token`, payload, { headers: { "Content-Type": "application/json" } }),
      { idempotent: true }
    );
  }

  const res = result.response;
  if (res) {
    if (res.status >= 200 && res.status < 300) {
      MIXED_METRICS.auth2xx.add(1);
      if (res.timings) {
        MIXED_METRICS.validReqDuration.add(res.timings.duration);
      }
    } else if (res.status === 429) {
      MIXED_METRICS.auth429Limited.add(1);
    } else if (res.status === 503) {
      MIXED_METRICS.auth503Busy.add(1);
    }
  }
  recordUnexpected5xx(res);

  check(res, {
    "auth_flood returns controlled status (200/201/401/409/429/503)": (r) =>
      r && (r.status === 200 || r.status === 201 || r.status === 401 || r.status === 409 || r.status === 429 || r.status === 503),
  });
  sleep(0.05);
}

export function nonRetryable4xx(data) {
  nonRetryableCancel(data);
}

export function employeeOps(data) {
  const token = data && data.employeeToken;
  if (!token) {
    sleep(0.2);
    return;
  }
  const baseUrl = (data && data.baseUrl) || DEFAULT_RETRY_CONFIG.baseUrl;
  const headers = { Authorization: `Bearer ${token}` };
  const result = executeWithAzureRetry(
    () => http.get(`${baseUrl}/api/orders?status=PENDING&page=0&size=20`, { headers }),
    { idempotent: true }
  );
  const res = result.response;
  const ok = Boolean(res && res.status === 200);
  MIXED_METRICS.opsOk.add(ok);
  if (res && res.timings) {
    MIXED_METRICS.opsDuration.add(res.timings.duration);
    if (ok) {
      MIXED_METRICS.validReqDuration.add(res.timings.duration);
    }
  }
  recordUnexpected5xx(res);
  check(res, { "employee_ops returns 200": (r) => r && r.status === 200 });
  sleep(0.2);
}

export function adminOps(data) {
  const token = data && data.adminToken;
  if (!token) {
    sleep(0.2);
    return;
  }
  const baseUrl = (data && data.baseUrl) || DEFAULT_RETRY_CONFIG.baseUrl;
  const headers = { Authorization: `Bearer ${token}` };
  const metricName = (__ITER % 2 === 0)
    ? "hikaricp.connections.active"
    : "byteme.bulkhead.lane.active";
  const result = executeWithAzureRetry(
    () => http.get(`${baseUrl}/actuator/metrics/${metricName}`, { headers }),
    { idempotent: true }
  );
  const res = result.response;
  const ok = Boolean(res && res.status === 200);
  MIXED_METRICS.opsOk.add(ok);
  if (res && res.timings) {
    MIXED_METRICS.opsDuration.add(res.timings.duration);
    if (ok) {
      MIXED_METRICS.validReqDuration.add(res.timings.duration);
    }
  }
  recordUnexpected5xx(res);
  check(res, { "admin_ops returns 200": (r) => r && r.status === 200 });
  sleep(0.3);
}

export default function (data) {
  menuRead(data);
}

function metricValue(data, name, field, fallback = 0) {
  if (!data || !data.metrics || !data.metrics[name] || !data.metrics[name].values) {
    return fallback;
  }
  const value = data.metrics[name].values[field];
  return typeof value === "number" && Number.isFinite(value) ? value : fallback;
}

function pct(part, total) {
  if (total <= 0) {
    return "0.00%";
  }
  return `${((part / total) * 100).toFixed(2)}%`;
}

function fmtMs(value) {
  return `${Number(value || 0).toFixed(1)} ms`;
}

/**
 * Pure report builder (exported for offline validation & Kaggle post-processing).
 * Separates 2xx, 409, intentional 429 quota, intentional 503 AUTH_BUSY overload,
 * unexpected 5xx, read/valid latency vs Phase 1 baseline, and Azure Retry amplification.
 */
export function buildMixedLoadReport(data, profile = PROFILE) {
  const c2xx = metricValue(data, "byteme_http_2xx", "count");
  const c409 = metricValue(data, "byteme_http_409", "count");
  const c429 = metricValue(data, "byteme_http_429", "count");
  const c503 = metricValue(data, "byteme_http_503", "count");
  const c5xxAll = metricValue(data, "byteme_http_5xx", "count");
  const unexpected5xx = metricValue(data, "byteme_unexpected_5xx", "count");
  const totalTracked = c2xx + c409 + c429 + c503 + c5xxAll;

  const auth2xx = metricValue(data, "byteme_auth_2xx", "count");
  const auth429 = metricValue(data, "byteme_auth_429_limited", "count");
  const auth503 = metricValue(data, "byteme_auth_503_busy", "count");
  const lane503 = metricValue(data, "byteme_bulkhead_503_overloaded", "count");

  const opsP50 = metricValue(data, "byteme_ops_duration", "med");
  const opsP95 = metricValue(data, "byteme_ops_duration", "p(95)");
  const opsP99 = metricValue(data, "byteme_ops_duration", "p(99)");
  const opsOkRate = metricValue(data, "byteme_ops_ok", "rate", 1);

  const menuP50 = metricValue(data, "byteme_menu_read_duration", "med");
  const menuP95 = metricValue(data, "byteme_menu_read_duration", "p(95)");
  const menuP99 = metricValue(data, "byteme_menu_read_duration", "p(99)");
  const menuOkRate = metricValue(data, "byteme_menu_read_ok", "rate");

  const validP50 = metricValue(data, "byteme_valid_req_duration", "med");
  const validP95 = metricValue(data, "byteme_valid_req_duration", "p(95)");
  const validP99 = metricValue(data, "byteme_valid_req_duration", "p(99)");

  const searchP95 = metricValue(data, "byteme_menu_search_duration", "p(95)");
  const checkoutP95 = metricValue(data, "byteme_checkout_duration", "p(95)");

  const retryAmpRate = metricValue(data, "byteme_retry_amplification", "rate");
  const retryAttempts = metricValue(data, "byteme_client_retry_attempts", "count");
  const retryBudgetRejected = metricValue(data, "byteme_client_retry_budget_rejected", "count");
  const canceled4xx = metricValue(data, "byteme_client_4xx_canceled", "count");
  const retryAfterHonored = metricValue(data, "byteme_retry_after_honored", "rate", 1);
  const duplicateOrders = metricValue(data, "byteme_duplicate_orders", "count");
  const totalHttpReqs = metricValue(data, "http_reqs", "count");
  const avgRps = metricValue(data, "http_reqs", "rate");

  const kpi = {
    v1_latency_pass: validP95 < 500 && validP99 < 1200 && menuP95 < 500 && menuP99 < 1200,
    v4_auth_isolation_pass: menuOkRate >= 0.99 && unexpected5xx === 0,
    v5_retry_pass: retryAmpRate <= 0.20 && duplicateOrders === 0 && retryAfterHonored >= 0.999,
    ops_isolation_pass: opsOkRate >= 0.99 && opsP95 < 500 && opsP99 < 1200 && unexpected5xx === 0,
  };

  const jsonReport = {
    profile,
    totals: {
      http_reqs: totalHttpReqs,
      avg_rps: Number(avgRps.toFixed(2)),
      tracked_status_total: totalTracked,
      http_2xx: c2xx,
      http_409: c409,
      http_429_quota: c429,
      http_503_overload: c503,
      http_5xx_other: c5xxAll,
      unexpected_5xx: unexpected5xx,
    },
    auth_overload: {
      auth_2xx: auth2xx,
      auth_429_limited: auth429,
      auth_503_busy: auth503,
      lane_503_overloaded: lane503,
      menu_read_ok_rate: Number((menuOkRate * 100).toFixed(2)),
    },
    ops_isolation: {
      ops_ok_rate: Number((opsOkRate * 100).toFixed(2)),
      p50: opsP50,
      p95: opsP95,
      p99: opsP99,
    },
    latency_ms: {
      menu_read: { p50: menuP50, p95: menuP95, p99: menuP99 },
      valid_requests: { p50: validP50, p95: validP95, p99: validP99 },
      menu_search_p95: searchP95,
      checkout_p95: checkoutP95,
      phase1_baseline: { p50: 1160, p95: 8560, p99: 10020 },
    },
    retry_azure: {
      amplification_rate: Number((retryAmpRate * 100).toFixed(2)),
      client_retry_attempts: retryAttempts,
      budget_rejected: retryBudgetRejected,
      canceled_4xx: canceled4xx,
      retry_after_honored_rate: Number((retryAfterHonored * 100).toFixed(2)),
      duplicate_orders: duplicateOrders,
    },
    kpi,
  };

  const markdown = [
    `# ByteMe Phase 2 — Mixed-Load k6 Report (profile: \`${profile}\`)`,
    "",
    "## 1. Phân tách phản hồi HTTP (`2xx` / `409` / `429` / `503` / `5xx`)",
    "",
    "| Nhóm phản hồi | Số lượng | Tỷ lệ (trên tổng tracked) | Diễn giải |",
    "| :--- | ---: | ---: | :--- |",
    `| **\`2xx\` Thành công** | ${c2xx} | ${pct(c2xx, totalTracked)} | Phục vụ hợp lệ (đọc thực đơn, tìm kiếm, đặt hàng, auth thành công) |`,
    `| **\`409\` Xung đột nghiệp vụ** | ${c409} | ${pct(c409, totalTracked)} | Hết tồn kho / xung đột cạnh tranh có kiểm soát |`,
    `| **\`429\` Vượt quota (có chủ đích)** | ${c429} | ${pct(c429, totalTracked)} | Rate limiting IP/Email/Edge (auth \`429\`=${auth429}) |`,
    `| **\`503\` Quá tải (có chủ đích)** | ${c503} | ${pct(c503, totalTracked)} | Bulkhead / Load Shedding \`AUTH_BUSY\` (auth \`503\`=${auth503}) |`,
    `| **\`5xx\` Khác (lỗi ngoài ý muốn)** | ${unexpected5xx} | ${pct(unexpected5xx, totalTracked)} | Mục tiêu = \`0\` |`,
    "",
    `> Tổng \`http_reqs\`: **${totalHttpReqs}** | Throughput trung bình: **${avgRps.toFixed(2)} RPS** (Baseline Phase 1: ~99 RPS)`,
    "",
    "## 2. Độ trễ luồng đọc thực đơn & request hợp lệ (Đối chiếu Phase 1 & `V1`)",
    "",
    "| Chỉ số | P50 | P95 | P99 | Ngưỡng KPI `V1` |",
    "| :--- | ---: | ---: | ---: | :--- |",
    `| **\`menu_read\` (\`GET /api/foods*\`)** | ${fmtMs(menuP50)} | ${fmtMs(menuP95)} | ${fmtMs(menuP99)} | P95 < 500 ms, P99 < 1200 ms |`,
    `| **\`valid_requests\` (\`2xx\`)** | ${fmtMs(validP50)} | ${fmtMs(validP95)} | ${fmtMs(validP99)} | P95 < 500 ms, P99 < 1200 ms |`,
    `| **Baseline Phase 1 (26/10/2026)** | 1160.0 ms | 8560.0 ms | 10020.0 ms | Không đạt |`,
    "",
    `- \`menu_search\` P95: **${fmtMs(searchP95)}** | \`checkout\` P95: **${fmtMs(checkoutP95)}** | Tỷ lệ \`GET /api/foods\` thành công khi auth flood: **${(menuOkRate * 100).toFixed(2)}%**`,
    `- **Ops (\`EMPLOYEE\`/\`ADMIN\`) Isolation:** thành công **${(opsOkRate * 100).toFixed(2)}%**, P50=**${fmtMs(opsP50)}**, P95=**${fmtMs(opsP95)}**, P99=**${fmtMs(opsP99)}** | Làn khách cắt tải \`503 SERVICE_OVERLOADED\`: **${lane503}**`,
    "",
    "## 3. Chỉ số Azure Retry Pattern & Chống Retry Storm (`V5`)",
    "",
    "| Chỉ số Retry | Giá trị | Ngưỡng KPI `V5` |",
    "| :--- | ---: | :--- |",
    `| **Retry Amplification Rate** | ${(retryAmpRate * 100).toFixed(2)}% | <= 20.00% |`,
    `| **Client Retry Attempts** | ${retryAttempts} | Hữu hạn theo maxAttempts & budget |`,
    `| **Retry Budget Rejected** | ${retryBudgetRejected} | Ngăn Retry Storm khi quá ngưỡng 20% |`,
    `| **Non-Retryable 4xx Canceled** | ${canceled4xx} | 0 retry cho lỗi 4xx nghiệp vụ |`,
    `| **Retry-After Honored Rate** | ${(retryAfterHonored * 100).toFixed(2)}% | = 100% với 429/503 |`,
    `| **Duplicate Orders (Idempotency)** | ${duplicateOrders} | = 0 |`,
    "",
    "## 4. Tổng kết Cổng KPI tự động",
    `- **V1 (Latency P95 < 500ms, P99 < 1200ms):** ${kpi.v1_latency_pass ? "PASS" : "CHECK"}`,
    `- **V4 (Auth Isolation & 0 unexpected 5xx):** ${kpi.v4_auth_isolation_pass ? "PASS" : "CHECK"}`,
    `- **Ops Isolation (EMPLOYEE/ADMIN >= 99% & P95 < 500ms):** ${kpi.ops_isolation_pass ? "PASS" : "CHECK"}`,
    `- **V5 (Retry Amplification <= 20% & 0 Duplicate Orders):** ${kpi.v5_retry_pass ? "PASS" : "CHECK"}`,
    "",
  ].join("\n");

  return { markdown, jsonReport };
}

export function handleSummary(data) {
  const { markdown, jsonReport } = buildMixedLoadReport(data, PROFILE);
  const outputs = {
    stdout: `${markdown}\n`,
  };
  const shouldWrite = String(__ENV.WRITE_REPORT || "").toLowerCase() === "true"
    || Boolean(__ENV.REPORT_MD_PATH)
    || Boolean(__ENV.REPORT_JSON_PATH);
  if (shouldWrite) {
    const mdPath = __ENV.REPORT_MD_PATH || "k6-mixed-load-report.md";
    const jsonPath = __ENV.REPORT_JSON_PATH || "k6-mixed-load-summary.json";
    outputs[mdPath] = markdown;
    outputs[jsonPath] = JSON.stringify(jsonReport, null, 2);
  }
  return outputs;
}
