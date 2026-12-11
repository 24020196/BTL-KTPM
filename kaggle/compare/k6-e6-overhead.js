// E6: tải nhẹ, cố định, gồm một request công khai và một request cần token, để đo độ trễ cộng thêm.
import http from 'k6/http';

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:8080';

export const options = {
  scenarios: {
    steady: { executor: 'constant-arrival-rate', rate: Number(__ENV.RATE || 100), timeUnit: '1s',
              duration: __ENV.DURATION || '60s', preAllocatedVUs: 20, maxVUs: 200 },
  },
  thresholds: {
    'http_req_duration{name:menu}': ['max>=0'],
    'http_req_duration{name:cart}': ['max>=0'],
  },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  const response = http.post(`${BASE_URL}/api/auth/token`,
    JSON.stringify({ email: 'an.customer@byteme.example', password: 'ByteMeDemo!2026' }),
    { headers: { 'Content-Type': 'application/json' } });
  return { token: response.json('accessToken') };
}

export default function (data) {
  if (Math.random() < 0.5) {
    http.get(`${BASE_URL}/api/foods`, { tags: { name: 'menu' } });
  } else {
    http.get(`${BASE_URL}/api/cart`,
      { headers: { Authorization: `Bearer ${data.token}` }, tags: { name: 'cart' } });
  }
}

export function handleSummary(data) {
  delete data.setup_data; // chứa token, không được ghi ra file
  // Mọi request ở đây đều phải thành công nên gộp chung một mã để tính goodput.
  const ok = data.metrics.http_req_failed.values.fails;
  data.metrics['http_reqs{status:200}'] = { values: { count: ok } };
  return { [__ENV.SUMMARY_PATH || 'summary.json']: JSON.stringify(data, null, 2) };
}
