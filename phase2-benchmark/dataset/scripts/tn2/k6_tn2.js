import http from 'k6/http';
import { sleep } from 'k6';
import { createCollector, loadTokens, SUMMARY_TREND_STATS } from '../common/k6_common.js';

// TN2 (Cache-Aside + Logical CQRS on the menu read path): one unified flow for every VU, identical in all 3 rounds.
// Pure raw-metrics collector: no `thresholds`, no PASS/FAIL logic (see phase2-benchmark-playbook).

const BASE_URL = (__ENV.BASE_URL || 'http://127.0.0.1:8080').replace(/\/+$/, '');
const PROFILE = (__ENV.PROFILE || 'full').toLowerCase(); // full | smoke | redis
const ROUND = (__ENV.ROUND || 'v2_cqrs').toLowerCase();
const SUMMARY_PATH = __ENV.SUMMARY_PATH || 'http_metrics.json';

// Flow mix: every VU walks a deterministic cycle of 1000 slots (same mix for all rounds).
//   ADMIN_SLOTS  : admin edit cycles (each cycle bumps the menu version 3 times, see adminCycle()).
//   ORDER_SLOTS  : cart + checkout (+ cancel) iterations, they fire StockChangedEvent.
//   SEARCH_SLOTS : /api/foods/search (not cached on purpose, stays in FoodService).
//   the rest     : menu reads (list / category / detail).
// The spec draft used 5% admin edits. At ~hundreds of iterations per second that bumps the version tens of times
// per second and makes the metadata cache useless by construction, so the default here is 0.1% and it is tunable.
const SLOT_CYCLE = 1000;
const ADMIN_SLOTS = Number(__ENV.ADMIN_SLOTS || (PROFILE === 'smoke' ? 20 : 1));
const ORDER_SLOTS = Number(__ENV.ORDER_SLOTS || 150);
const SEARCH_SLOTS = Number(__ENV.SEARCH_SLOTS || 100);

const tokensBundle = loadTokens('tn2_tokens', 'TOKENS_FILE', (parsed) => {
  const minCustomers = PROFILE === 'smoke' ? 5 : 320;
  if (!parsed || !parsed.admin || !Array.isArray(parsed.employees) || parsed.employees.length < 2) {
    throw new Error('TOKENS_FILE must contain admin and at least 2 employee tokens');
  }
  if (!Array.isArray(parsed.customers) || parsed.customers.length < minCustomers) {
    throw new Error(`TOKENS_FILE must contain at least ${minCustomers} customer tokens`);
  }
});

const HOT_FOODS = [1, 2, 3];
const CATEGORY_IDS = [1, 2, 3, 4];
const SEARCH_KEYWORDS = ['Phở', 'Bún', 'Cơm', 'Bánh', 'Trà', 'Cà phê'];

const ERROR_MAP = {
  '409:CONFLICT': { metric: 'tn2_err_409_conflict', key: '409_CONFLICT', kind: 'db' },
  '409:DB_DEADLOCK': { metric: 'tn2_err_409_db_deadlock', key: '409_DB_DEADLOCK', kind: 'db' },
  '409:CONCURRENT_UPDATE': { metric: 'tn2_err_409_concurrent_update', key: '409_CONCURRENT_UPDATE', kind: 'db' },
  '503:DB_LOCK_TIMEOUT': { metric: 'tn2_err_503_db_lock_timeout', key: '503_DB_LOCK_TIMEOUT', kind: 'db' },
  '503:DB_QUERY_TIMEOUT': { metric: 'tn2_err_503_db_query_timeout', key: '503_DB_QUERY_TIMEOUT', kind: 'db' },
  '503:DB_POOL_EXHAUSTED': { metric: 'tn2_err_503_db_pool_exhausted', key: '503_DB_POOL_EXHAUSTED', kind: 'db' },
  '503:DB_TRANSIENT_FAILURE': { metric: 'tn2_err_503_db_transient_failure', key: '503_DB_TRANSIENT_FAILURE', kind: 'db' },
  '400:EMPTY_CART': { metric: 'tn2_biz_400_empty_cart', key: '400_EMPTY_CART', kind: 'biz' },
  '404:FOOD_NOT_FOUND': { metric: 'tn2_biz_404_food_not_found', key: '404_FOOD_NOT_FOUND', kind: 'biz' },
  '409:INSUFFICIENT_STOCK': { metric: 'tn2_biz_409_insufficient_stock', key: '409_INSUFFICIENT_STOCK', kind: 'biz' },
  '409:FOOD_UNAVAILABLE': { metric: 'tn2_biz_409_food_unavailable', key: '409_FOOD_UNAVAILABLE', kind: 'biz' },
  '409:FOOD_NAME_CONFLICT': { metric: 'tn2_biz_409_food_name_conflict', key: '409_FOOD_NAME_CONFLICT', kind: 'biz' },
  '409:INVALID_ORDER_TRANSITION': { metric: 'tn2_biz_409_invalid_order_transition', key: '409_INVALID_ORDER_TRANSITION', kind: 'biz' },
};

// `menu_read` is one definition used for the three read URL shapes (list, category, detail) so that its p95/p99/p99.9
// are the combined menu-read latency. Per-shape counts come from the extra counters below.
const ENDPOINT_DEFS = {
  menu_read: { method: 'GET', ok: [200], biz: [] },
  menu_search: { method: 'GET', ok: [200], biz: [] },
  cart_add: { method: 'POST', ok: [200], biz: ['409:FOOD_UNAVAILABLE'] },
  order_create: {
    method: 'POST',
    ok: [201],
    biz: ['400:EMPTY_CART', '409:INSUFFICIENT_STOCK', '409:FOOD_UNAVAILABLE'],
    validateOk: (body) => Boolean(body && body.id),
  },
  order_cancel: { method: 'DELETE', ok: [200], biz: ['409:INVALID_ORDER_TRANSITION'] },
  order_update_status: { method: 'PUT', ok: [200], biz: ['409:INVALID_ORDER_TRANSITION'] },
  food_create: {
    method: 'POST',
    ok: [201],
    biz: [],
    validateOk: (body) => Boolean(body && body.id),
  },
  food_update: { method: 'PUT', ok: [200], biz: ['409:FOOD_NAME_CONFLICT'] },
  food_delete: { method: 'DELETE', ok: [204], biz: ['404:FOOD_NOT_FOUND'] },
};

const api = createCollector({
  experimentId: 'TN2',
  round: ROUND,
  profile: PROFILE,
  baseUrl: BASE_URL,
  summaryPath: SUMMARY_PATH,
  endpointDefs: ENDPOINT_DEFS,
  errorMap: ERROR_MAP,
  extraCounters: [
    { name: 'order_create_201_total', metric: 'order_create_201_total' },
    { name: 'menu_list_total', metric: 'tn2_menu_list_total' },
    { name: 'menu_category_total', metric: 'tn2_menu_category_total' },
    { name: 'menu_detail_total', metric: 'tn2_menu_detail_total' },
    { name: 'admin_cycle_total', metric: 'tn2_admin_cycle_total' },
  ],
  expectedStatuses: [200, 201, 204, 400, 404, 409, 503],
  internalErrorMetric: 'tn2_err_500_internal',
});

function buildScenarios() {
  if (PROFILE === 'smoke') {
    return {
      tn2_smoke: {
        executor: 'constant-vus',
        vus: 5,
        duration: '25s',
        gracefulStop: '5s',
      },
    };
  }
  if (PROFILE === 'redis') {
    // Short moderate load used only for the Redis stop/start phase driven by runner_tn2.py.
    return {
      tn2_redis_phase: {
        executor: 'constant-vus',
        vus: 50,
        duration: '45s',
        gracefulStop: '5s',
      },
    };
  }
  // Ramp 30 -> 120 -> 320 VUs over 3 minutes (320 customers are seeded, one per VU at the peak).
  return {
    tn2_ramp: {
      executor: 'ramping-vus',
      startVUs: 30,
      stages: [
        { duration: '45s', target: 120 },
        { duration: '60s', target: 320 },
        { duration: '75s', target: 320 },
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

function foodPayload(categoryId, name, description, price, stockQuantity) {
  return { categoryId, name, description, price, imageUrl: null, stockQuantity, status: 'ACTIVE' };
}

function slotOf(vu, iter) {
  return (iter * 37 + vu * 101) % SLOT_CYCLE;
}

// Menu reads: list, 4 category lists, 3 hot-food details (8 shapes, rotated per VU/iteration).
function menuRead(vu, iter, token) {
  const shape = (vu + iter) % 8;
  if (shape === 0) {
    api.call('menu_read', `${BASE_URL}/api/foods`, null, token);
    api.inc('menu_list_total');
  } else if (shape <= 4) {
    api.call('menu_read', http.url`${BASE_URL}/api/foods?categoryId=${CATEGORY_IDS[shape - 1]}`, null, token);
    api.inc('menu_category_total');
  } else {
    api.call('menu_read', http.url`${BASE_URL}/api/foods/${HOT_FOODS[shape - 5]}`, null, token);
    api.inc('menu_detail_total');
  }
}

function menuSearch(vu, iter, token) {
  const keyword = encodeURIComponent(SEARCH_KEYWORDS[(vu * 3 + iter) % SEARCH_KEYWORDS.length]);
  const categoryId = CATEGORY_IDS[(vu + iter) % CATEGORY_IDS.length];
  api.call('menu_search', http.url`${BASE_URL}/api/foods/search?q=${keyword}&categoryId=${categoryId}`, null, token);
}

// Checkout path: 1-2 cart adds on hot foods, order, then (by branch) customer cancel / employee cancel / leave it.
function orderCycle(vu, iter, customerToken, employeeToken) {
  const mix = vu + iter;
  const itemCount = mix % 3 === 0 ? 2 : 1;
  for (let i = 0; i < itemCount; i += 1) {
    api.call('cart_add', `${BASE_URL}/api/cart/items`, { foodId: HOT_FOODS[(mix + i) % HOT_FOODS.length], quantity: 1 }, customerToken);
  }
  const created = api.call(
    'order_create',
    `${BASE_URL}/api/orders`,
    { orderType: 'DINE_IN', tableNumber: `B${String(vu).padStart(3, '0')}`, paymentMethod: 'CASH', note: 'tn2' },
    customerToken,
  );
  if (created.status !== 201 || !created.body || !created.body.id) {
    return;
  }
  api.inc('order_create_201_total');
  const orderId = created.body.id;
  const branch = mix % 4;
  if (branch === 0) {
    api.call('order_cancel', http.url`${BASE_URL}/api/orders/${orderId}`, null, customerToken);
  } else if (branch === 1) {
    api.call('order_update_status', http.url`${BASE_URL}/api/orders/${orderId}/status`, { status: 'CANCELLED' }, employeeToken);
  }
}

// Admin cycle: create a side food, try a name clash on food 4 (must be rejected and roll back), update the new food,
// then retire it. Three of the four calls publish MenuChangedEvent (version bump); the rejected one must not.
function adminCycle(vu, iter, adminToken) {
  const name = `TN2 mon phu ${vu}-${iter}`;
  const created = api.call('food_create', `${BASE_URL}/api/foods`, foodPayload(3, name, 'TN2 side food', 30000, 50), adminToken);
  api.call('food_update', http.url`${BASE_URL}/api/foods/${4}`, foodPayload(3, 'Phở bò tái', 'TN2 name clash', 35000, null), adminToken);
  if (created.status === 201 && created.body && created.body.id) {
    const newId = created.body.id;
    api.call(
      'food_update',
      http.url`${BASE_URL}/api/foods/${newId}`,
      foodPayload(3, name, `TN2 side food updated vu=${vu} iter=${iter}`, 30000 + ((vu + iter) % 5) * 1000, null),
      adminToken,
    );
    api.call('food_delete', http.url`${BASE_URL}/api/foods/${newId}`, null, adminToken);
  }
  api.inc('admin_cycle_total');
}

export default function () {
  const { customers, employees, admin: adminToken } = tokensBundle[0];
  const vu = __VU;
  const iter = __ITER;
  const customerToken = customers[(vu - 1) % customers.length];
  const employeeToken = employees[(vu + iter) % employees.length];

  let slot = slotOf(vu, iter);
  if (PROFILE === 'smoke' && iter === 0) {
    // Make sure every flow runs at least once in the short smoke profile.
    slot = vu === 1 ? 0 : vu === 2 ? ADMIN_SLOTS : vu === 3 ? ADMIN_SLOTS + ORDER_SLOTS : slot;
  }

  if (slot < ADMIN_SLOTS) {
    adminCycle(vu, iter, adminToken);
  } else if (slot < ADMIN_SLOTS + ORDER_SLOTS) {
    orderCycle(vu, iter, customerToken, employeeToken);
  } else if (slot < ADMIN_SLOTS + ORDER_SLOTS + SEARCH_SLOTS) {
    menuSearch(vu, iter, customerToken);
  } else {
    menuRead(vu, iter, customerToken);
  }

  sleep(0.2 + (vu % 5) * 0.05);
}

export function handleSummary(data) {
  return api.buildSummary(data);
}
