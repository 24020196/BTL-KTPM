# Ghi chú Thí nghiệm Phase 2 — Các Vấn đề Đã Làm rõ

> [← Quay lại README chính](../../README.md) | [Báo cáo Thông số Benchmark](./phase2-benchmark-metrics-report.md) | [Khung Kaggle Phase 2](../../phase2-benchmark/README.md) | [Changelog TV1](../logs/tv1/changelog.md)
> Các đặc tả vòng lặp: [TN1](./tn1-concurrency-retry-spec.md) · [TN2](./tn2-cache-cqrs-spec.md) · [TN3](./tn3-auth-resilience-spec.md) · [TN4](./tn4-gatekeeper-parity-spec.md)

Tài liệu này lưu lại nguyên vẹn các nguyên tắc, giả định và quyết định kỹ thuật đã được làm rõ cho quá trình thiết kế và thực thi bộ thí nghiệm Phase 2.

---

## 1. Vai trò của Thí nghiệm & Quy trình Cải tiến Thực chứng

### 1.1. Vai trò của thí nghiệm
- **Không** cải tiến code chỉ dựa theo giả định AI gợi ý: AI có thể giả định đúng tình huống, nhưng giả định đó **chưa đủ cơ sở** để quyết định có nên triển khai cải tiến hay không.
- Quy trình chuẩn là **kiểm chứng bằng thực nghiệm lặp**:
  1. Agent gợi ý kịch bản hệ thống có thể gặp lỗi phù hợp.
  2. Bổ sung exception / HTTP code và viết kịch bản kiểm thử để **xác nhận lỗi xảy ra thực tế**.
  3. Tiến hành debug và cải tiến hệ thống bằng design pattern tương ứng.
  4. Lặp lại chu trình trên cho đến khi đạt kết quả mong muốn.

### 1.2. Nguồn gốc HTTP code tham gia phân tích lỗi
- Xuất phát từ các **exception có sẵn ở Phase 1**, hoặc **bổ sung thêm nếu cần thiết** để kiểm thử lại phần đã làm ở Base.

### 1.3. Cách thực hiện thí nghiệm (`Đã làm` vs `Sẽ làm`)
- **Đã làm:** Cải tiến code dựa trên tình huống giả định AI gợi ý, chưa xác thực từ Base trước khi cải tiến, chưa có bằng chứng thực tế.
- **Sẽ làm:**
  1. Xuất phát từ code **Phase 1** (tách một nhánh mới).
  2. Thêm dần các exception và tạo kịch bản kiểm thử.
  3. Tiến hành lấy bằng chứng bằng kiểm thử.
  4. Xác nhận bài kiểm thử đã được xử lý trên nhánh **Phase 2** (đã cải tiến).
  5. Sau khi xác nhận đã xử lý, đưa code phần cải tiến vào nhánh xuất phát từ Phase 1.
  6. Lặp lại chu trình (`thêm exception / kịch bản → lấy bằng chứng → xác nhận`) cho đến khi hoàn tất phần việc của mình.

---

## 2. Các Điểm Đã Làm rõ cho TN2 (Cache-Aside & Logical CQRS)

1. **Timeout bắt lỗi và mức timeout chung cho cả 3 vòng:**
   - Hiện tại đang sử dụng **chung mức mặc định** cho cả 3 vòng, **chưa quyết định** có sửa đổi timeout hay không.
   - Có thể điều chỉnh timeout nếu kết quả kiểm thử không đáp ứng kỳ vọng thu đủ số liệu phân tích cải tiến cho những pattern đã làm.
   - **Bản chất:** Timeout không đóng vai trò trực tiếp để bắt lỗi, nhưng với các bài kiểm thử ngắn mà đặt timeout quá dài thì có thể gây nhiễu hoặc sai lệch không mong muốn.
2. **Tài khoản khách hàng của mỗi VU:**
   - Mỗi VU được cấp **1 tài khoản khách riêng**, khởi tạo sẵn trong dữ liệu seed kiểm thử và được nạp mã xác thực ở file điều phối `.py`.
3. **Dữ liệu `seed.sql` và tồn kho món `1, 2, 3`:**
   - File [seed.sql](../../src/main/resources/db/seed.sql) hiện tại **không phục vụ cho việc kiểm thử**, mà chỉ là dữ liệu mẫu để trình bày chức năng hệ thống.
   - Khi viết bộ kiểm thử sẽ **tách riêng một file seed chỉ phục vụ kiểm thử** (không dùng chung `seed.sql` demo).

---

## 3. Các Điểm Đã Làm rõ cho TN3 (Bulkhead, Rate Limiting & Load Shedding)

1. **Rate Limiting có làm mất ý nghĩa của Load Shedding / có cần giữ Load Shedding khi Bulkhead + Rate Limiting đã đạt chỉ tiêu?**
   - **Chưa thể khẳng định** vì khi chưa có số liệu thực nghiệm chứng minh thì mọi nhận định đều là giả thuyết.
   - **Rate Limiting không thể thay thế cho Load Shedding**; sự mập mờ khiến hai cơ chế trông như chồng lấn có thể bắt nguồn từ việc kịch bản kiểm thử đang xét chưa tách rõ tình huống tải.
2. **Lý do chọn ngưỡng Semaphore `8` (`BulkheadPasswordHasher`) và `16` (`LoadSheddingFilter`):**
   - Cấu hình mặc định được thiết kế theo **tỷ lệ `1:2`** (`8 : 16`).
3. **Phân biệt Throughput vs Goodput và vai trò `p95`/`p99`:**
   - **Throughput:** Tổng số request được hệ thống tiếp nhận và trả lời (kể cả trả về mã lỗi).
   - **Goodput:** Tổng số request xử lý **thành công**.
   - TN3 hiện tại đã chia tách rõ các nhóm HTTP code, nên có thể đã đủ thông tin phục vụ phân tích nguyên nhân/hành vi bảo vệ; việc đo `p95`/`p99` cho Goodput đóng vai trò **tổng hợp số liệu nghiệm thu** thay vì tham gia trực tiếp làm input để phân tích cải tiến.

---

## 4. Các Điểm Đã Làm rõ cho TN1 (Concurrency, Lock Ordering & Single-Layer DB Retry)

1. **Mô hình phát tải `Average-Load` hình thang 3 chặng (`55 VUs`):**
   - Dùng `ramping-vus` đơn giản gồm 3 chặng (`0 → 55 VUs` trong `30s` → giữ ổn định `55 VUs` trong `2m` → `55 → 0 VUs` trong `30s`, tổng `3 phút`), kèm profile `smoke` (`5 VUs`, `25s`) để kiểm tra nhanh luồng & hợp đồng trước khi chạy toàn tải.
2. **Không thực hiện kịch bản tiêm lỗi lock-timeout trong phạm vi dự án:**
   - TN1 chỉ chạy cố định 4 vòng chuẩn `base → v1_lock → v2_order → v3_retry` với cấu hình `innodb_lock_wait_timeout` cố định từ môi trường Kaggle (`benchmark_runner.ipynb`, mặc định `50s`).
   - Không triển khai các nhãn tiêm lỗi (`v2_timeout`, `v3_timeout`) hay cờ `--lock-wait-timeout` để hạ timeout xuống `1–2s`.
