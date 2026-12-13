# Codebase Log (Delta) — TV1 (Dự án ByteMe / KTPM)

> [← Codebase Log tổng (FROZEN)](../codebase-log.md) | [Changelog TV1](./changelog.md) | [Workload Checklist chung](../workload-checklist.md) | [Quy tắc AGENTS.md](../../../AGENTS.md)

Tài liệu này ghi nhận **thay đổi dạng delta** (`[NEW]`, `[MODIFY]`, `[DELETE]`) đối với file, class, method, endpoint, migration/schema, test, script hoặc tài liệu do **TV1** thực hiện **sau mốc đóng băng nền** [`docs/logs/codebase-log.md`](../codebase-log.md).

Khi chốt giai đoạn trên nhánh chính (`main`) theo lệnh tường minh của người dùng, nội dung delta này sẽ được hợp nhất vào [`docs/logs/codebase-log.md`](../codebase-log.md) và đặt lại rỗng cho chu kỳ mới.

## Quy ước Ghi Delta

Mỗi đợt thay đổi dùng tiêu đề `## [LOG-TV1-xxx] <Tóm tắt ngắn>` kèm bảng:

```markdown
| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `path/to/File.java` | Mô tả class, method, endpoint, migration hoặc test mới |
```

---

## [LOG-TV1-005] Đồng bộ `docs/phase2-improvements.md` & `README.md` theo hiện trạng sau `LOG-TV1-001`..`004`

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `docs/phase2-improvements.md` | Viết lại sạch sẽ Phần 1–8 theo kiến trúc hiện hành (Pessimistic Locking, Single-Layer Retry tại Backend DB, 0 HTTP retry ở Gatekeeper & k6, Cache-Aside + Logical CQRS, Bulkhead/Load Shedding, Gatekeeper 4 container, `schema.sql` 7 bảng gốc, 9 kịch bản concurrency, 4 kịch bản `k6-mixed-load.js`). |
| `[MODIFY]` | `README.md` | Đồng bộ từ Phase 1 lên hiện trạng Phase 2: bổ sung `byteme-gatekeeper`, Redis Cache-Aside, Bulkhead/Load Shedding, Backend DB Retry, cây thư mục `dto/{request,response}`, lệnh test backend & gatekeeper, sửa các link tài liệu thực tế. |

## [LOG-TV1-004] Loại bỏ Tối ưu Index MySQL (`schema.sql`, `02_p2_menu_query_indexes.sql`, `MenuQueryExplainTest`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `src/main/resources/db/schema.sql` | Gỡ 4 composite indexes (`idx_foods_status_category_id`, `idx_foods_status_id`, `idx_orders_status_type_created_id`, `idx_orders_user_created_id`). |
| `[DELETE]` | `src/main/resources/db/upgrades/02_p2_menu_query_indexes.sql` | Xóa script upgrade tạo 4 composite indexes. |
| `[DELETE]` | `src/test/java/org/example/MenuQueryExplainTest.java` | Xóa bài test `EXPLAIN ANALYZE` cho 4 composite indexes. |
| `[MODIFY]` | `src/test/java/org/example/DatabaseDesignTests.java` | Đổi assertion sang khẳng định 4 index đã gỡ không tồn tại và bỏ `phase2UpgradeScriptsApplyCleanlyToPhase1Schema`. |

## [LOG-TV1-003] Gỡ `ck_foods_stock_non_negative` & xóa `01_p2_order_concurrency.sql`

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[DELETE]` | `src/main/resources/db/upgrades/01_p2_order_concurrency.sql` | Xóa file upgrade script sau khi loại bỏ `ck_foods_stock_non_negative` (chỉ còn `02_p2_menu_query_indexes.sql`). |
| `[MODIFY]` | `src/main/resources/db/schema.sql` | Gỡ `CONSTRAINT ck_foods_stock_non_negative CHECK (stock_quantity >= 0)` khỏi bảng `foods`. |
| `[MODIFY]` | `src/test/java/org/example/DatabaseDesignTests.java` | Bỏ kiểm tra `stock_quantity = -1`, chỉ chạy `02_p2_menu_query_indexes.sql` trong test upgrade và khẳng định `ck_foods_stock_non_negative` không tồn tại. |

## [LOG-TV1-002] Gỡ Khóa lạc quan (`version`/`T1.6`), gỡ Idempotency & giới hạn Retry tại Backend DB

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `src/main/resources/db/schema.sql` | Bỏ `foods.version`, `orders.version`, `carts.cart_revision` và bảng `idempotency_keys` (giữ 7 bảng nghiệp vụ, `ck_foods_stock_non_negative` và 4 composite indexes). |
| `[NEW]` | `src/main/resources/db/upgrades/01_p2_order_concurrency.sql` | Script upgrade tinh gọn chỉ giữ `ck_foods_stock_non_negative` (thay thế `01_p2_order_concurrency_idempotency.sql`). |
| `[DELETE]` | `src/main/resources/db/upgrades/01_p2_order_concurrency_idempotency.sql` | Gỡ script upgrade có cột `version`, `cart_revision` và bảng `idempotency_keys`. |
| `[DELETE]` | `src/main/java/org/example/entity/{IdempotencyKey,IdempotencyStatus}.java`, `repository/IdempotencyKeyRepository.java`, `service/{IdempotencyService,OrderResponseCodec}.java`, `platform/config/JacksonOrderResponseCodec.java` | Gỡ bỏ toàn bộ 6 lớp của cơ chế Idempotency checkout. |
| `[MODIFY]` | `src/main/java/org/example/entity/Cart.java`, `service/CartService.java` | Xóa `cartRevision`, `incrementRevision()` và `getCartRevision(...)`. |
| `[MODIFY]` | `src/main/java/org/example/service/OrderService.java`, `controller/OrderController.java` | Xóa tham số/header `Idempotency-Key` và overload `create(..., idempotencyKey)`; giữ Lock Ordering & `@Transactional`. |
| `[MODIFY]` | `src/main/java/org/example/shared/api/ErrorCodes.java`, `src/main/resources/application.yml` | Xóa `ErrorCodes.IDEMPOTENCY_CONFLICT` và khối cấu hình `byteme.idempotency.*`. |
| `[MODIFY]` | `src/main/java/org/example/platform/resilience/TransientRetryExecutor.java`, `common/GlobalErrors.java` | Thu hẹp retry & `409 CONCURRENT_UPDATE` sang `PessimisticLockingFailureException` (bỏ `OptimisticLockException` / `ConcurrencyFailureException`). |
| `[MODIFY]` | `gatekeeper/src/main/resources/application.yml`, `RequestBodySizeLimitFilter.java`, `GatekeeperE2eTest.java` | Tắt hoàn toàn `Retry` filter ở Gatekeeper (1 route pass-through `byteme-backend`), cập nhật javadoc và test E2E `upstreamCalls == 1`. |
| `[MODIFY]` | `src/test/java/org/example/{DatabaseDesignTests,Phase2ContractsTest,OrderServiceTest,OrderWebTest,RetryPolicyTest,OrderIntegrationTest,OrderConcurrencyTest,MenuCacheAndQueryTest}.java` | Khôi phục 3 test gốc trong `DatabaseDesignTests`; cập nhật test bỏ idempotency, bỏ optimistic lock, kiểm tra Gatekeeper không retry, và rút gọn `OrderConcurrencyTest` còn 9 kịch bản. |
| `[DELETE]` | `kaggle/script/k6-retry-workload.js` | Xóa kịch bản client-side retry & idempotent replay. |
| `[MODIFY]` | `kaggle/script/{k6-mixed-load.js,k6-report-template.md,README.md}` | Gỡ client retry & `Idempotency-Key`; giữ 4 scenarios gọi HTTP trực tiếp (`menu_read`, `menu_search`, `checkout_contention`, `auth_flood`) và metric `byteme.retry.*` phía backend. |
| `[DELETE]` | `docs/phase2-comparison-plan.md` | Xóa kế hoạch thí nghiệm đối chiếu Optimistic Locking (`T1.6`). |
| `[MODIFY]` | `docs/logs/workload-checklist.md` | Chỉ cập nhật ghi chú phạm vi trên các dòng thuộc TV1 (`T1.3`, `T1.5`, `T1.6`, `T1.7`, `V3`) kèm `LOG-TV1-002`. |

## [LOG-TV1-001] Refactor `org.example.dto` thành `request` và `response`

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `src/main/java/org/example/dto/request/{AddToCartRequest,CreateOrderRequest,FoodRequest,LoginRequest,RegisterRequest,StatusRequest,UpdateCartItemRequest}.java` | Chuyển 7 HTTP Request DTO sang package `org.example.dto.request` (giữ nguyên tên record và validation). |
| `[NEW]` | `src/main/java/org/example/dto/response/{AccountRecord,CartDto,CartItemDto,FoodDto,OrderDto,OrderItemDto,OrderPage,TokenResponse}.java` | Chuyển 8 API Response DTO sang package `org.example.dto.response` (giữ nguyên tên record và mapper). |
| `[DELETE]` | `src/main/java/org/example/dto/{AccountRecord,AddToCartRequest,CartDto,CartItemDto,CreateOrderRequest,FoodDto,FoodRequest,LoginRequest,OrderDto,OrderItemDto,OrderPage,RegisterRequest,StatusRequest,TokenResponse,UpdateCartItemRequest}.java` | Gỡ 15 file bản cũ ở package gốc `org.example.dto` sau khi di chuyển sang `request/` và `response/`. |
| `[MODIFY]` | `src/main/java/org/example/dto/{AccountCredential,LoginResult,MenuItemView}.java` | Giữ 7 DTO nội bộ ở `org.example.dto`; bổ sung `import org.example.dto.response.{AccountRecord,FoodDto}`. |
| `[MODIFY]` | `src/main/java/org/example/controller/{Auth,Cart,Food,Order}Controller.java` | Cập nhật `import` sang `org.example.dto.request.*` và `org.example.dto.response.*`. |
| `[MODIFY]` | `src/main/java/org/example/service/{Cart,Food,Idempotency,Login,MenuQuery,Order,Register}Service.java`, `OrderResponseCodec.java` | Cập nhật `import` sang `org.example.dto.request.*` và `org.example.dto.response.*`. |
| `[MODIFY]` | `src/main/java/org/example/repository/{AccountRepository,MySqlAccountRepository}.java`, `platform/config/JacksonOrderResponseCodec.java` | Cập nhật `import` sang `org.example.dto.response.{AccountRecord,OrderDto}`. |
| `[MODIFY]` | `src/test/java/org/example/{AuthWebAndService,FoodService,MenuCacheAndQuery,MenuCacheRedis,MenuQueryService,OrderConcurrency,OrderIntegration,OrderService,OrderWeb,Phase2Contracts,RetryPolicy}Test.java` | Cập nhật `import` và FQN `org.example.dto.request.CreateOrderRequest` trong bài test. |
