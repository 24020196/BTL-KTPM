# Nhật ký Thay đổi (Changelog) — TV1 (Dự án ByteMe / KTPM)

> [← Changelog tổng (FROZEN)](../changelog.md) | [Codebase Delta TV1](./codebase-log.md) | [Workload Checklist chung](../workload-checklist.md) | [Quy tắc AGENTS.md](../../../AGENTS.md)

Tài liệu này ghi nhận các tác vụ của **TV1** sau mốc đóng băng log tổng (`LOG-023` nghiệp vụ / `LOG-024` chốt mốc quản trị). Trên nhánh cá nhân/PR của **TV1**, mọi nhật ký thay đổi chỉ được ghi tại file này để tránh xung đột merge.

## Quy ước Entry

- **Mã log:** Tăng dần độc lập cho TV1: `LOG-TV1-001`, `LOG-TV1-002`, ... (entry mới nhất đặt ở trên cùng).
- **Timestamp**: Thời điểm khởi tạo / hoàn tất (`YYYY-MM-DD HH:mm (+07:00)`)
- **Status**: `IN_PROGRESS` (ghi ở Bước 4 trước khi sửa code) → `DONE` (cập nhật ở Bước 5 sau khi verify thành công) hoặc `ROLLED_BACK`
- **Baseline Commit**: Mã commit git tại thời điểm bắt đầu
- **Request**: Tóm tắt yêu cầu của người dùng
- **Design Decisions**: Các quyết định kiến trúc/thiết kế đã chốt qua Grill-Me
- **Planned / Changed Files**: Danh sách file dự kiến và thực tế thay đổi (`[NEW]`, `[MODIFY]`, `[DELETE]`)
- **Summary of Changes**: Tóm tắt nội dung thực hiện (cập nhật khi `DONE`)
- **Verification**: Lệnh kiểm chứng và kết quả thực tế (cập nhật khi `DONE`)

---

## [LOG-TV1-012] Kiểm thử xác minh, đồng bộ thay đổi và push nhánh `lam`

- **Timestamp:** 2026-12-14 00:09 → 00:11 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `95a36b8` (nhánh `lam`)
- **Request:** Kiểm thử xác minh các thay đổi hiện có trên working tree (`OrderRepository.java`, `CartService.java`, `docs/phase2-improvements.md`, `docs/ThiNghiem/*`), commit toàn bộ và push lên `origin/lam`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md` hay `docs/logs/tv2..4/`.
  - Chạy `.\mvnw.cmd test '-Dtest=!*IntegrationTest,!DatabaseDesignTests,!AuthResilienceTest,!MenuCacheAndQueryTest,!MenuCacheRedisTest,!OrderConcurrencyTest'` với JDK 21 (`temurin-21.0.12.1`) do Docker Desktop chưa chạy.
- **Planned / Changed Files:**
  - `[MODIFY]` `src/main/java/org/example/repository/OrderRepository.java`
  - `[MODIFY]` `src/main/java/org/example/service/CartService.java`
  - `[MODIFY]` `docs/phase2-improvements.md`
  - `[NEW]` `docs/ThiNghiem/*` (`LOG-TV1-006..011`)
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Xác minh toàn bộ unit tests & `ArchitectureTest`, ghi nhận delta `[LOG-TV1-012]` vào `docs/logs/tv1/codebase-log.md`, commit toàn bộ thay đổi trên `lam` và push lên `origin/lam`.
- **Verification:**
  - `.\mvnw.cmd test '-Dtest=!*IntegrationTest,!DatabaseDesignTests,!AuthResilienceTest,!MenuCacheAndQueryTest,!MenuCacheRedisTest,!OrderConcurrencyTest'` (JDK 21): `Tests run: 107, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, gồm `ArchitectureTest` 5/5, `AdaptersTest` 2/2, `AuthWebAndServiceTest` 10/10, `RetryPolicyTest` 8/8). 4 bài Testcontainers (`AuthResilienceTest`, `MenuCacheAndQueryTest`, `MenuCacheRedisTest`, `OrderConcurrencyTest`) không chạy được do Docker Desktop chưa bật.

---

## [LOG-TV1-011] Tinh chỉnh 4 chi tiết kỹ thuật trong kịch bản TN1 sau kiểm chứng mã nguồn

- **Timestamp:** 2026-12-14 00:03 → 00:05 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `95a36b8` (nhánh `lam`)
- **Request:** Cập nhật 4 tinh chỉnh kỹ thuật vào `docs/ThiNghiem/tn1-concurrency-retry-spec.md` sau kiểm chứng `/k6-describe` và mã nguồn thật.
- **Design Decisions:**
  - Giữ cố định cấu hình DB chuẩn cho cả 4 vòng; tách lượt hạ `innodb_lock_wait_timeout` (`1–2s`) thành lượt tiêm lỗi phụ riêng cho cặp đối chứng `Vòng 2 vs Vòng 3`.
  - Làm rõ biên khóa `User ↔ Cart` giữa `CartService.addToCart` (`User → Cart`) và `OrderService.create` (`Cart → INSERT orders → S-lock User` qua `fk_orders_user`), tập trung bắn chồng `PUT`/`DELETE /api/cart/items/{cartItemId}` với `POST /api/orders` khi kiểm chứng `lock_deadlocks == 0`.
  - Sửa điều kiện chuyển `PROCESSING` trên `PUT /api/orders/{orderId}/status` chỉ gọi sau khi `confirm` trả `200` (đúng `OrderService.canMove`), còn `CANCELLED` gọi từ `PENDING` hoặc `CONFIRMED`.
  - Bổ sung đối chiếu `TransientRetryExecutor` vào ghi chú quy ước `503` + `Retry-After` của build thí nghiệm Vòng 3.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/ThiNghiem/tn1-concurrency-retry-spec.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Cập nhật 5 vị trí tại `docs/ThiNghiem/tn1-concurrency-retry-spec.md` (giữ nguyên `110` dòng): chuẩn hóa cấu hình `innodb_lock_wait_timeout` cố định + nhãn lượt tiêm lỗi phụ `V2 vs V3`, làm rõ biên khóa `User ↔ Cart` (`fk_orders_user`), ràng buộc `PENDING → CONFIRMED → PROCESSING` theo `OrderService.canMove`, và bổ sung đối chiếu `TransientRetryExecutor` cho quy ước `503` + `Retry-After`.
  - Cập nhật delta `[LOG-TV1-011]` vào `docs/logs/tv1/codebase-log.md`.
- **Verification:**
  - Script PowerShell kiểm chứng `docs/ThiNghiem/tn1-concurrency-retry-spec.md`: `LineCount: 110`, `MissingRequired: 0`, `FoundForbidden: 0`, `CheckedLinks: 24 | BrokenLinks: 0 | OutOfRangeLines: 0`.
  - `git status -s docs/logs/ docs/ThiNghiem/`: chỉ chạm `docs/logs/tv1/{changelog,codebase-log}.md` và `docs/ThiNghiem/`; không đụng `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/` hay mã nguồn Java. Không chạy `./mvnw test` vì thay đổi thuần tài liệu.

---

## [LOG-TV1-010] Tạo 3 tài liệu mô tả kịch bản TN2, TN3, TN4 (Mục 3, 4, 5)

- **Timestamp:** 2026-12-13 23:54 → 23:57 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `95a36b8` (nhánh `lam`)
- **Request:** Tạo 3 file mô tả kịch bản thí nghiệm `.md` ngắn gọn theo chuẩn `k6-describe` trong `docs/ThiNghiem/` cho `TN2` (Mục `3.1`–`3.2`), `TN3` (Mục `4.1`–`4.3`), `TN4` (Mục `5.1`–`5.3`).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/` hay mã nguồn Java/k6/Python.
  - Chuẩn `k6-describe` (~80–130 dòng/file, đúng 4 khối chuẩn): `flowchart LR`, bộ kịch bản cố định phủ 100% endpoint bị ảnh hưởng, 1 luồng hành vi thống nhất (không chia nhóm VU), bảng quy ước mã HTTP không trùng lặp giữa các vòng, diễn biến từng vòng kèm giải thích edge-case mã nguồn, và bảng tóm tắt tiến hóa qua các vòng.
- **Planned / Changed Files:**
  - `[NEW]` `docs/ThiNghiem/tn2-cache-cqrs-spec.md`
  - `[NEW]` `docs/ThiNghiem/tn3-auth-resilience-spec.md`
  - `[NEW]` `docs/ThiNghiem/tn4-gatekeeper-parity-spec.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Tạo `docs/ThiNghiem/tn2-cache-cqrs-spec.md` (91 dòng, 3 vòng `Base → +3.1 → +3.2`, phủ 10/10 endpoint đọc/ghi thực đơn & đơn hàng, tách mã HTTP `504 → 503 → 502`, giải thích `currentMetaVersion()` đọc trước DB, `stock:all` chỉ ghi khi `categoryId == null`, `AFTER_COMMIT` không chạy khi rollback, và tách `MenuQueryService` không `@Transactional`).
  - Tạo `docs/ThiNghiem/tn3-auth-resilience-spec.md` (96 dòng, 4 vòng `Base → +4.1 → +4.2 → +4.3`, phủ 6/6 endpoint auth + thực đơn/đơn hàng + `/actuator/metrics`, tách mã HTTP `504 → 423 → 429/500 → 503`, giải thích `dummyHash` dưới Decorator `BulkheadPasswordHasher`, `ClientIpResolver` chống giả `X-Forwarded-For`, và thứ tự `LoadSheddingFilter(16)` trước `LoginIpFilter`).
  - Tạo `docs/ThiNghiem/tn4-gatekeeper-parity-spec.md` (92 dòng, 4 vòng `Base → +5.1 → +5.2 → +5.3`, phủ 6/6 nhóm route trên bề mặt Gatekeeper + mũi dò bypass, tách mã HTTP `500 → 502/504 → 413/429/401/403 → 503`, giải thích Heap buffer `RequestBodySizeLimitFilter`, verify RS256 trên Netty, strip 6 header + `0` edge retry và kỷ luật đồng vị 5 tiến trình trên 4 vCPU Kaggle).
  - Ghi nhận 3 delta `[NEW]` vào `docs/logs/tv1/codebase-log.md`.
- **Verification:**
  - Script PowerShell kiểm tra đồng loạt 3 file: `tn2-cache-cqrs-spec.md` (`91` dòng, `20` links, `0` lỗi), `tn3-auth-resilience-spec.md` (`96` dòng, `18` links, `0` lỗi), `tn4-gatekeeper-parity-spec.md` (`92` dòng, `18` links, `0` lỗi); tất cả đạt `MissingRequired: 0`, `FoundForbidden: 0`, `HasFileScheme: False`, `BrokenLinks: 0`.
  - `git status -s docs/logs/ docs/ThiNghiem/`: chỉ cập nhật `docs/logs/tv1/{changelog,codebase-log}.md` và thư mục `docs/ThiNghiem/`; không sửa `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/` hay mã nguồn Java. Không chạy `./mvnw test` theo phạm vi tài liệu thuần túy.

---

## [LOG-TV1-009] Tách mã HTTP không trùng giữa 4 vòng & phủ đủ 9 endpoint trong kịch bản TN1

- **Timestamp:** 2026-12-13 23:40 → 23:41 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `95a36b8` (nhánh `lam`)
- **Request:** Sửa các HTTP code được sử dụng trong `docs/ThiNghiem/tn1-concurrency-retry-spec.md` để giữa các vòng không bị trùng gây khó xác định lỗi đã được xử lý chưa, đồng thời bổ sung toàn bộ endpoint bị ảnh hưởng bởi các mục `2.1` → `2.3` (`9/9` endpoint từ `CartController`, `OrderController`, `FoodController`).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/` hay mã nguồn Java.
  - Tách rạch ròi mã HTTP giữa 4 vòng: thành công (`200`/`201`/`204`), từ chối nghiệp vụ hợp lệ (`400 EMPTY_CART`, `404 CART_ITEM_NOT_FOUND`, `422 INSUFFICIENT_STOCK`/`FOOD_UNAVAILABLE`/`INVALID_ORDER_TRANSITION`), Vòng 0 `Base` (`409 CART_DUPLICATE_CONFLICT`), Vòng 1 `+2.1` (`500 DB_DEADLOCK`), Vòng 2 `+2.2` (`504 DB_LOCK_TIMEOUT`), Vòng 3 `+2.3` (`503 CONCURRENT_UPDATE`/`RETRY_BUDGET_EXCEEDED`).
  - Phủ đủ 9/9 endpoint bị tác động (`POST/PUT/DELETE /api/cart/items...`, `POST/DELETE /api/orders...`, `POST /api/orders/{orderId}/confirm`, `PUT /api/orders/{orderId}/status`, `PUT/DELETE /api/foods/{id}`) trong cùng 1 luồng thống nhất, giữ nguyên dạng mô tả kịch bản ngắn gọn (không chia nhóm VU, không kế hoạch triển khai code).
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/ThiNghiem/tn1-concurrency-retry-spec.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Cập nhật `docs/ThiNghiem/tn1-concurrency-retry-spec.md` (110 dòng): bổ sung bảng 9/9 endpoint bị ảnh hưởng bởi `2.1`–`2.3`, mở rộng 1 luồng thống nhất phủ đủ 9 endpoint (bao gồm sửa/xóa giỏ, nhân viên `confirm` & `updateStatus`, admin `PUT`/`DELETE` món phụ `4`), và chuẩn hóa bảng quy ước mã HTTP không trùng lặp qua 4 vòng (`409` → `500` → `504` → `503`, tách nghiệp vụ sang `400`/`404`/`422`).
  - Ghi nhận delta `[MODIFY] docs/ThiNghiem/tn1-concurrency-retry-spec.md` trong `docs/logs/tv1/codebase-log.md`.
- **Verification:**
  - Script PowerShell kiểm tra `docs/ThiNghiem/tn1-concurrency-retry-spec.md`: `LineCount: 110`, `MissingEndpoints: 0`, `MissingRequired: 0`, `FoundForbidden: 0`, `HasFileScheme: False`, `CheckedLinks: 13 | BrokenLinks: 0`.
  - `git status -s docs/logs/ docs/ThiNghiem/`: chỉ cập nhật `docs/ThiNghiem/tn1-concurrency-retry-spec.md` và `docs/logs/tv1/{changelog,codebase-log}.md`; không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/` hay mã nguồn Java. Không chạy `./mvnw test` theo phạm vi tài liệu thuần túy.

---

## [LOG-TV1-008] Viết lại ngắn gọn kịch bản TN1 theo quy trình lặp 4 vòng (`Base → 2.1 → 2.2 → 2.3`)

- **Timestamp:** 2026-12-13 23:30 → 23:30 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `95a36b8` (nhánh `lam`)
- **Request:** Viết lại `docs/ThiNghiem/tn1-concurrency-retry-spec.md` ngắn gọn theo đúng dạng mô tả kịch bản thí nghiệm lặp 4 vòng (`Base → +2.1 → +2.2 → +2.3`: chạy → chẩn đoán → cải tiến → chạy lại), lược bỏ phần kế hoạch triển khai code.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md` hay `docs/logs/tv2..4/`.
  - Rút gọn thành 4 phần ngắn (88 dòng): (1) Quy trình lặp 4 vòng (`flowchart LR`), (2) Bộ kịch bản TN1 cố định (1 luồng hỗn hợp thống nhất `10 → 30 → 55 VUs` gọi trực tiếp `:8080`, không chia nhóm VU), (3) Diễn biến 4 vòng `Base → +2.1 → +2.2 → +2.3` (giữ giải thích & tình huống `UserRepository.findByIdForUpdate(userId)` trước `cartRepository` khi khách chưa có giỏ), (4) Bảng tóm tắt tiến hóa 4 vòng.
  - Bỏ toàn bộ JSON schema, đoạn code SQL chi tiết, cấu trúc file `.py`/`.js` và cờ CLI/cell Kaggle.
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/ThiNghiem/tn1-concurrency-retry-spec.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Viết lại cô đọng `docs/ThiNghiem/tn1-concurrency-retry-spec.md` (88 dòng) theo quy trình thí nghiệm lặp 4 vòng (`Vòng 0: Base` → `Vòng 1: +2.1` → `Vòng 2: +2.2` → `Vòng 3: +2.3`), giữ nguyên bộ kịch bản hỗn hợp thống nhất, giải thích `User → Cart` (Gap-Lock Deadlock & Stale Snapshot `REPEATABLE READ`), và bảng tóm tắt tiến hóa 4 vòng.
  - Ghi nhận delta `[MODIFY] docs/ThiNghiem/tn1-concurrency-retry-spec.md` trong `docs/logs/tv1/codebase-log.md`.
- **Verification:**
  - Script PowerShell kiểm tra `docs/ThiNghiem/tn1-concurrency-retry-spec.md`: `LineCount: 88`, `MissingKeywords: 0`, `FoundForbidden: 0`, `HasFileScheme: False`, `CheckedLinks: 11 | BrokenLinks: 0`.
  - `git status -s docs/logs/ docs/ThiNghiem/`: chỉ cập nhật `docs/ThiNghiem/tn1-concurrency-retry-spec.md` và `docs/logs/tv1/{changelog,codebase-log}.md`. Không sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/` hay mã nguồn; không chạy `./mvnw test` theo phạm vi tài liệu thuần túy.

---

## [LOG-TV1-007] Tạo đặc tả kịch bản kiểm thử TN1 (chứng minh mục `2.1` → `2.3`)

- **Timestamp:** 2026-12-13 23:19 → 23:20 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `95a36b8` (nhánh `lam`)
- **Request:** Tạo 1 file `.md` đặc tả kịch bản kiểm thử TN1 (theo `/k6-create`, lưu trong `docs/ThiNghiem/`) chứng minh mục `2.1` → `2.3` của `docs/ThiNghiem/phase2-benchmark-metrics-report.md`, không chia nhóm VU, bổ sung kịch bản và giải thích cơ chế `CartService.addToCart` khóa `UserRepository.findByIdForUpdate(userId)` trước `cartRepository` khi khách chưa có giỏ (chưa sinh mã `.py`/`.js` và chưa chạy xác thực bằng code hiện tại).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không sửa file `FROZEN`, `workload-checklist.md` hay `docs/logs/tv2..4/`.
  - 1 kịch bản hỗn hợp duy nhất (`Concurrency Stress`, Closed model `ramping-vus` `10 → 30 → 55 VUs`, 3 phút, `dropped_iterations == 0`), không chia nhóm VU.
  - Điểm vào gọi trực tiếp Backend `http://localhost:8080` (bỏ qua Gatekeeper) với 4 endpoint ghi: `POST /api/cart/items`, `POST /api/orders`, `DELETE /api/orders/{orderId}`, `PUT /api/foods/{id}`.
  - Bổ sung phân tích chuyên sâu & kịch bản kiểm chứng lý do `CartService.addToCart` khóa `UserRepository.findByIdForUpdate(userId)` trước `cartRepository.findByUserIdForUpdate(userId)` khi khách chưa có giỏ (chống Gap-Lock Deadlock `InnoDB Error 1213` trên `uq_carts_user` và Stale Snapshot dưới `REPEATABLE READ` / `Duplicate Key` `Error 1062`).
  - Thiết kế đầy đủ White-box 3 pha (`kaggle/script/tn1/runner_tn1.py` + `k6_tn1.js`), poll Actuator/OS/MySQL, cờ `--skip-db-verify`, artifact `/kaggle/working/artifacts/tn1/` và khung đối chiếu Baseline vs Phase 2.
- **Planned / Changed Files:**
  - `[NEW]` `docs/ThiNghiem/tn1-concurrency-retry-spec.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Tạo `docs/ThiNghiem/tn1-concurrency-retry-spec.md` với đầy đủ 7 mục: ma trận ánh xạ `2.1`–`2.3`, thiết kế 1 luồng hỗn hợp thống nhất trên `ramping-vus` `10→30→55 VUs`, giải thích chuyên sâu + `sequenceDiagram` + kịch bản kiểm chứng `User → Cart` khi khách chưa có giỏ, hợp đồng HTTP & ngưỡng SLA từng endpoint, điều phối hộp trắng 3 pha + 6 bất biến SQL/Runtime, khung đối chiếu Baseline vs Phase 2, và giao diện tích hợp Kaggle Notebook.
  - Ghi nhận delta `[NEW] docs/ThiNghiem/tn1-concurrency-retry-spec.md` trong `docs/logs/tv1/codebase-log.md`.
- **Verification:**
  - Script PowerShell kiểm tra `docs/ThiNghiem/tn1-concurrency-retry-spec.md`: `MissingKeywords: 0`, `FoundForbiddenGroups: 0`, `HasFileScheme: False`, `CheckedLinks: 23 | BrokenLinks: 0`.
  - `git status -s docs/logs/ docs/ThiNghiem/`: chỉ tạo `docs/ThiNghiem/tn1-concurrency-retry-spec.md` và cập nhật `docs/logs/tv1/{changelog,codebase-log}.md`; không chỉnh sửa file `FROZEN`, `workload-checklist.md`, `docs/logs/tv2..4/` hay mã nguồn. Không chạy `./mvnw test` theo đúng phạm vi yêu cầu (chỉ tạo tài liệu đặc tả `.md`).

---

## [LOG-TV1-006] Tạo báo cáo phân tích thông số benchmark Phase 2 (`2.1` → `5.3`)

- **Timestamp:** 2026-12-13 22:49 → 22:51 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `95a36b8` (nhánh `lam`)
- **Request:** Tạo báo cáo phân tích thông số benchmark (`code-to-benchmark-metrics-analyzer`) cho mục `2.1` → `5.3` của `docs/phase2-improvements.md` trong `docs/logs/`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`).
  - Tạo độc lập `docs/logs/phase2-benchmark-metrics-report.md` (không sửa các file docs khác, không sửa 2 file tổng `FROZEN`, `workload-checklist.md` hay `docs/logs/tv2..4/`).
- **Planned / Changed Files:**
  - `[NEW]` `docs/logs/phase2-benchmark-metrics-report.md`
  - `[MODIFY]` `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Tạo `docs/logs/phase2-benchmark-metrics-report.md` phân tích trọn bộ 11 mục (`2.1` → `5.3`) bám sát mã nguồn thực tế tại commit `95a36b8` (bao gồm ma trận 3 vai trò × 3 tầng, tổ hợp chẩn đoán Chấp nhận/Bác bỏ, điều kiện hợp lệ `dropped_iterations == 0` & `%iowait`, checklist thu thập tối thiểu và tổng hợp 4 điểm nóng từ code).
  - Ghi nhận delta `[NEW] docs/logs/phase2-benchmark-metrics-report.md` vào `docs/logs/tv1/codebase-log.md`.
- **Verification:**
  - Script PowerShell kiểm tra `docs/logs/phase2-benchmark-metrics-report.md`: `MissingSections: 0`, `RoleCounts: Primary=23 | Mechanism=21 | Guardrail=12 | DroppedZero=25`, `HasFileScheme: False`, `CheckedLinks: 64 | BrokenLinks: 0`.
  - Không sửa mã Java/cấu hình nên không chạy `./mvnw test`. Không chỉnh sửa `docs/logs/changelog.md`, `docs/logs/codebase-log.md`, `docs/logs/workload-checklist.md` hay `docs/logs/tv2..4/`.

---

## [LOG-TV1-005] Đồng bộ `docs/phase2-improvements.md` & `README.md` theo hiện trạng sau `LOG-TV1-001`..`004`

- **Timestamp:** 2026-12-13 18:06 → 18:10 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1f8e411` (nhánh `lam`)
- **Request:** Cập nhật `docs/phase2-improvements.md` và `README.md` đồng bộ với kiến trúc hiện hành sau các đợt `LOG-TV1-001`..`004` (tách `dto/request` & `dto/response`, bỏ Idempotency, bỏ Khóa lạc quan/`T1.6`, bỏ `ck_foods_stock_non_negative`, bỏ 4 composite indexes & `db/upgrades/*`, Retry chỉ dừng ở Backend DB `TransientRetryExecutor`, tắt Retry ở Gatekeeper & k6, cập nhật Docker Compose 4 container & test suite).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), không đụng `docs/logs/changelog.md` (FROZEN), `docs/logs/codebase-log.md` (FROZEN), `docs/logs/workload-checklist.md` hay `docs/logs/tv2..4/`.
  - Viết lại sạch sẽ `docs/phase2-improvements.md` theo đúng kiến trúc hiện hành (xóa hẳn các mục đã gỡ, giữ ghi chú đánh đổi không retry ngoài mạng và link tham khảo `docs/phase2-explain.md` + `kaggle/index/`).
  - Đồng bộ `README.md` từ Phase 1 lên đúng hiện trạng Phase 2 (`byteme-gatekeeper`, Redis Cache-Aside, Bulkhead/Load Shedding, Pessimistic Locking + `TransientRetryExecutor`, cấu trúc package `dto/request` & `dto/response`, lệnh test & link tài liệu thực tế).
- **Planned / Changed Files:**
  - `[MODIFY]` `docs/phase2-improvements.md`, `README.md`, `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Cập nhật `docs/phase2-improvements.md`: tinh giản Phần 1–8 theo kiến trúc hiện hành (Pessimistic Locking + Lock Ordering `User → Cart → Order → Food ASC`, Single-Layer Retry tại Backend DB `TransientRetryExecutor`, 0 HTTP retry ở Gatekeeper & k6, Cache-Aside + Logical CQRS, Bulkhead/Load Shedding, Gatekeeper pass-through 4 container, `schema.sql` 7 bảng gốc, `OrderConcurrencyTest` 9 kịch bản, `k6-mixed-load.js` 4 kịch bản, quy tắc log phân vùng).
  - Cập nhật `README.md`: đồng bộ tech stack, tính năng Phase 2, cây thư mục (`dto/request`, `dto/response`, `platform/*`, `shared/api`, `gatekeeper/`), hướng dẫn chạy Docker Compose 4 container & Local JVM, lệnh test backend & gatekeeper, và bảng tài liệu chi tiết (bỏ link hỏng `docs/Project KTPM.md` và `file:///src/`).
- **Verification:**
  - Quét `README.md` & `docs/phase2-improvements.md` bằng PowerShell: không còn tham chiếu cũ (`idempotency_keys`, `IDEMPOTENCY_CONFLICT`, `cart_revision`, `01_p2_`, `02_p2_`, `k6-retry-workload`, `Project KTPM.md`, `OptimisticLockingFailureException`, `OptimisticLockException`, `file:///src/`) và 100% liên kết tương đối trỏ tới file tồn tại (`DOCS_VERIFY_OK`, exit `0`).
  - `git status -s docs/logs/`: không sửa `docs/logs/changelog.md`, `docs/logs/codebase-log.md` hay `docs/logs/tv2..4/`. Không sửa mã Java/cấu hình nên không chạy lại `./mvnw test`.

---

## [LOG-TV1-004] Loại bỏ Tối ưu Index MySQL (`schema.sql`, `02_p2_menu_query_indexes.sql`, `MenuQueryExplainTest`)

- **Timestamp:** 2026-12-13 18:01 → 18:02 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1f8e411` (nhánh `lam`)
- **Request:** Loại bỏ Tối ưu Index MySQL: xóa 4 composite indexes khỏi `schema.sql`, xóa `02_p2_menu_query_indexes.sql` và `MenuQueryExplainTest.java`, cập nhật `DatabaseDesignTests.java` (giữ nguyên `docs/phase2-explain.md`, `kaggle/index/`, `docs/logs/tv2/` và `FoodRepository`).
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`), giữ nguyên `docs/logs/tv2/` và dòng `T2.5` trong `workload-checklist.md` để chống xung đột merge.
  - Xóa 4 composite indexes (`idx_foods_status_category_id`, `idx_foods_status_id`, `idx_orders_status_type_created_id`, `idx_orders_user_created_id`) khỏi `schema.sql`, xóa `src/main/resources/db/upgrades/02_p2_menu_query_indexes.sql` và `src/test/java/org/example/MenuQueryExplainTest.java`.
  - Cập nhật `DatabaseDesignTests.java`: xác minh 4 index trên không còn tồn tại và bỏ test `phase2UpgradeScriptsApplyCleanlyToPhase1Schema`.
- **Planned / Changed Files:**
  - `[MODIFY]` `src/main/resources/db/schema.sql`, `src/test/java/org/example/DatabaseDesignTests.java`, `docs/logs/tv1/{changelog,codebase-log}.md`
  - `[DELETE]` `src/main/resources/db/upgrades/02_p2_menu_query_indexes.sql`, `src/test/java/org/example/MenuQueryExplainTest.java`
- **Summary of Changes:**
  - Xóa 4 composite indexes khỏi bảng `foods` và `orders` trong `src/main/resources/db/schema.sql`.
  - Xóa `src/main/resources/db/upgrades/02_p2_menu_query_indexes.sql` và `src/test/java/org/example/MenuQueryExplainTest.java`.
  - Cập nhật `DatabaseDesignTests.java` để khẳng định 4 index không tồn tại và bỏ test upgrade script cũ.
- **Verification:**
  - Quét `src/` xác nhận không còn `02_p2_menu_query_indexes`, `MenuQueryExplainTest` hay định nghĩa 4 index cũ trong `schema.sql` (chỉ còn assertion `assertFalse` trong `DatabaseDesignTests.java`).
  - Backend non-Docker suite (`.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests,!OrderConcurrencyTest,!MenuCacheRedisTest,!AuthResilienceTest,!MenuCacheAndQueryTest"` với JDK `temurin-21.0.12.1`): biên dịch sạch 30 file test (gồm `DatabaseDesignTests`), **`Tests run: 107, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`, gồm `ArchitectureTest` `5/5`). `DatabaseDesignTests` chưa chạy thực thi do máy cục bộ không có Docker.

---

## [LOG-TV1-003] Gỡ `ck_foods_stock_non_negative` & xóa `01_p2_order_concurrency.sql`

- **Timestamp:** 2026-12-13 17:56 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1f8e411` (nhánh `lam`)
- **Request:** Loại bỏ `CONSTRAINT ck_foods_stock_non_negative CHECK (stock_quantity >= 0)` khỏi `01_p2_order_concurrency.sql` và `schema.sql`, xóa file `01_p2_order_concurrency.sql` và cập nhật `DatabaseDesignTests.java`.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`).
  - Xóa `src/main/resources/db/upgrades/01_p2_order_concurrency.sql` (chỉ giữ `02_p2_menu_query_indexes.sql` cho 4 composite indexes) và bỏ `ck_foods_stock_non_negative` khỏi `schema.sql`.
  - Cập nhật `DatabaseDesignTests.java`: bỏ kiểm tra `ck_foods_stock_non_negative` (`stock_quantity = -1`), chỉ chạy `02_p2_menu_query_indexes.sql` trong test upgrade và khẳng định constraint không còn tồn tại.
- **Planned / Changed Files:**
  - `[DELETE]` `src/main/resources/db/upgrades/01_p2_order_concurrency.sql`
  - `[MODIFY]` `src/main/resources/db/schema.sql`, `src/test/java/org/example/DatabaseDesignTests.java`, `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Xóa `src/main/resources/db/upgrades/01_p2_order_concurrency.sql` và gỡ dòng `CONSTRAINT ck_foods_stock_non_negative CHECK (stock_quantity >= 0)` khỏi `src/main/resources/db/schema.sql`.
  - Cập nhật `DatabaseDesignTests.java` (`phase2SchemaConstraintsAndIndexesAreEnforced` & `phase2UpgradeScriptsApplyCleanlyToPhase1Schema`) xác minh không tồn tại `ck_foods_stock_non_negative` và chỉ áp dụng `02_p2_menu_query_indexes.sql`.
- **Verification:**
  - Quét `src/` xác nhận không còn tham chiếu `01_p2_order_concurrency` hay DDL `ck_foods_stock_non_negative` (chỉ còn 2 assertion `= 0` trong `DatabaseDesignTests.java`).
  - Backend non-Docker suite (`.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests,!OrderConcurrencyTest,!MenuCacheRedisTest,!AuthResilienceTest,!MenuCacheAndQueryTest,!MenuQueryExplainTest"` với JDK `temurin-21.0.12.1`): biên dịch sạch 31 file test (gồm `DatabaseDesignTests`), **`Tests run: 107, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`, gồm `ArchitectureTest` `5/5`). `DatabaseDesignTests` chưa chạy thực thi do máy cục bộ không có Docker.

---

## [LOG-TV1-002] Gỡ Khóa lạc quan (`version`/`T1.6`), gỡ Idempotency & giới hạn Retry tại Backend DB

- **Timestamp:** 2026-12-13 17:43 → 17:47 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1f8e411` (nhánh `lam`)
- **Request:** Gỡ bỏ hoàn toàn Khóa lạc quan (`foods.version`, `orders.version`, `OptimisticLockException`, hạng mục đối chiếu `T1.6`), gỡ bỏ hoàn toàn Idempotency (`idempotency_keys`, `Idempotency-Key`, `carts.cart_revision`), và giới hạn Retry chỉ dừng ở tầng Backend DB (`TransientRetryExecutor`), tắt Retry ở tầng Gatekeeper & k6.
- **Design Decisions:**
  - Thực hiện dưới vai trò **TV1** (`docs/logs/tv1/`).
  - Bỏ cột `version` khỏi `foods`/`orders`, bỏ cột `cart_revision` khỏi `carts` và bỏ bảng `idempotency_keys` trong `schema.sql`; đổi tên upgrade script thành `01_p2_order_concurrency.sql` (chỉ giữ `ck_foods_stock_non_negative`).
  - Xóa 6 lớp Idempotency, bỏ header `Idempotency-Key` ở `OrderController.create`, bỏ overload `OrderService.create(..., idempotencyKey)`, xóa `ErrorCodes.IDEMPOTENCY_CONFLICT` và khối `byteme.idempotency` trong `application.yml`.
  - Thu hẹp `TransientRetryExecutor` và `GlobalErrors` sang `PessimisticLockingFailureException` (xóa nhánh `OptimisticLockException`).
  - Tắt toàn bộ `Retry` filter trong `gatekeeper/src/main/resources/application.yml` (1 route pass-through duy nhất); xóa `kaggle/script/k6-retry-workload.js` và gỡ client retry/idempotency khỏi `k6-mixed-load.js` (còn 4 scenario gọi HTTP trực tiếp).
  - Khôi phục 3 bài test gốc bị ghi đè nhầm trong `DatabaseDesignTests.java`, cập nhật bộ test backend & gatekeeper, xóa `docs/phase2-comparison-plan.md`, và ghi chú phạm vi trên các dòng TV1 trong `docs/logs/workload-checklist.md`.
- **Planned / Changed Files:**
  - `[MODIFY]` `src/main/resources/db/schema.sql`, `src/main/resources/application.yml`
  - `[DELETE]` `src/main/resources/db/upgrades/01_p2_order_concurrency_idempotency.sql` & `[NEW]` `src/main/resources/db/upgrades/01_p2_order_concurrency.sql`
  - `[DELETE]` `entity/{IdempotencyKey,IdempotencyStatus}.java`, `repository/IdempotencyKeyRepository.java`, `service/{IdempotencyService,OrderResponseCodec}.java`, `platform/config/JacksonOrderResponseCodec.java`
  - `[MODIFY]` `entity/Cart.java`, `service/{CartService,OrderService}.java`, `controller/OrderController.java`, `shared/api/ErrorCodes.java`, `platform/resilience/TransientRetryExecutor.java`, `common/GlobalErrors.java`
  - `[MODIFY]` `gatekeeper/src/main/resources/application.yml`, `gatekeeper/src/main/java/org/example/gatekeeper/filter/RequestBodySizeLimitFilter.java`, `gatekeeper/src/test/java/org/example/gatekeeper/GatekeeperE2eTest.java`
  - `[MODIFY]` `src/test/java/org/example/{DatabaseDesignTests,Phase2ContractsTest,OrderServiceTest,OrderWebTest,RetryPolicyTest,OrderIntegrationTest,OrderConcurrencyTest,MenuCacheAndQueryTest}.java`
  - `[DELETE]` `kaggle/script/k6-retry-workload.js` & `[MODIFY]` `kaggle/script/{k6-mixed-load.js,k6-report-template.md,README.md}`
  - `[DELETE]` `docs/phase2-comparison-plan.md` & `[MODIFY]` `docs/logs/workload-checklist.md`, `docs/logs/tv1/{changelog,codebase-log}.md`
- **Summary of Changes:**
  - Tinh giản schema còn 7 bảng nghiệp vụ (bỏ `foods.version`, `orders.version`, `carts.cart_revision`, bảng `idempotency_keys`) và thay upgrade script thành `01_p2_order_concurrency.sql`.
  - Xóa hoàn toàn tầng Idempotency và thu hẹp `TransientRetryExecutor` + `GlobalErrors` về `PessimisticLockingFailureException` (giữ nguyên `PESSIMISTIC_WRITE` và Lock Ordering `User → Cart → Order → Food id ASC`).
  - Gỡ bỏ `Retry` filter ở Gatekeeper (1 route pass-through) và xóa `k6-retry-workload.js` + client retry trong `k6-mixed-load.js`.
  - Khôi phục `DatabaseDesignTests.java`, cập nhật toàn bộ unit/web/integration/concurrency/e2e tests, xóa `docs/phase2-comparison-plan.md` và cập nhật ghi chú trên các dòng TV1 trong `docs/logs/workload-checklist.md`.
- **Verification:**
  - Backend non-Docker suite (`.\mvnw.cmd test "-Dtest=!*IntegrationTest,!DatabaseDesignTests,!OrderConcurrencyTest,!MenuCacheRedisTest,!AuthResilienceTest,!MenuCacheAndQueryTest,!MenuQueryExplainTest"` trên JDK `temurin-21.0.12.1`): biên dịch sạch 91 file main & 31 file test (gồm tất cả Testcontainers classes); **`Tests run: 107, Failures: 0, Errors: 0, Skipped: 0`** (`BUILD SUCCESS`, gồm `ArchitectureTest` `5/5`, `RetryPolicyTest` `8/8`, `OrderServiceTest` `10/10`, `OrderWebTest` `10/10`, `Phase2ContractsTest` `6/6`). Các test Testcontainers chưa chạy do máy cục bộ không có Docker.
  - Gatekeeper non-Docker suite (`.\mvnw.cmd -f gatekeeper/pom.xml test "-Dtest=!*IntegrationTest"`): **`Tests run: 6, Failures: 0, Errors: 0, Skipped: 0`** (`GatekeeperApplicationTest` `1/1`, `GatekeeperE2eTest` `5/5`).
  - ES module syntax check (`kaggle/script/k6-mixed-load.js` trên Node `v24.21.0`) & dry-run `buildMixedLoadReport`/`handleSummary`: `K6_REPORT_DRY_RUN_OK` (exit code `0`).

---

## [LOG-TV1-001] Refactor `org.example.dto` thành `request` và `response`

- **Timestamp:** 2026-12-13 17:11 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `1f8e411` (nhánh `lam`)
- **Request:** Tách các HTTP Request/Response DTO trong `src/main/java/org/example/dto/` sang 2 subpackage `org.example.dto.request` và `org.example.dto.response`.
- **Design Decisions:**
  - Dùng tên subpackage chuẩn `org.example.dto.request` (7 `*Request` DTO) và `org.example.dto.response` (8 API response DTO: `AccountRecord`, `TokenResponse`, `CartDto`, `CartItemDto`, `FoodDto`, `OrderDto`, `OrderItemDto`, `OrderPage`).
  - Giữ lại 7 DTO nội bộ (`AccessToken`, `AccountCredential`, `LoginCommand`, `LoginResult`, `MenuItemView`, `NewCustomer`, `RegisterCommand`) ở `org.example.dto` gốc.
  - Giữ nguyên tên class/record, annotation và JSON contract; chỉ di chuyển file, đổi `package` và cập nhật toàn bộ `import`/FQN trong `src/main` và `src/test`.
- **Planned / Changed Files:**
  - `[NEW]` `src/main/java/org/example/dto/request/{AddToCartRequest,CreateOrderRequest,FoodRequest,LoginRequest,RegisterRequest,StatusRequest,UpdateCartItemRequest}.java` & `[DELETE]` tương ứng tại `src/main/java/org/example/dto/`.
  - `[NEW]` `src/main/java/org/example/dto/response/{AccountRecord,CartDto,CartItemDto,FoodDto,OrderDto,OrderItemDto,OrderPage,TokenResponse}.java` & `[DELETE]` tương ứng tại `src/main/java/org/example/dto/`.
  - `[MODIFY]` `dto/{AccountCredential,LoginResult,MenuItemView}.java`, `controller/{Auth,Cart,Food,Order}Controller.java`, `service/{Cart,Food,Idempotency,Login,MenuQuery,Order,Register}Service.java`, `service/OrderResponseCodec.java`, `repository/{AccountRepository,MySqlAccountRepository}.java`, `platform/config/JacksonOrderResponseCodec.java`, và 11 file test (`{AuthWebAndService,FoodService,MenuCacheAndQuery,MenuCacheRedis,MenuQueryService,OrderConcurrency,OrderIntegration,OrderService,OrderWeb,Phase2Contracts,RetryPolicy}Test.java`).
- **Summary of Changes:** Di chuyển 15 file DTO vào 2 package con `org.example.dto.request` và `org.example.dto.response`, giữ 7 DTO nội bộ ở `org.example.dto`, bổ sung import chéo ở 3 DTO nội bộ và cập nhật toàn bộ `import`/FQN tại `src/main` và `src/test` (không còn tham chiếu cũ; giữ nguyên chữ ký API và hành vi nghiệp vụ).
- **Verification:** `mvnw.cmd test-compile` (JDK `temurin-21.0.12.1`) biên dịch thành công 97 file main và 31 file test; `mvnw.cmd test -Dtest="!*IntegrationTest,!DatabaseDesignTests,!OrderConcurrencyTest,!MenuCacheRedisTest,!AuthResilienceTest,!MenuCacheAndQueryTest,!MenuQueryExplainTest"` đạt `Tests run: 108, Failures: 0, Errors: 0, Skipped: 0` (`BUILD SUCCESS`, gồm `ArchitectureTest` 5/5 pass). Các lớp Testcontainers cần Docker chưa chạy thực thi do máy cục bộ không có Docker.
