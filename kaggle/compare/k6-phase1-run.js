// Chạy nguyên kịch bản Phase 1, chỉ bổ sung phần đếm theo mã trạng thái và theo từng API.
// Tải sinh ra giống hệt k6-phase1.js.
import * as base from "./k6-phase1.js";

const BASE_URL = "http://localhost:8080";
const STATUSES = [0, 200, 201, 400, 401, 403, 404, 409, 429, 500, 502, 503, 504];
const URLS = [
  `${BASE_URL}/api/foods`,
  `${BASE_URL}/api/foods/search?q=ph%E1%BB%9F`,
  `${BASE_URL}/api/cart`,
  `${BASE_URL}/api/auth/token`,
];

// k6 chỉ đưa số liệu theo thẻ vào báo cáo khi có ngưỡng khai báo cho thẻ đó.
const extra = {};
for (const status of STATUSES) extra[`http_reqs{status:${status}}`] = ["count>=0"];
for (const url of URLS) extra[`http_req_duration{url:${url}}`] = ["max>=0"];
// Độ trễ riêng của request thành công, và số lần bị từ chối theo từng API.
extra["http_req_duration{expected_response:true}"] = ["max>=0"];
for (const url of URLS) {
  extra[`http_req_duration{url:${url},expected_response:true}`] = ["max>=0"];
  for (const status of [429, 503]) extra[`http_reqs{url:${url},status:${status}}`] = ["count>=0"];
}

export const options = Object.assign({}, base.options, {
  thresholds: Object.assign({}, base.options.thresholds, extra),
  summaryTrendStats: ["avg", "med", "p(90)", "p(95)", "p(99)", "max"],
});

export const setup = base.setup;
export default base.default;

export function handleSummary(data) {
  delete data.setup_data; // chứa access token, không ghi ra file
  return { [__ENV.SUMMARY_PATH]: JSON.stringify(data, null, 2) };
}
