import http from 'k6/http';
import { sleep } from 'k6';
import { createCollector, loadTokens, SUMMARY_TREND_STATS } from '../common/k6_common.js';

const BASE_URL = (__ENV.BASE_URL || 'http://127.0.0.1:8080').replace(/\/+$/, '');
const INTERNAL_BACKEND_URL = (__ENV.INTERNAL_BACKEND_URL || BASE_URL).replace(/\/+$/, '');
const PROFILE = (__ENV.PROFILE || 'full').toLowerCase();
const ROUND = (__ENV.ROUND || 'v3_parity').toLowerCase();
const SUMMARY_PATH = __ENV.SUMMARY_PATH || 'http_metrics.json';
const ACCOUNT_PASSWORD = __ENV.ACCOUNT_PASSWORD || 'ByteMeDemo!2026';

const tokensBundle = loadTokens('tn4_tokens', 'TOKENS_FILE', (parsed) => {
  const minCustomers = PROFILE === 'smoke' ? 5 : 55;
  if (!parsed || !parsed.admin || !parsed.employee) {
    throw new Error('TOKENS_FILE must contain admin and employee tokens');
  }
  if (!Array.isArray(parsed.customers) || parsed.customers.length < minCustomers) {
    throw new Error(`TOKENS_FILE must contain at least ${minCustomers} customer tokens`);
  }
});

const LOGIN_EMAILS = Array.from(
  { length: 20 },
  (_, idx) => `tn4.login${String(idx + 1).padStart(2, '0')}@byteme.example`
);
const ORDER_FOOD_IDS = [1, 2, 3, 5, 6];
const SEARCH_TERMS = ['pho', 'com', 'bun', 'tra'];
const ACTUATOR_PROBE_METRICS = ['http.server.requests', 'jvm.memory.used'];

// Valid RFC 8259 JSON (~700 KB) to exercise RequestBodySizeLimitFilter heap buffering without triggering @Size 400.
const VALID_700KB_CART_BODY = `{"foodId":1,"quantity":1}${' '.repeat(700 * 1024)}`;
// Oversized JSON (> 1 MB) for 413 PAYLOAD_TOO_LARGE at Gatekeeper (or 400 VALIDATION_ERROR on base/v1_gateway).
const OVERSIZED_1100KB_ORDER_BODY = `{"orderType":"DINE_IN","tableNumber":"T01","paymentMethod":"CASH","note":"${'A'.repeat(1100 * 1024)}"}`;

const INVALID_JWTS = [
  'not-a-valid-jwt-token',
  'eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxIiwicm9sZSI6IkNVU1RPTUVSIn0.invalidsignature',
  'eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiIxIiwiaXNzIjoic2EtbG9jYWwtZGV2IiwiYXVkIjoic2EtbW9jay1hcGkiLCJleHAiOjEwMDAwMDB9.invalidrs256sig',
];

const SPOOFED_HEADERS = {
  'X-Gateway-Signature': '0000000000000000000000000000000000000000000000000000000000000000',
  'X-Gateway-Timestamp': '1700000000',
  'X-Correlation-Id': 'spoofed-corr-id-tn4',
  'X-Real-Client-Ip': '198.51.100.42',
  'X-Forwarded-For': '203.0.113.99',
  Forwarded: 'for=203.0.113.99;proto=https',
};

const ERROR_MAP = {
  // Expected business / validation rejections (shared across rounds)
  '400:VALIDATION_ERROR': { metric: 'tn4_biz_400_validation_error', key: '400_VALIDATION_ERROR', kind: 'biz' },
  '400:EMPTY_CART': { metric: 'tn4_biz_400_empty_cart', key: '400_EMPTY_CART', kind: 'biz' },
  '401:INVALID_CREDENTIALS': { metric: 'tn4_biz_401_invalid_credentials', key: '401_INVALID_CREDENTIALS', kind: 'biz' },
  '404:NOT_FOUND': { metric: 'tn4_biz_404_not_found', key: '404_NOT_FOUND', kind: 'biz' },
  '409:ACCOUNT_CONFLICT': { metric: 'tn4_biz_409_account_conflict', key: '409_ACCOUNT_CONFLICT', kind: 'biz' },
  '409:INSUFFICIENT_STOCK': { metric: 'tn4_biz_409_insufficient_stock', key: '409_INSUFFICIENT_STOCK', kind: 'biz' },
  // Edge & auth resilience protective rejections
  '401:UNAUTHENTICATED': { metric: 'tn4_protect_401_unauthenticated', key: '401_UNAUTHENTICATED', kind: 'protect', requireRetryAfter: false },
  '403:FORBIDDEN': { metric: 'tn4_protect_403_forbidden', key: '403_FORBIDDEN', kind: 'protect', requireRetryAfter: false },
  '413:PAYLOAD_TOO_LARGE': { metric: 'tn4_protect_413_payload_too_large', key: '413_PAYLOAD_TOO_LARGE', kind: 'protect', requireRetryAfter: false },
  '429:EDGE_RATE_LIMITED': { metric: 'tn4_protect_429_edge_rate_limited', key: '429_EDGE_RATE_LIMITED', kind: 'protect' },
  '429:LOGIN_RATE_LIMITED': { metric: 'tn4_protect_429_login_rate_limited', key: '429_LOGIN_RATE_LIMITED', kind: 'protect' },
  '429:REGISTER_RATE_LIMITED': { metric: 'tn4_protect_429_register_rate_limited', key: '429_REGISTER_RATE_LIMITED', kind: 'protect' },
  '503:AUTH_BUSY': { metric: 'tn4_protect_503_auth_busy', key: '503_AUTH_BUSY', kind: 'protect' },
  // RFC 9110 DB overload / transient errors (exception.md)
  '409:CONFLICT': { metric: 'tn4_err_409_conflict', key: '409_CONFLICT', kind: 'db' },
  '409:DB_DEADLOCK': { metric: 'tn4_err_409_db_deadlock', key: '409_DB_DEADLOCK', kind: 'db' },
  '409:CONCURRENT_UPDATE': { metric: 'tn4_err_409_concurrent_update', key: '409_CONCURRENT_UPDATE', kind: 'db' },
  '503:DB_LOCK_TIMEOUT': { metric: 'tn4_err_503_db_lock_timeout', key: '503_DB_LOCK_TIMEOUT', kind: 'db' },
  '503:DB_QUERY_TIMEOUT': { metric: 'tn4_err_503_db_query_timeout', key: '503_DB_QUERY_TIMEOUT', kind: 'db' },
  '503:DB_POOL_EXHAUSTED': { metric: 'tn4_err_503_db_pool_exhausted', key: '503_DB_POOL_EXHAUSTED', kind: 'db' },
  '503:DB_TRANSIENT_FAILURE': { metric: 'tn4_err_503_db_transient_failure', key: '503_DB_TRANSIENT_FAILURE', kind: 'db' },
  // Edge proxy upstream failures (v1_gateway saturation when un-filtered)
  '502:*': { metric: 'tn4_err_502_bad_gateway', key: '502_BAD_GATEWAY', kind: 'gateway' },
  '504:*': { metric: 'tn4_err_504_gateway_timeout', key: '504_GATEWAY_TIMEOUT', kind: 'gateway' },
};

const ENDPOINT_DEFS = {
  foods_list: {
    method: 'GET',
    ok: [200],
    biz: [],
    protect: [],
    validateOk: (body) => Array.isArray(body),
  },
  food_detail: {
    method: 'GET',
    ok: [200],
    biz: [],
    protect: [],
    validateOk: (body) => Boolean(body && body.id),
  },
  openapi_spec: {
    method: 'GET',
    ok: [200],
    biz: [],
    protect: [],
    validateOk: (_body, res) => Boolean(res && typeof res.body === 'string' && res.body.length > 0),
  },
  health_check: {
    method: 'GET',
    ok: [200],
    biz: [],
    protect: [],
    validateOk: (body) => Boolean(body && body.status === 'UP'),
  },
  foods_search: {
    method: 'GET',
    ok: [200],
    biz: [],
    protect: ['429:EDGE_RATE_LIMITED'],
    validateOk: (body) => Array.isArray(body),
  },
  auth_login: {
    method: 'POST',
    ok: [200],
    biz: ['401:INVALID_CREDENTIALS'],
    protect: ['429:EDGE_RATE_LIMITED', '429:LOGIN_RATE_LIMITED', '503:AUTH_BUSY'],
    validateOk: (body) => Boolean(body && body.accessToken),
  },
  auth_register: {
    method: 'POST',
    ok: [201],
    biz: ['400:VALIDATION_ERROR', '409:ACCOUNT_CONFLICT'],
    protect: ['429:EDGE_RATE_LIMITED', '429:REGISTER_RATE_LIMITED', '503:AUTH_BUSY'],
    validateOk: (body) => Boolean(body && body.id),
  },
  cart_add: {
    method: 'POST',
    ok: [200],
    biz: ['400:VALIDATION_ERROR'],
    protect: ['401:UNAUTHENTICATED'],
  },
  order_create: {
    method: 'POST',
    ok: [201],
    biz: ['400:EMPTY_CART', '400:VALIDATION_ERROR', '409:INSUFFICIENT_STOCK'],
    protect: ['401:UNAUTHENTICATED'],
    validateOk: (body) => Boolean(body && body.id),
  },
  orders_list: {
    method: 'GET',
    ok: [200],
    biz: [],
    protect: ['401:UNAUTHENTICATED'],
    validateOk: (body) => Boolean(body && Array.isArray(body.content)),
  },
  food_update_admin: {
    method: 'PUT',
    ok: [200],
    biz: ['400:VALIDATION_ERROR'],
    protect: ['401:UNAUTHENTICATED', '403:FORBIDDEN'],
    validateOk: (body) => Boolean(body && body.id),
  },
  actuator_metrics: {
    method: 'GET',
    ok: [200],
    biz: [],
    protect: ['403:FORBIDDEN', '401:UNAUTHENTICATED'],
    validateOk: (body) => Boolean(body && body.name),
  },
  edge_attack_401: {
    method: 'GET',
    ok: [],
    biz: [],
    protect: ['401:UNAUTHENTICATED'],
  },
  edge_attack_413: {
    method: 'POST',
    ok: [],
    biz: ['400:VALIDATION_ERROR'],
    protect: ['413:PAYLOAD_TOO_LARGE'],
  },
  bypass_probe: {
    method: 'GET',
    ok: [200],
    biz: [],
    protect: ['403:FORBIDDEN'],
    validateOk: (body) => Array.isArray(body) || Boolean(body && body.status === 'UP'),
  },
};

const api = createCollector({
  experimentId: 'TN4',
  round: ROUND,
  profile: PROFILE,
  baseUrl: BASE_URL,
  summaryPath: SUMMARY_PATH,
  endpointDefs: ENDPOINT_DEFS,
  errorMap: ERROR_MAP,
  extraCounters: [
    { name: 'order_create_201_total', metric: 'tn4_order_create_201_total' },
    { name: 'auth_login_200_total', metric: 'tn4_auth_login_200_total' },
    { name: 'auth_register_201_total', metric: 'tn4_auth_register_201_total' },
    { name: 'large_700kb_sent_total', metric: 'tn4_large_700kb_sent_total' },
    { name: 'large_700kb_200_total', metric: 'tn4_large_700kb_200_total' },
    { name: 'spoofed_headers_sent_total', metric: 'tn4_spoofed_headers_sent_total' },
    { name: 'correlation_id_present_total', metric: 'tn4_correlation_id_present_total' },
    { name: 'correlation_id_missing_total', metric: 'tn4_correlation_id_missing_total' },
    { name: 'edge_blocked_401_total', metric: 'tn4_edge_blocked_401_total' },
    { name: 'edge_blocked_413_total', metric: 'tn4_edge_blocked_413_total' },
    { name: 'edge_blocked_429_total', metric: 'tn4_edge_blocked_429_total' },
    { name: 'bypass_200_exposed_total', metric: 'tn4_bypass_200_exposed_total' },
    { name: 'bypass_403_blocked_total', metric: 'tn4_bypass_403_blocked_total' },
    { name: 'health_local_total', metric: 'tn4_health_local_total' },
  ],
  expectedStatuses: [200, 201, 204, 400, 401, 403, 404, 409, 413, 429, 503],
  internalErrorMetric: 'tn4_err_500_internal',
});

function buildScenarios() {
  if (PROFILE === 'smoke') {
    return {
      tn4_smoke: {
        executor: 'constant-vus',
        vus: 5,
        duration: '25s',
        gracefulStop: '5s',
      },
    };
  }
  return {
    tn4_gatekeeper_parity: {
      executor: 'ramping-vus',
      startVUs: 50,
      stages: [
        { duration: '45s', target: 200 },
        { duration: '1m30s', target: 500 },
        { duration: '45s', target: 0 },
      ],
      gracefulRampDown: '10s',
    },
  };
}

export const options = {
  scenarios: buildScenarios(),
  summaryTrendStats: SUMMARY_TREND_STATS,
};

export function setup() {
  api.initCounters();
  return { round: ROUND, profile: PROFILE };
}

function recordEdgeCorrelationHeader(res) {
  const headers = res && res.headers ? res.headers : {};
  const corr = headers['X-Correlation-Id'] || headers['x-correlation-id'];
  if (corr && String(corr).trim().length > 0 && String(corr).trim() !== 'spoofed-corr-id-tn4') {
    api.inc('correlation_id_present_total');
  } else {
    api.inc('correlation_id_missing_total');
  }
}

function buildUniquePhone(vu, iter) {
  const seq = (vu * 10000 + iter) % 10000000;
  return `099${String(seq).padStart(7, '0')}`;
}

export default function () {
  const { customers, admin: adminToken, employee: employeeToken } = tokensBundle[0];
  const vu = __VU;
  const iter = __ITER;
  const seq = vu - 1 + iter;
  const slot = seq % 20;
  const cycle = Math.floor(seq / 20) + vu;
  const customerToken = customers[(vu - 1) % customers.length];

  if (slot <= 4) {
    // Valid menu list reads (~25%)
    let res;
    if (slot <= 2) {
      res = api.call('foods_list', `${BASE_URL}/api/foods`, null, null);
    } else {
      const catId = (cycle % 4) + 1;
      res = api.call('foods_list', http.url`${BASE_URL}/api/foods?categoryId=${catId}`, null, null);
    }
    recordEdgeCorrelationHeader(res);
  } else if (slot <= 7) {
    // Valid food detail reads (~15%)
    const foodId = (seq % 6) + 1;
    const res = api.call('food_detail', http.url`${BASE_URL}/api/foods/${foodId}`, null, null);
    recordEdgeCorrelationHeader(res);
  } else if (slot === 8) {
    // Valid OpenAPI spec or Gatekeeper-local /actuator/health (~5%)
    if (cycle % 2 === 0) {
      const res = api.call('openapi_spec', `${BASE_URL}/openapi.yaml`, null, null);
      recordEdgeCorrelationHeader(res);
    } else {
      const res = api.call('health_check', `${BASE_URL}/actuator/health`, null, null);
      recordEdgeCorrelationHeader(res);
      if (res.status === 200) {
        api.inc('health_local_total');
      }
    }
  } else if (slot === 9 || slot === 10) {
    // Valid customer cart + checkout (~10%), with ~2% overall ~700 KB valid JSON exercising heap buffering
    const sendLarge700Kb = slot === 9 && cycle % 3 === 0;
    const foodId = ORDER_FOOD_IDS[seq % ORDER_FOOD_IDS.length];
    const cartPayload = sendLarge700Kb ? VALID_700KB_CART_BODY : { foodId, quantity: 1 };
    if (sendLarge700Kb) {
      api.inc('large_700kb_sent_total');
    }
    const addRes = api.call('cart_add', `${BASE_URL}/api/cart/items`, cartPayload, customerToken);
    recordEdgeCorrelationHeader(addRes);
    if (sendLarge700Kb && addRes.status === 200) {
      api.inc('large_700kb_200_total');
    }

    const orderRes = api.call(
      'order_create',
      `${BASE_URL}/api/orders`,
      {
        orderType: 'DINE_IN',
        tableNumber: `T${String((vu % 50) + 1).padStart(2, '0')}`,
        paymentMethod: 'CASH',
        note: 'tn4',
      },
      customerToken
    );
    recordEdgeCorrelationHeader(orderRes);
    if (orderRes.status === 201 && orderRes.body && orderRes.body.id) {
      api.inc('order_create_201_total');
    }
  } else if (slot === 11) {
    // Valid search read (~5%)
    const q = SEARCH_TERMS[cycle % SEARCH_TERMS.length];
    const res = api.call('foods_search', http.url`${BASE_URL}/api/foods/search?q=${q}`, null, null);
    recordEdgeCorrelationHeader(res);
    if (res.status === 429 && res.code === 'EDGE_RATE_LIMITED') {
      api.inc('edge_blocked_429_total');
    }
  } else if (slot === 12) {
    // Valid auth login / register (~5%)
    if (cycle % 5 !== 0) {
      const email = LOGIN_EMAILS[cycle % LOGIN_EMAILS.length];
      const res = api.call('auth_login', `${BASE_URL}/api/auth/token`, { email, password: ACCOUNT_PASSWORD }, null);
      recordEdgeCorrelationHeader(res);
      if (res.status === 200) {
        api.inc('auth_login_200_total');
      }
    } else {
      const res = api.call(
        'auth_register',
        `${BASE_URL}/api/auth/register`,
        {
          fullName: `TN4 Reg ${vu} ${iter}`,
          email: `tn4.reg.${vu}.${iter}@byteme.example`,
          phone: buildUniquePhone(vu, iter),
          password: ACCOUNT_PASSWORD,
          confirmPassword: ACCOUNT_PASSWORD,
        },
        null
      );
      recordEdgeCorrelationHeader(res);
      if (res.status === 201) {
        api.inc('auth_register_201_total');
      }
    }
  } else if (slot === 13) {
    // Valid EMPLOYEE order list / ADMIN update on isolated food 4 (~5%)
    if (cycle % 2 === 0) {
      const res = api.call('orders_list', `${BASE_URL}/api/orders?page=0&size=10`, null, employeeToken);
      recordEdgeCorrelationHeader(res);
    } else {
      const price = iter % 2 === 0 ? 35000.0 : 36000.0;
      const res = api.call(
        'food_update_admin',
        `${BASE_URL}/api/foods/4`,
        {
          categoryId: 3,
          name: 'Bánh mì bò',
          description: 'Món phụ cập nhật ADMIN TN4.',
          price,
          imageUrl: null,
          stockQuantity: 50000,
          status: 'ACTIVE',
        },
        adminToken
      );
      recordEdgeCorrelationHeader(res);
    }
  } else if (slot === 14) {
    // Valid ADMIN 200 vs CUSTOMER 403 RBAC check on /actuator/metrics/{name} (~5%)
    const metricName = ACTUATOR_PROBE_METRICS[cycle % ACTUATOR_PROBE_METRICS.length];
    const probeToken = cycle % 2 === 0 ? adminToken : customerToken;
    const res = api.call('actuator_metrics', http.url`${BASE_URL}/actuator/metrics/${metricName}`, null, probeToken);
    recordEdgeCorrelationHeader(res);
  } else if (slot === 15) {
    // Edge attack (~5%): invalid/expired/HS256 JWT + 6 spoofed headers -> 401 UNAUTHENTICATED at edge
    const badJwt = INVALID_JWTS[cycle % INVALID_JWTS.length];
    const targetUrl = cycle % 2 === 0 ? `${BASE_URL}/api/orders` : `${BASE_URL}/api/cart`;
    api.inc('spoofed_headers_sent_total');
    const res = api.call('edge_attack_401', targetUrl, null, badJwt, SPOOFED_HEADERS);
    recordEdgeCorrelationHeader(res);
    if (res.status === 401) {
      api.inc('edge_blocked_401_total');
    }
  } else if (slot === 16) {
    // Edge attack (~5%): > 1 MB payload + 6 spoofed headers -> 413 PAYLOAD_TOO_LARGE at edge
    api.inc('spoofed_headers_sent_total');
    const res = api.call('edge_attack_413', `${BASE_URL}/api/orders`, OVERSIZED_1100KB_ORDER_BODY, customerToken, SPOOFED_HEADERS);
    recordEdgeCorrelationHeader(res);
    if (res.status === 413) {
      api.inc('edge_blocked_413_total');
    }
  } else if (slot === 17 || slot === 18) {
    // Edge attack (~10%): search flood + 6 spoofed headers -> 429 EDGE_RATE_LIMITED at edge
    const q = SEARCH_TERMS[cycle % SEARCH_TERMS.length];
    api.inc('spoofed_headers_sent_total');
    const res = api.call('foods_search', http.url`${BASE_URL}/api/foods/search?q=${q}`, null, null, SPOOFED_HEADERS);
    recordEdgeCorrelationHeader(res);
    if (res.status === 429 && res.code === 'EDGE_RATE_LIMITED') {
      api.inc('edge_blocked_429_total');
    }
  } else {
    // Bypass probe (~5%): hit internal backend port directly with 6 spoofed headers -> 403 FORBIDDEN in v2_filters/v3_parity
    const probePath = cycle % 5 === 0 ? '/actuator/health' : '/api/foods';
    api.inc('spoofed_headers_sent_total');
    const res = api.call('bypass_probe', `${INTERNAL_BACKEND_URL}${probePath}`, null, null, SPOOFED_HEADERS);
    if (res.status === 200) {
      api.inc('bypass_200_exposed_total');
    } else if (res.status === 403) {
      api.inc('bypass_403_blocked_total');
    }
  }

  sleep(0.15 + (vu % 5) * 0.03);
}

export function handleSummary(data) {
  return api.buildSummary(data);
}
