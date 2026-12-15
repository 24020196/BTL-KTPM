import http from 'k6/http';
import { sleep } from 'k6';
import { createCollector, loadTokens, SUMMARY_TREND_STATS } from '../common/k6_common.js';

const BASE_URL = (__ENV.BASE_URL || 'http://127.0.0.1:8080').replace(/\/+$/, '');
const PROFILE = (__ENV.PROFILE || 'full').toLowerCase();
const ROUND = (__ENV.ROUND || 'v3_retry').toLowerCase();
const SUMMARY_PATH = __ENV.SUMMARY_PATH || 'http_metrics.json';

const tokensBundle = loadTokens('tn1_tokens', 'TOKENS_FILE', (parsed) => {
  const minCustomers = PROFILE === 'smoke' ? 5 : 25;
  if (!parsed || !parsed.admin || !Array.isArray(parsed.employees) || parsed.employees.length < 2) {
    throw new Error('TOKENS_FILE must contain admin and at least 2 employee tokens');
  }
  if (!Array.isArray(parsed.customers) || parsed.customers.length < minCustomers) {
    throw new Error(`TOKENS_FILE must contain at least ${minCustomers} customer tokens`);
  }
});

const FOOD_METADATA = {
  1: { categoryId: 1, name: 'Phở bò tái', price: 65000.0 },
  2: { categoryId: 1, name: 'Phở gà', price: 60000.0 },
  3: { categoryId: 1, name: 'Bún chả Hà Nội', price: 70000.0 },
  4: { categoryId: 3, name: 'Bánh mì bò', price: 35000.0 },
};

const ERROR_MAP = {
  '409:CONFLICT': { metric: 'tn1_err_409_conflict', key: '409_CONFLICT', kind: 'db' },
  '409:DB_DEADLOCK': { metric: 'tn1_err_409_db_deadlock', key: '409_DB_DEADLOCK', kind: 'db' },
  '503:DB_LOCK_TIMEOUT': { metric: 'tn1_err_503_db_lock_timeout', key: '503_DB_LOCK_TIMEOUT', kind: 'db' },
  '409:CONCURRENT_UPDATE': { metric: 'tn1_err_409_concurrent_update', key: '409_CONCURRENT_UPDATE', kind: 'db' },
  '503:DB_QUERY_TIMEOUT': { metric: 'tn1_err_503_db_query_timeout', key: '503_DB_QUERY_TIMEOUT', kind: 'db' },
  '503:DB_POOL_EXHAUSTED': { metric: 'tn1_err_503_db_pool_exhausted', key: '503_DB_POOL_EXHAUSTED', kind: 'db' },
  '503:DB_TRANSIENT_FAILURE': { metric: 'tn1_err_503_db_transient_failure', key: '503_DB_TRANSIENT_FAILURE', kind: 'db' },
  '400:EMPTY_CART': { metric: 'tn1_biz_400_empty_cart', key: '400_EMPTY_CART', kind: 'biz' },
  '404:CART_ITEM_NOT_FOUND': { metric: 'tn1_biz_404_cart_item_not_found', key: '404_CART_ITEM_NOT_FOUND', kind: 'biz' },
  '409:INSUFFICIENT_STOCK': { metric: 'tn1_biz_409_insufficient_stock', key: '409_INSUFFICIENT_STOCK', kind: 'biz' },
  '409:FOOD_UNAVAILABLE': { metric: 'tn1_biz_409_food_unavailable', key: '409_FOOD_UNAVAILABLE', kind: 'biz' },
  '409:INVALID_ORDER_TRANSITION': { metric: 'tn1_biz_409_invalid_order_transition', key: '409_INVALID_ORDER_TRANSITION', kind: 'biz' },
};

const ENDPOINT_DEFS = {
  cart_add: { method: 'POST', ok: [200], biz: ['409:FOOD_UNAVAILABLE'] },
  cart_update: { method: 'PUT', ok: [200], biz: ['404:CART_ITEM_NOT_FOUND'] },
  cart_remove: { method: 'DELETE', ok: [200], biz: ['404:CART_ITEM_NOT_FOUND'] },
  order_create: {
    method: 'POST',
    ok: [201],
    biz: ['400:EMPTY_CART', '409:INSUFFICIENT_STOCK', '409:FOOD_UNAVAILABLE'],
    validateOk: (body) => Boolean(body && body.id),
  },
  order_cancel: { method: 'DELETE', ok: [200], biz: ['409:INVALID_ORDER_TRANSITION'] },
  order_confirm: { method: 'POST', ok: [200], biz: ['409:INVALID_ORDER_TRANSITION'] },
  order_update_status: { method: 'PUT', ok: [200], biz: ['409:INVALID_ORDER_TRANSITION'] },
  food_update: { method: 'PUT', ok: [200], biz: [] },
  food_delete: { method: 'DELETE', ok: [204], biz: [] },
};

const api = createCollector({
  experimentId: 'TN1',
  round: ROUND,
  profile: PROFILE,
  baseUrl: BASE_URL,
  summaryPath: SUMMARY_PATH,
  endpointDefs: ENDPOINT_DEFS,
  errorMap: ERROR_MAP,
  extraCounters: [{ name: 'order_create_201_total', metric: 'order_create_201_total' }],
  expectedStatuses: [200, 201, 204, 400, 404, 409, 503],
  internalErrorMetric: 'tn1_err_500_internal',
});

function buildScenarios() {
  if (PROFILE === 'smoke') {
    return {
      tn1_smoke: {
        executor: 'constant-vus',
        vus: 5,
        duration: '25s',
        gracefulStop: '5s',
      },
    };
  }
  return {
    tn1_average_load: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '30s', target: 55 },
        { duration: '2m', target: 55 },
        { duration: '30s', target: 0 },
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

function extractCartItemIds(cartDto) {
  if (!cartDto || !Array.isArray(cartDto.items)) {
    return [];
  }
  return cartDto.items.map((item) => item && item.id).filter((id) => id !== undefined && id !== null);
}

function foodUpdatePayload(foodId, description) {
  const meta = FOOD_METADATA[foodId];
  return {
    categoryId: meta.categoryId,
    name: meta.name,
    description,
    price: meta.price,
    imageUrl: null,
    stockQuantity: null,
    status: 'ACTIVE',
  };
}

export default function () {
  const { customers, employees, admin: adminToken } = tokensBundle[0];
  const iter = __ITER;
  const vu = __VU;
  const mix = vu + iter;

  const initialHotPool = PROFILE === 'smoke' ? Math.min(2, customers.length) : Math.min(25, customers.length);
  const customerToken = customers[iter === 0 ? (vu - 1) % initialHotPool : (vu - 1) % customers.length];
  const [emp0Token, emp1Token] = employees;
  const foodsOrder = mix % 2 === 0 ? [1, 2, 3] : [3, 2, 1];

  // 1. Cart creation & reverse-order item additions (POST /api/cart/items).
  const addUrl = `${BASE_URL}/api/cart/items`;
  let cartItemIds = [];
  if (iter === 0) {
    // Force concurrent first-time cart creation on the same userId (User -> Cart test).
    const firstTwo = api.batch([
      ['cart_add', addUrl, { foodId: foodsOrder[0], quantity: 1 }, customerToken],
      ['cart_add', addUrl, { foodId: foodsOrder[1], quantity: 1 }, customerToken],
    ]);
    for (const r of firstTwo) {
      if (r.status === 200) cartItemIds = extractCartItemIds(r.body);
    }
    const third = api.call('cart_add', addUrl, { foodId: foodsOrder[2], quantity: 1 }, customerToken);
    if (third.status === 200) cartItemIds = extractCartItemIds(third.body);
  } else {
    const itemCount = mix % 3 === 0 ? 2 : 3;
    for (let i = 0; i < itemCount; i += 1) {
      const res = api.call('cart_add', addUrl, { foodId: foodsOrder[i], quantity: 1 }, customerToken);
      if (res.status === 200) cartItemIds = extractCartItemIds(res.body);
    }
  }

  // 2. Cart update/remove (~20%, including concurrent batch with checkout) & Order checkout.
  const orderUrl = `${BASE_URL}/api/orders`;
  const orderPayload = {
    orderType: 'DINE_IN',
    tableNumber: `B${String(vu).padStart(2, '0')}`,
    paymentMethod: 'CASH',
    note: 'tn1',
  };
  const shouldMutateCart = cartItemIds.length > 0 && (mix % 5 === 0 || (PROFILE === 'smoke' && iter === 0 && vu <= 2));

  let checkoutParsed;
  if (shouldMutateCart) {
    const mutateEp = cartItemIds.length >= 2 && mix % 2 === 1 ? 'cart_remove' : 'cart_update';
    const mutateUrl = http.url`${BASE_URL}/api/cart/items/${cartItemIds[0]}`;
    const mutatePayload = mutateEp === 'cart_remove' ? null : { quantity: 2 };

    if (mix % 10 === 0 && cartItemIds.length >= 2) {
      // Test Cart X-lock contention between PUT/DELETE cart item and POST /api/orders.
      [checkoutParsed] = api.batch([
        ['order_create', orderUrl, orderPayload, customerToken],
        [mutateEp, mutateUrl, mutatePayload, customerToken],
      ]);
    } else {
      const mut = api.call(mutateEp, mutateUrl, mutatePayload, customerToken);
      if (mut.status === 200) cartItemIds = extractCartItemIds(mut.body);
      checkoutParsed = api.call('order_create', orderUrl, orderPayload, customerToken);
    }
  } else {
    checkoutParsed = api.call('order_create', orderUrl, orderPayload, customerToken);
  }

  let orderId = null;
  if (checkoutParsed.status === 201 && checkoutParsed.body && checkoutParsed.body.id) {
    api.inc('order_create_201_total');
    orderId = checkoutParsed.body.id;
  } else if (checkoutParsed.status === 409 && checkoutParsed.code === 'INSUFFICIENT_STOCK' && cartItemIds.length > 0) {
    api.call('cart_remove', http.url`${BASE_URL}/api/cart/items/${cartItemIds[0]}`, null, customerToken);
  }

  // 3. Order lifecycle contention (cancel, confirm, updateStatus).
  if (orderId !== null) {
    const cancelUrl = http.url`${BASE_URL}/api/orders/${orderId}`;
    const confirmUrl = http.url`${BASE_URL}/api/orders/${orderId}/confirm`;
    const statusUrl = http.url`${BASE_URL}/api/orders/${orderId}/status`;
    const branch = mix % 4;

    if (branch === 0) {
      api.batch([
        ['order_cancel', cancelUrl, null, customerToken],
        ['order_cancel', cancelUrl, null, customerToken],
      ]);
    } else if (branch === 1) {
      api.batch([
        ['order_confirm', confirmUrl, null, emp0Token],
        ['order_cancel', cancelUrl, null, customerToken],
      ]);
    } else if (branch === 2) {
      const conf = api.call('order_confirm', confirmUrl, null, emp0Token);
      if (conf.status === 200) {
        api.batch([
          ['order_update_status', statusUrl, { status: 'PROCESSING' }, emp0Token],
          ['order_update_status', statusUrl, { status: 'CANCELLED' }, emp1Token],
        ]);
      }
    } else {
      api.batch([
        ['order_confirm', confirmUrl, null, emp0Token],
        ['order_confirm', confirmUrl, null, emp1Token],
        ['order_update_status', statusUrl, { status: 'CANCELLED' }, emp0Token],
      ]);
    }
  }

  // 4. Admin food management contention (~10%, stockQuantity: null to preserve stock audit).
  if (mix % 10 === 0 || (iter === 0 && vu <= 2)) {
    const hotFoodId = (mix % 3) + 1;
    api.call('food_update', http.url`${BASE_URL}/api/foods/${hotFoodId}`, foodUpdatePayload(hotFoodId, `TN1 desc vu=${vu} iter=${iter}`), adminToken);
    if (mix % 2 === 0 || (iter === 0 && vu === 1)) {
      const food4Url = http.url`${BASE_URL}/api/foods/${4}`;
      api.call('food_delete', food4Url, null, adminToken);
      api.call('food_update', food4Url, foodUpdatePayload(4, `TN1 food4 active vu=${vu} iter=${iter}`), adminToken);
    }
  }

  sleep(0.2 + (vu % 5) * 0.05);
}

export function handleSummary(data) {
  return api.buildSummary(data);
}
