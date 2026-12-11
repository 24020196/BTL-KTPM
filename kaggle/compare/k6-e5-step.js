// Thí nghiệm E5, phần tải bậc thang: tăng dần số vòng mỗi giây để tìm mức tải cao nhất còn đạt SLO.
// Mỗi vòng là đúng một vòng của kịch bản Phase 1 (4 request). Giữa hai bậc nghỉ 5 giây.
import * as base from "./k6-phase1.js";

const STEPS = (__ENV.STEPS || "10,20,40,60,80,120,160").split(",").map(Number);
const SECONDS = Number(__ENV.STEP_SECONDS || 30);

const scenarios = {};
const thresholds = {};
STEPS.forEach((rate, index) => {
  const name = `step_${rate}`;
  scenarios[name] = {
    executor: "constant-arrival-rate",
    rate,
    timeUnit: "1s",
    duration: `${SECONDS}s`,
    startTime: `${index * (SECONDS + 5)}s`,
    preAllocatedVUs: 50,
    maxVUs: 600,
    gracefulStop: "5s",
  };
  // k6 chỉ báo số liệu theo thẻ khi có ngưỡng khai báo cho thẻ đó.
  thresholds[`http_reqs{scenario:${name}}`] = ["count>=0"];
  thresholds[`http_reqs{scenario:${name},expected_response:true}`] = ["count>=0"];
  thresholds[`http_req_duration{scenario:${name},expected_response:true}`] = ["max>=0"];
  thresholds[`dropped_iterations{scenario:${name}}`] = ["count>=0"];
});

export const options = {
  scenarios,
  thresholds,
  summaryTrendStats: ["avg", "med", "p(90)", "p(95)", "p(99)", "max"],
};

export const setup = base.setup;
export default base.default;

export function handleSummary(data) {
  delete data.setup_data; // chứa access token, không ghi ra file
  return { [__ENV.SUMMARY_PATH]: JSON.stringify(data, null, 2) };
}
