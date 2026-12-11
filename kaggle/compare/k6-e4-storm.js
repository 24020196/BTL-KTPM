// E4: tải thực đơn và nghiệp vụ nhân viên chạy suốt; ở giữa có một "cơn bão" từ phía khách.
import http from 'k6/http';
import { Counter } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:8080';
const PASSWORD = 'ByteMeDemo!2026';
const BASELINE = Number(__ENV.BASELINE_SECONDS || 30);
const STORM = Number(__ENV.STORM_SECONDS || 60);
const RECOVERY = Number(__ENV.RECOVERY_SECONDS || 45);
const CUSTOMERS = ['an.customer@byteme.example', 'binh.customer@byteme.example', 'chi.customer@byteme.example'];

const authBusy = new Counter('shed_auth_busy');
const overloaded = new Counter('shed_service_overloaded');

function steady(exec, rate) {
  return { executor: 'constant-arrival-rate', exec, rate, timeUnit: '1s',
           duration: `${BASELINE + STORM + RECOVERY}s`, preAllocatedVUs: 20, maxVUs: 200 };
}

function storm(exec, rate) {
  return { executor: 'constant-arrival-rate', exec, rate: Number(rate), timeUnit: '1s',
           startTime: `${BASELINE}s`, duration: `${STORM}s`, preAllocatedVUs: 50, maxVUs: 300,
           gracefulStop: '10s' };
}

// Khai báo ngưỡng luôn đạt chỉ để k6 ghi số request theo từng mã trạng thái vào báo cáo.
const STATUS_COUNTS = Object.fromEntries(
  [0, 200, 201, 400, 401, 409, 429, 500, 502, 503, 504].map((s) => [`http_reqs{status:${s}}`, ['count>=0']]));

export const options = {
  thresholds: STATUS_COUNTS,
  scenarios: {
    menu: steady('menu', 50),
    ops: steady('ops', 5),
    auth_storm: storm('auth', __ENV.AUTH_RATE || 100),
    search_storm: storm('search', __ENV.SEARCH_RATE || 100),
    write_storm: storm('write', __ENV.WRITE_RATE || 60),
  },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
};

function json(body) {
  return JSON.stringify(body);
}

function login(email) {
  return http.post(`${BASE_URL}/api/auth/token`, json({ email, password: PASSWORD }),
    { headers: { 'Content-Type': 'application/json' }, tags: { name: 'setup' } }).json('accessToken');
}

export function setup() {
  return { employee: login('huong.employee@byteme.example'), customers: CUSTOMERS.map(login) };
}

function count(response) {
  if (response.status !== 503) return;
  const body = String(response.body);
  if (body.includes('AUTH_BUSY')) authBusy.add(1);
  else if (body.includes('SERVICE_OVERLOADED')) overloaded.add(1);
}

export function menu() {
  count(http.get(`${BASE_URL}/api/foods`, { tags: { name: 'menu' } }));
}

export function ops(data) {
  count(http.get(`${BASE_URL}/api/orders`,
    { headers: { Authorization: `Bearer ${data.employee}` }, tags: { name: 'ops' } }));
}

export function auth() {
  const headers = { 'Content-Type': 'application/json' };
  if (Math.random() < 0.8) {
    const email = CUSTOMERS[Math.floor(Math.random() * CUSTOMERS.length)];
    count(http.post(`${BASE_URL}/api/auth/token`, json({ email, password: PASSWORD }),
      { headers, tags: { name: 'login' } }));
    return;
  }
  const id = `${Date.now() % 100000}${Math.floor(Math.random() * 1000)}`;
  count(http.post(`${BASE_URL}/api/auth/register`, json({
    fullName: 'Khach tai', email: `e4.${id}@byteme.example`, phone: `07${id.padStart(8, '0')}`,
    password: PASSWORD, confirmPassword: PASSWORD,
  }), { headers, tags: { name: 'register' } }));
}

export function search() {
  count(http.get(`${BASE_URL}/api/foods/search?q=ph`, { tags: { name: 'search' } }));
}

export function write(data) {
  const token = data.customers[Math.floor(Math.random() * data.customers.length)];
  count(http.post(`${BASE_URL}/api/cart/items`,
    json({ foodId: 1 + Math.floor(Math.random() * 10), quantity: 1 }),
    { headers: { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' },
      tags: { name: 'customer_write' } }));
}

export function handleSummary(data) {
  delete data.setup_data; // chứa token, không được ghi ra file
  return { [__ENV.SUMMARY_PATH || 'summary.json']: JSON.stringify(data, null, 2) };
}
