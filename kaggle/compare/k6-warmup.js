// Làm nóng JVM, connection pool và cache trước khi đo. Kết quả không được tính.
// Chỉ gọi API đọc công khai để không làm tăng bộ đếm giới hạn đăng nhập.
import http from "k6/http";
import { sleep } from "k6";

export const options = {
  vus: 10,
  duration: __ENV.WARMUP_DURATION || "60s",
};

export default function () {
  http.get("http://localhost:8080/api/foods");
  http.get("http://localhost:8080/api/foods/search?q=ph%E1%BB%9F");
  sleep(0.1);
}
