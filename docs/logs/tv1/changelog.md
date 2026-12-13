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
