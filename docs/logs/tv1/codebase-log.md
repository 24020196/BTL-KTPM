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

## [LOG-TV1-012] Kiểm thử xác minh, đồng bộ thay đổi và push nhánh `lam`

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `src/main/java/org/example/repository/OrderRepository.java` | Chuẩn hóa thụt lề 2 space cho `findByIdForUpdate`, `FILTER`, `search`, `countMatching`, `findPage`. |
| `[MODIFY]` | `src/main/java/org/example/service/CartService.java` | Cập nhật comment giải thích khóa `User` tại `addToCart` và định dạng lại `getItemsForCheckout`. |
| `[MODIFY]` | `docs/phase2-improvements.md` | Gộp mục `2.3. Unit of Work & Transaction Boundary` và đánh số lại `2.3. Retry Pattern chuẩn Azure`. |

## [LOG-TV1-011] Tinh chỉnh 4 chi tiết kỹ thuật trong kịch bản TN1 sau kiểm chứng mã nguồn

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `docs/ThiNghiem/tn1-concurrency-retry-spec.md` | Giữ nguyên `110` dòng, tinh chỉnh 4 chi tiết sau đối chiếu code thật: tách rõ cấu hình `innodb_lock_wait_timeout` cố định vs lượt tiêm lỗi phụ `V2 vs V3`, làm rõ biên khóa chéo `User ↔ Cart` (`fk_orders_user`), ràng buộc chuyển `PROCESSING` sau `confirm 200` (`OrderService.canMove`), và đối chiếu `TransientRetryExecutor` với quy ước `503` + `Retry-After`. |

## [LOG-TV1-010] Tạo 3 tài liệu mô tả kịch bản TN2, TN3, TN4 (Mục 3, 4, 5)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `docs/ThiNghiem/tn2-cache-cqrs-spec.md` | Mô tả kịch bản thí nghiệm **TN2** (`91` dòng, 3 vòng `Base → +3.1 → +3.2`, phủ `10/10` endpoint, `1` luồng thống nhất, tách mã HTTP `504 → 503 → 502`, giải thích `currentMetaVersion()` trước DB, `stock:all`, `AFTER_COMMIT` và bỏ `@Transactional`). |
| `[NEW]` | `docs/ThiNghiem/tn3-auth-resilience-spec.md` | Mô tả kịch bản thí nghiệm **TN3** (`96` dòng, 4 vòng `Base → +4.1 → +4.2 → +4.3`, phủ `6/6` endpoint, `1` luồng thống nhất, tách mã HTTP `504 → 423 → 429/500 → 503`, giải thích `dummyHash`, HMAC `ClientIpResolver` và thứ tự `LoadSheddingFilter(16)` trước `LoginIpFilter`). |
| `[NEW]` | `docs/ThiNghiem/tn4-gatekeeper-parity-spec.md` | Mô tả kịch bản thí nghiệm **TN4** (`92` dòng, 4 vòng `Base → +5.1 → +5.2 → +5.3`, phủ `6/6` nhóm route Gatekeeper + mũi dò bypass, `1` luồng thống nhất, tách mã HTTP `500 → 502/504 → 413/429/401/403 → 503`, giải thích Heap buffer `RequestBodySizeLimitFilter`, RS256 trên Netty, `0` edge retry và kỷ luật `5` tiến trình trên `4 vCPU`). |

## [LOG-TV1-009] Tách mã HTTP không trùng giữa 4 vòng & phủ đủ 9 endpoint trong kịch bản TN1

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `docs/ThiNghiem/tn1-concurrency-retry-spec.md` | Cập nhật lên 110 dòng: bổ sung đủ `9/9` endpoint bị ảnh hưởng bởi `2.1`–`2.3` (`CartController` 3, `OrderController` 4, `FoodController` 2) vào cùng 1 luồng thống nhất và tách mã HTTP không trùng lặp qua 4 vòng (`400`/`404`/`422` nghiệp vụ, `409` Vòng 0, `500` Vòng 1 Deadlock, `504` Vòng 2 Lock Timeout, `503` Vòng 3 van xả Retry Budget). |

## [LOG-TV1-008] Viết lại ngắn gọn kịch bản TN1 theo quy trình lặp 4 vòng (`Base → 2.1 → 2.2 → 2.3`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[MODIFY]` | `docs/ThiNghiem/tn1-concurrency-retry-spec.md` | Rút gọn còn 88 dòng theo dạng mô tả kịch bản thí nghiệm lặp 4 vòng (`Vòng 0: Base` → `Vòng 1: +2.1` → `Vòng 2: +2.2` → `Vòng 3: +2.3`), lược bỏ kế hoạch triển khai code, giữ 1 luồng hỗn hợp thống nhất (không chia nhóm VU), phân tích `UserRepository.findByIdForUpdate(userId)` trước `cartRepository` khi khách chưa có giỏ và bảng tiến hóa 4 vòng. |

## [LOG-TV1-007] Tạo đặc tả kịch bản kiểm thử TN1 (`2.1` → `2.3`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `docs/ThiNghiem/tn1-concurrency-retry-spec.md` | Tài liệu đặc tả Test Spec **TN1** (`/k6-create`) chứng minh mục `2.1` → `2.3`: 1 luồng hỗn hợp thống nhất (`ramping-vus` `10→30→55 VUs`, không chia nhóm VU) gọi trực tiếp Backend `:8080`, bổ sung phân tích & kịch bản kiểm chứng khóa `UserRepository.findByIdForUpdate(userId)` trước `cartRepository` khi khách chưa có giỏ (chống Gap-Lock Deadlock & Stale Snapshot `REPEATABLE READ`), hợp đồng HTTP & `thresholds`, điều phối hộp trắng 3 pha (`runner_tn1.py`), khung đối chiếu Baseline vs Phase 2 và giao diện Kaggle Notebook. |

## [LOG-TV1-006] Tạo báo cáo phân tích thông số benchmark Phase 2 (`2.1` → `5.3`)

| Thao tác | Đường dẫn | Tóm tắt thay đổi / Thành phần chính |
| :--- | :--- | :--- |
| `[NEW]` | `docs/logs/phase2-benchmark-metrics-report.md` | Báo cáo phân tích thông số benchmark (`code-to-benchmark-metrics-analyzer`) cho 11 mục `2.1` → `5.3` của `docs/phase2-improvements.md` tại mốc `95a36b8`: ma trận 3 vai trò × 3 tầng, tiêu chí Chấp nhận/Bác bỏ, instrumentation checklist và 4 điểm nóng từ mã nguồn. |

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
