import http from 'k6/http';
import { sleep } from 'k6';
import { createCollector, loadTokens, SUMMARY_TREND_STATS } from '../common/k6_common.js';

const BASE_URL = (__ENV.BASE_URL || 'http://127.0.0.1:8080').replace(/\/+$/, '');
const PROFILE = (__ENV.PROFILE || 'full').toLowerCase();
const ROUND = (__ENV.ROUND || 'v2_ratelimit').toLowerCase();
const SUMMARY_PATH = __ENV.SUMMARY_PATH || 'http_metrics.json';
const ACCOUNT_PASSWORD = __ENV.ACCOUNT_PASSWORD || 'ByteMeDemo!2026';
const LOCAL_IPS_ENABLED = (__ENV.LOCAL_IPS_ENABLED || 'false').toLowerCase() === 'true';

const LEGIT_MAX_LOGINS_PER_EMAIL = 4;
const LEGIT_MAX_REGS_PER_WINDOW = 10;
const LEGIT_WINDOW_RESET_MS = 65000;
let vuAccount = null;
let vuRegWindowStartMs = 0;
let vuRegInWindow = 0;

const tokensBundle = loadTokens('tn3_tokens', 'TOKENS_FILE', (parsed) => {
  const minCustomers = PROFILE === 'smoke' ? 5 : 15;
  if (!parsed || !parsed.admin) {
    throw new Error('TOKENS_FILE must contain admin token');
  }
  if (!Array.isArray(parsed.customers) || parsed.customers.length < minCustomers) {
    throw new Error(`TOKENS_FILE must contain at least ${minCustomers} customer tokens`);
  }
});

const LOGIN_HOT_EMAILS = [
  'tn3.login01@byteme.example',
  'tn3.login02@byteme.example',
  'tn3.login03@byteme.example',
];
const LOGIN_VALID_EMAILS = Array.from(
  { length: 17 },
  (_, idx) => `tn3.login${String(idx + 4).padStart(2, '0')}@byteme.example`
);
const ACTUATOR_PROBE_METRICS = ['http.server.requests', 'jvm.memory.used'];

const ERROR_MAP = {
  // Expected auth / business rejections
  '400:PASSWORD_MISMATCH': { metric: 'tn3_biz_400_password_mismatch', key: '400_PASSWORD_MISMATCH', kind: 'biz' },
  '400:VALIDATION_ERROR': { metric: 'tn3_biz_400_validation_error', key: '400_VALIDATION_ERROR', kind: 'biz' },
  '400:EMPTY_CART': { metric: 'tn3_biz_400_empty_cart', key: '400_EMPTY_CART', kind: 'biz' },
  '401:INVALID_CREDENTIALS': { metric: 'tn3_biz_401_invalid_credentials', key: '401_INVALID_CREDENTIALS', kind: 'biz' },
  '403:FORBIDDEN': { metric: 'tn3_biz_403_forbidden', key: '403_FORBIDDEN', kind: 'biz' },
  '409:ACCOUNT_CONFLICT': { metric: 'tn3_biz_409_account_conflict', key: '409_ACCOUNT_CONFLICT', kind: 'biz' },
  '409:INSUFFICIENT_STOCK': { metric: 'tn3_biz_409_insufficient_stock', key: '409_INSUFFICIENT_STOCK', kind: 'biz' },
  // Auth resilience protective rejections (verified Retry-After + Cache-Control: no-store, auth routes only)
  '429:LOGIN_RATE_LIMITED': { metric: 'tn3_protect_429_login_rate_limited', key: '429_LOGIN_RATE_LIMITED', kind: 'protect' },
  '429:REGISTER_RATE_LIMITED': { metric: 'tn3_protect_429_register_rate_limited', key: '429_REGISTER_RATE_LIMITED', kind: 'protect' },
  '503:AUTH_BUSY': { metric: 'tn3_protect_503_auth_busy', key: '503_AUTH_BUSY', kind: 'protect' },
  // RFC 9110 DB overload / transient errors (exception.md)
  '409:CONFLICT': { metric: 'tn3_err_409_conflict', key: '409_CONFLICT', kind: 'db' },
  '409:DB_DEADLOCK': { metric: 'tn3_err_409_db_deadlock', key: '409_DB_DEADLOCK', kind: 'db' },
  '409:CONCURRENT_UPDATE': { metric: 'tn3_err_409_concurrent_update', key: '409_CONCURRENT_UPDATE', kind: 'db' },
  '503:DB_LOCK_TIMEOUT': { metric: 'tn3_err_503_db_lock_timeout', key: '503_DB_LOCK_TIMEOUT', kind: 'db' },
  '503:DB_QUERY_TIMEOUT': { metric: 'tn3_err_503_db_query_timeout', key: '503_DB_QUERY_TIMEOUT', kind: 'db' },
  '503:DB_POOL_EXHAUSTED': { metric: 'tn3_err_503_db_pool_exhausted', key: '503_DB_POOL_EXHAUSTED', kind: 'db' },
  '503:DB_TRANSIENT_FAILURE': { metric: 'tn3_err_503_db_transient_failure', key: '503_DB_TRANSIENT_FAILURE', kind: 'db' },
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
  cart_add: {
    method: 'POST',
    ok: [200],
    biz: [],
    protect: [],
  },
  order_create: {
    method: 'POST',
    ok: [201],
    biz: ['400:EMPTY_CART', '409:INSUFFICIENT_STOCK'],
    protect: [],
    validateOk: (body) => Boolean(body && body.id),
  },
  auth_login: {
    method: 'POST',
    ok: [200],
    biz: ['401:INVALID_CREDENTIALS'],
    protect: ['429:LOGIN_RATE_LIMITED', '503:AUTH_BUSY'],
    validateOk: (body) => Boolean(body && body.accessToken),
  },
  auth_register: {
    method: 'POST',
    ok: [201],
    biz: ['400:PASSWORD_MISMATCH', '409:ACCOUNT_CONFLICT'],
    protect: ['429:REGISTER_RATE_LIMITED', '503:AUTH_BUSY'],
    validateOk: (body) => Boolean(body && body.id),
  },
  actuator_metrics: {
    method: 'GET',
    ok: [200],
    biz: ['403:FORBIDDEN'],
    protect: [],
    validateOk: (body) => Boolean(body && body.name),
  },
};

const api = createCollector({
  experimentId: 'TN3',
  round: ROUND,
  profile: PROFILE,
  baseUrl: BASE_URL,
  summaryPath: SUMMARY_PATH,
  endpointDefs: ENDPOINT_DEFS,
  errorMap: ERROR_MAP,
  extraCounters: [
    { name: 'auth_login_200_total', metric: 'tn3_auth_login_200_total' },
    { name: 'auth_register_201_total', metric: 'tn3_auth_register_201_total' },
    { name: 'auth_dummy_hash_total', metric: 'tn3_auth_dummy_hash_total' },
    { name: 'auth_spoofed_xff_total', metric: 'tn3_auth_spoofed_xff_total' },
    { name: 'auth_legit_total', metric: 'tn3_auth_legit_total' },
    { name: 'auth_legit_ok_total', metric: 'tn3_auth_legit_ok_total' },
    { name: 'auth_legit_429_total', metric: 'tn3_auth_legit_429_total' },
    { name: 'auth_legit_503_total', metric: 'tn3_auth_legit_503_total' },
    { name: 'auth_attack_total', metric: 'tn3_auth_attack_total' },
    { name: 'auth_attack_429_total', metric: 'tn3_auth_attack_429_total' },
    { name: 'auth_attack_503_total', metric: 'tn3_auth_attack_503_total' },
    { name: 'order_create_201_total', metric: 'tn3_order_create_201_total' },
    { name: 'foods_503_leak_total', metric: 'tn3_foods_503_leak_total' },
    { name: 'orders_503_leak_total', metric: 'tn3_orders_503_leak_total' },
  ],
  expectedStatuses: [200, 201, 204, 400, 401, 403, 409, 429, 503],
  internalErrorMetric: 'tn3_err_500_internal',
});

function buildScenarios() {
  if (PROFILE === 'smoke') {
    return {
      tn3_smoke: {
        executor: 'constant-vus',
        vus: 5,
        duration: '25s',
        gracefulStop: '5s',
      },
    };
  }
  return {
    tn3_auth_resilience: {
      executor: 'ramping-vus',
      startVUs: 20,
      stages: [
        { duration: '45s', target: 80 },
        { duration: '1m30s', target: 200 },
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

function spoofedIpHeader(prefix, vu, iter) {
  const octet = ((vu * 31 + iter * 17) % 250) + 1;
  return { 'X-Forwarded-For': `${prefix}.${octet}` };
}

function buildUniquePhone(vu, iter) {
  function buildUniquePhone(prefix, vu, iter) {
    const seq = (vu * 10000 + iter) % 10000000;
    return `098${String(seq).padStart(7, '0')}`;
    return `${prefix}${String(seq).padStart(7, '0')}`;
  }

  function maybeResetRegWindow(nowMs) {
    if (vuRegWindowStartMs === 0 || nowMs - vuRegWindowStartMs >= LEGIT_WINDOW_RESET_MS) {
      vuRegWindowStartMs = nowMs;
      vuRegInWindow = 0;
    }
  }

  function recordAuthOutcome(isAttacker, res, okStatus) {
    if (isAttacker) {
      api.inc('auth_attack_total');
      if (res.status === 429) {
        api.inc('auth_attack_429_total');
      } else if (res.status === 503) {
        api.inc('auth_attack_503_total');
      }
      return;
    }
    api.inc('auth_legit_total');
    if (res.status === okStatus) {
      api.inc('auth_legit_ok_total');
    } else if (res.status === 429) {
      api.inc('auth_legit_429_total');
    } else if (res.status === 503) {
      api.inc('auth_legit_503_total');
    }
  }

  function registerLegitAccount(vu, iter) {
    const email = `tn3.legit.${vu}.${iter}@byteme.example`;
    const payload = {
      fullName: `TN3 Legit ${vu} ${iter}`,
      email,
      phone: buildUniquePhone('096', vu, iter),
      password: ACCOUNT_PASSWORD,
      confirmPassword: ACCOUNT_PASSWORD,
    };
    const res = api.call('auth_register', `${BASE_URL}/api/auth/register`, payload, null);
    if (res.status !== 429 && res.status !== 503) {
      vuRegInWindow += 1;
    }
    if (res.status === 201) {
      vuAccount = { email, loginCount: 0 };
      api.inc('auth_register_201_total');
    }
    recordAuthOutcome(false, res, 201);
    return res;
  }

  export default function () {
    const { customers, admin: adminToken } = tokensBundle[0];
    const vu = __VU;
    const iter = __ITER;
    const slot = (vu + iter) % 10;
    const customerToken = customers[(vu - 1) % customers.length];

    const isAttacker = vu % 5 === 0;

    if (slot <= 5) {
      // 1. Background menu reads (~60%): must stay isolated from auth storm (0 x 503/429).
      let res;
      if (slot <= 1) {
        res = api.call('foods_list', `${BASE_URL}/api/foods`, null, null);
      } else if (slot <= 3) {
        const catId = (slot % 2) + 1;
        res = api.call('foods_list', http.url`${BASE_URL}/api/foods?categoryId=${catId}`, null, null);
      } else {
        const foodId = ((vu + iter) % 6) + 1;
        res = api.call('food_detail', http.url`${BASE_URL}/api/foods/${foodId}`, null, null);
      }
      if (res.status === 503) {
        api.inc('foods_503_leak_total');
      }
    } else if (slot === 6) {
      // 2. Background order write (~10%): verify servlet threads remain healthy for DB writes.
      const foodId = ((vu + iter) % 6) + 1;
      const addRes = api.call('cart_add', `${BASE_URL}/api/cart/items`, { foodId, quantity: 1 }, customerToken);
      if (addRes.status === 503) {
        api.inc('orders_503_leak_total');
      }
      const orderRes = api.call(
        'order_create',
        `${BASE_URL}/api/orders`,
        {
          orderType: 'DINE_IN',
          tableNumber: `T${String((vu % 50) + 1).padStart(2, '0')}`,
          paymentMethod: 'CASH',
          note: 'tn3',
        },
        customerToken
      );
      if (orderRes.status === 201 && orderRes.body && orderRes.body.id) {
        api.inc('order_create_201_total');
      } else if (orderRes.status === 503) {
        api.inc('orders_503_leak_total');
      }
    } else if (slot === 7 || slot === 8) {
      // 3. Login storm (~20%): valid (200), wrong password (401), missing email (dummyHash), hot-email spam + spoofed XFF.
      const sub = (vu * 7 + iter) % 4;
      // 3. Login traffic (~20%): 20% VUs act as attacker storm (shared 127.0.2.1 + spoofed XFF), 80% VUs as legit customers (dedicated IP).
      const loginUrl = `${BASE_URL}/api/auth/token`;
      let payload;
      let extraHeaders = null;
      if (isAttacker) {
        const sub = (vu * 7 + iter) % 4;
        let payload;
        let extraHeaders = null;

        if (sub === 0) {
          if (sub === 0) {
            const hotEmail = LOGIN_HOT_EMAILS[(vu + iter) % LOGIN_HOT_EMAILS.length];
            payload = { email: hotEmail, password: 'WrongSpamPassword!2026' };
            extraHeaders = spoofedIpHeader('203.0.113', vu, iter);
            api.inc('auth_spoofed_xff_total');
          } else if (sub === 1) {
            payload = { email: `tn3.missing.${vu}.${iter}@byteme.example`, password: 'DummyHashProbe!2026' };
            api.inc('auth_dummy_hash_total');
          } else if (sub === 2) {
            const email = LOGIN_VALID_EMAILS[(vu + iter) % LOGIN_VALID_EMAILS.length];
            payload = { email, password: 'WrongPassword!999' };
          } else {
            const hotEmail = LOGIN_HOT_EMAILS[(vu + iter) % LOGIN_HOT_EMAILS.length];
            payload = { email: hotEmail, password: 'WrongSpamPassword!2026' };
            extraHeaders = spoofedIpHeader('203.0.113', vu, iter);
            api.inc('auth_spoofed_xff_total');
          }

          const res = api.call('auth_login', loginUrl, payload, null, extraHeaders);
          if (res.status === 200) {
            api.inc('auth_login_200_total');
          }
          recordAuthOutcome(true, res, 200);
        } else if (LOCAL_IPS_ENABLED) {
          maybeResetRegWindow(Date.now());
          if (!vuAccount || vuAccount.loginCount >= LEGIT_MAX_LOGINS_PER_EMAIL) {
            if (vuRegInWindow < LEGIT_MAX_REGS_PER_WINDOW) {
              registerLegitAccount(vu, iter);
            } else if (vuAccount) {
              const res = api.call('auth_login', loginUrl, { email: vuAccount.email, password: ACCOUNT_PASSWORD }, null);
              if (res.status !== 429 && res.status !== 503) {
                vuAccount.loginCount += 1;
              }
              if (res.status === 200) {
                api.inc('auth_login_200_total');
              }
              recordAuthOutcome(false, res, 200);
            } else {
              const res = api.call('foods_list', `${BASE_URL}/api/foods`, null, null);
              if (res.status === 503) {
                api.inc('foods_503_leak_total');
              }
            }
          } else {
            const res = api.call('auth_login', loginUrl, { email: vuAccount.email, password: ACCOUNT_PASSWORD }, null);
            if (res.status !== 429 && res.status !== 503) {
              vuAccount.loginCount += 1;
            }
            if (res.status === 200) {
              api.inc('auth_login_200_total');
            }
            recordAuthOutcome(false, res, 200);
          }
        } else {
          const email = LOGIN_VALID_EMAILS[(vu + iter) % LOGIN_VALID_EMAILS.length];
          payload = { email, password: ACCOUNT_PASSWORD };
        } else if (sub === 1) {
          const email = LOGIN_VALID_EMAILS[(vu + iter) % LOGIN_VALID_EMAILS.length];
          payload = { email, password: 'WrongPassword!999' };
        } else if (sub === 2) {
          payload = { email: `tn3.missing.${vu}.${iter}@byteme.example`, password: 'DummyHashProbe!2026' };
          api.inc('auth_dummy_hash_total');
        } else {
          const hotEmail = LOGIN_HOT_EMAILS[(vu + iter) % LOGIN_HOT_EMAILS.length];
          payload = { email: hotEmail, password: 'WrongSpamPassword!2026' };
          extraHeaders = spoofedIpHeader('203.0.113', vu, iter);
          api.inc('auth_spoofed_xff_total');
          const res = api.call('auth_login', loginUrl, { email, password: ACCOUNT_PASSWORD }, null);
          if (res.status === 200) {
            api.inc('auth_login_200_total');
          }
          recordAuthOutcome(false, res, 200);
        }

        const res = api.call('auth_login', loginUrl, payload, null, extraHeaders);
        if (res.status === 200) {
          api.inc('auth_login_200_total');
        }
      } else {
        // 4. Register storm (~10%): fresh registrations >30/IP (with spoofed XFF), duplicate (409), mismatch (400).
        const sub = (vu * 5 + iter) % 5;
        const regUrl = `${BASE_URL}/api/auth/register`;
        let payload;
        let extraHeaders = null;
        // 4. Register traffic (~10%): attacker VUs flood register + spoofed XFF; legit VUs register within quota.
        if (isAttacker) {
          const sub = (vu * 5 + iter) % 5;
          const regUrl = `${BASE_URL}/api/auth/register`;
          let payload;
          let extraHeaders = null;

          if (sub <= 2) {
            payload = {
              fullName: `TN3 Reg ${vu} ${iter}`,
              email: `tn3.reg.${vu}.${iter}@byteme.example`,
              phone: buildUniquePhone(vu, iter),
              password: ACCOUNT_PASSWORD,
              confirmPassword: ACCOUNT_PASSWORD,
            };
            extraHeaders = spoofedIpHeader('198.51.100', vu, iter);
            api.inc('auth_spoofed_xff_total');
          } else if (sub === 3) {
            payload = {
              fullName: 'TN3 Duplicate Probe',
              email: LOGIN_HOT_EMAILS[0],
              phone: '0931000001',
              password: ACCOUNT_PASSWORD,
              confirmPassword: ACCOUNT_PASSWORD,
            };
            if (sub <= 2) {
              payload = {
                fullName: `TN3 Reg ${vu} ${iter}`,
                email: `tn3.reg.${vu}.${iter}@byteme.example`,
                phone: buildUniquePhone('098', vu, iter),
                password: ACCOUNT_PASSWORD,
                confirmPassword: ACCOUNT_PASSWORD,
              };
              extraHeaders = spoofedIpHeader('198.51.100', vu, iter);
              api.inc('auth_spoofed_xff_total');
            } else if (sub === 3) {
              payload = {
                fullName: 'TN3 Duplicate Probe',
                email: LOGIN_HOT_EMAILS[0],
                phone: '0931000001',
                password: ACCOUNT_PASSWORD,
                confirmPassword: ACCOUNT_PASSWORD,
              };
            } else {
              payload = {
                fullName: 'TN3 Mismatch Probe',
                email: `tn3.mismatch.${vu}.${iter}@byteme.example`,
                phone: buildUniquePhone('098', vu + 500, iter),
                password: ACCOUNT_PASSWORD,
                confirmPassword: 'DifferentPassword!2026',
              };
            }

            const res = api.call('auth_register', regUrl, payload, null, extraHeaders);
            if (res.status === 201) {
              api.inc('auth_register_201_total');
            }
            recordAuthOutcome(true, res, 201);
          } else {
            payload = {
              fullName: 'TN3 Mismatch Probe',
              email: `tn3.mismatch.${vu}.${iter}@byteme.example`,
              phone: buildUniquePhone(vu + 500, iter),
              password: ACCOUNT_PASSWORD,
              confirmPassword: 'DifferentPassword!2026',
            };
            maybeResetRegWindow(Date.now());
            if (vuRegInWindow < LEGIT_MAX_REGS_PER_WINDOW) {
              registerLegitAccount(vu, iter);
            } else {
              const res = api.call('foods_list', `${BASE_URL}/api/foods`, null, null);
              if (res.status === 503) {
                api.inc('foods_503_leak_total');
              }
            }
          }

          const res = api.call('auth_register', regUrl, payload, null, extraHeaders);
          if (res.status === 201) {
            api.inc('auth_register_201_total');
          }
        }

        // 5. Periodic /actuator/metrics/{name} RBAC probe: ADMIN -> 200, CUSTOMER -> 403.
        if (iter === 0 || iter % 8 === 0) {
          const metricName = ACTUATOR_PROBE_METRICS[(vu + iter) % ACTUATOR_PROBE_METRICS.length];
          const probeToken = (vu + iter) % 2 === 0 ? adminToken : customerToken;
          api.call('actuator_metrics', http.url`${BASE_URL}/actuator/metrics/${metricName}`, null, probeToken);
        }

        sleep(0.15 + (vu % 5) * 0.03);
      }

      export function handleSummary(data) {
        return api.buildSummary(data);
      }
