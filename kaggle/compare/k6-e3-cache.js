// Thí nghiệm E3: đọc thực đơn nặng, xen kẽ ghi giá/tồn kho và hỏi lặp một món không tồn tại.
// Dùng constant-arrival-rate: mọi biến thể nhận cùng số request mỗi giây, nên so được độ trễ và số SQL.
import http from "k6/http";
import { check } from "k6";
import { Counter } from "k6/metrics";

const BASE_URL = "http://localhost:8080";
const DURATION = __ENV.DURATION || "120s";
const READ_RATE = Number(__ENV.READ_RATE || 400);
const MISSING_FOOD_ID = 999999;
const STATUSES = [0, 200, 404, 429, 500, 502, 503, 504];

const writes = new Counter("admin_writes");

const thresholds = {
  "http_req_duration{name:menu}": ["max>=0"],
  "http_req_duration{name:not_found}": ["max>=0"],
};
for (const status of STATUSES) thresholds[`http_reqs{status:${status}}`] = ["count>=0"];

function arrival(exec, rate, timeUnit, vus) {
  return { executor: "constant-arrival-rate", exec, rate, timeUnit, duration: DURATION, preAllocatedVUs: vus, maxVUs: vus * 4 };
}

export const options = {
  scenarios: {
    menu_read: arrival("menuRead", READ_RATE, "1s", 100),
    not_found: arrival("notFound", 10, "1s", 5),
    admin_write: arrival("adminWrite", 1, "5s", 2),
  },
  thresholds,
  summaryTrendStats: ["avg", "med", "p(90)", "p(95)", "p(99)", "max"],
};

export function setup() {
  const res = http.post(
    `${BASE_URL}/api/auth/token`,
    JSON.stringify({ email: "admin@byteme.example", password: "ByteMeDemo!2026" }), // tài khoản mẫu trong seed.sql
    { headers: { "Content-Type": "application/json" } }
  );
  if (res.status !== 200) throw new Error(`Đăng nhập admin thất bại: ${res.status}`);
  return { token: res.json("accessToken") };
}

export function menuRead() {
  const dice = Math.random();
  let path = "/api/foods";
  if (dice > 0.85) path = `/api/foods?categoryId=${1 + Math.floor(Math.random() * 3)}`;
  else if (dice > 0.6) path = `/api/foods/${1 + Math.floor(Math.random() * 15)}`;
  const res = http.get(`${BASE_URL}${path}`, { tags: { name: "menu" } });
  check(res, { "đọc thực đơn trả 200": (r) => r.status === 200 });
}

export function notFound() {
  const res = http.get(`${BASE_URL}/api/foods/${MISSING_FOOD_ID}`, {
    tags: { name: "not_found" },
    responseCallback: http.expectedStatuses(404),
  });
  check(res, { "món không tồn tại trả 404": (r) => r.status === 404 });
}

// Đổi giá và tồn kho một món để buộc cache phải làm mới trong lúc đang đo.
export function adminWrite(data) {
  const id = 1 + Math.floor(Math.random() * 15);
  const current = http.get(`${BASE_URL}/api/foods/${id}`, { tags: { name: "admin_read" } });
  if (current.status !== 200) return;
  const food = current.json();
  const body = {
    categoryId: food.categoryId,
    name: food.name,
    description: food.description,
    price: food.price + (Math.random() < 0.5 ? 1000 : -1000),
    imageUrl: food.imageUrl,
    stockQuantity: 20 + Math.floor(Math.random() * 40),
    status: food.status,
  };
  const res = http.put(`${BASE_URL}/api/foods/${id}`, JSON.stringify(body), {
    headers: { "Content-Type": "application/json", Authorization: `Bearer ${data.token}` },
    tags: { name: "admin_write" },
  });
  if (check(res, { "admin cập nhật món trả 200": (r) => r.status === 200 })) writes.add(1);
}

export function handleSummary(data) {
  delete data.setup_data; // chứa access token, không ghi ra file
  return { [__ENV.SUMMARY_PATH]: JSON.stringify(data, null, 2) };
}
