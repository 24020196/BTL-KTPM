# Workload Checklist — TV2 (`feat/tv2-menu-cache-cqrs`)

> [← Xem Checklist Tổng (`../workload-checklist.md`)](../workload-checklist.md) | [Nhật ký TV2](./changelog.md) | [Codebase Delta TV2](./codebase-log.md)

> [!IMPORTANT]
> **Quy tắc chống xung đột GitHub:** Chỉ **TV2** được phép cập nhật file này trên nhánh cá nhân / PR (`LOG-TV2-nnn`). Các mục `C1`–`C5` (Shared Contracts đã `DONE`) và phần việc của TV1, TV3, TV4 nằm ở checklist tổng hoặc thư mục riêng tương ứng.

## Tổng quan Tiến độ TV2 (Progress Summary)

| Giai đoạn | Mã việc của TV2 | Hoàn thành | Tỷ lệ |
| :--- | :--- | :---: | :---: |
| **Giai đoạn 1 — Tuần 1** | `T2.1` | `1 / 1` | `100%` |
| **Giai đoạn 2 — Tuần 2 (`Bước 2B`)** | `T2.2`, `T2.3`, `T2.4`, `T2.5` | `4 / 4` | `100%` |
| **Giai đoạn 3 — Tuần 3 (`Bước 3B`)** | `T2.6` *(đang `IN_PROGRESS`)* | `0 / 1` | `0%` |
| **Giai đoạn 4 — Tuần 4 (`Bước 4A`)** | `T4.5`, `T4.6`, `V2` | `1 / 3` | `33%` |
| **Giai đoạn 5 — Tuần 5 (`Bước 5C`)** | `E3` | `1 / 1` | `100%` |
| **Tổng cộng của TV2** | **10 hạng mục** | **`7 / 10`** | **`70%`** |

---

## Giai đoạn 1 — Tuần 1 (1 mục)

- [x] **`T2.1`** *(Owner: TV2 | Depends on: `C2`, `C4` | Status: `DONE` | LOG: `LOG-006` | Updated: `2026-12-03`)*: Cấu hình Redis starter & serializer ở `platform/cache` / `platform/config`, kèm interface cache port thuần Java trong `org.example.service`.
  - **Evidence:** Thêm `spring-boot-starter-data-redis` vào `pom.xml`; tạo `MenuItemView`, `MenuCachePort` (thuần Java), `RedisCacheConfiguration`, `RedisMenuCacheAdapter` (fail-fast fallback), `NoOpMenuCacheAdapter`; `ArchitectureTest` `5/5` + `Phase2ContractsTest` `6/6` + `64/64` backend tests pass.
  - **Sửa ở `LOG-009`:** bật `byteme.cache.enabled=true` vẫn ra `NoOpMenuCacheAdapter`, và giá đọc lại từ Redis mất scale; đã sửa, `RedisCacheConfigurationTest` pass `4/4` (chưa thử với Redis server thật).

---

## Giai đoạn 2 — Tuần 2 (`Bước 2B` — 4 mục)

- [x] **`T2.2`** *(Owner: TV2 | Depends on: `C4`, `T2.1` | Status: `DONE` | LOG: `LOG-009` | Updated: `2026-12-04`)*: Tách Query Side **`MenuQueryService`** (Logical CQRS) khỏi Command Side `FoodService`; thiết kế **`MenuItemView`** (metadata) + lớp **`stock`** nội bộ ghép trả `FoodDto` giữ nguyên hợp đồng `openapi.yaml`.
  - **Evidence:** Tạo `MenuQueryService` (2 `GET` của `FoodController`), bỏ 2 hàm đọc tương ứng khỏi `FoodService`; `./mvnw test` pass `108/108` (`MenuQueryServiceTest` 2, `FoodCartSecurityTest` 9, `ArchitectureTest` 5).
- [x] **`T2.3`** *(Owner: TV2 | Depends on: `T2.1`, `T2.2` | Status: `DONE` | LOG: `LOG-010` | Updated: `2026-12-04`)*: Triển khai **Cache-Aside** (`getActiveFoods`, `getFoodById`) với TTL `60s` + jitter cho `MenuItemView`, TTL `2–5s` cho `stock`, fallback fail-fast có giới hạn về MySQL khi Redis mất kết nối (không chạy retry loop).
  - **Evidence:** Cache-Aside trong `MenuQueryService`; `./mvnw test` pass `114/114` (`MenuQueryServiceTest` 7, `MenuCacheRedisTest` 1 trên Redis thật: đọc lặp không chạm repository, TTL `60-70s`/`3s`, Redis tắt vẫn trả thực đơn). Chưa evict theo event (`T2.4`).
- [x] **`T2.4`** *(Owner: TV2 | Depends on: `C3`, `T1.4`, `T2.3` | Status: `DONE` | LOG: `LOG-011` | Updated: `2026-12-04`)*: Triển khai listener `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` xử lý `MenuChangedEvent` (`INCR meta version`) và `StockChangedEvent` (`DEL stock`).
  - **Evidence:** `MenuCacheInvalidationListener`; `./mvnw test` pass `116/116` (`MenuCacheInvalidationTest` 2: chỉ evict sau commit, rollback giữ nguyên cache; `MenuCacheRedisTest`: đổi giá thấy ngay sau khi listener chạy).
- [x] **`T2.5`** *(Owner: TV2 | Depends on: `C1`, `T2.2` | Status: `DONE` | LOG: `LOG-012` | Updated: `2026-12-04`)*: Tách query `FoodRepository` có/không `categoryId`, thêm composite indexes `idx_foods_status_category_id`, `idx_foods_status_id`, `idx_orders_status_type_created_id`, `idx_orders_user_created_id` (`02_p2_menu_query_indexes.sql` + `schema.sql`) và đo `EXPLAIN ANALYZE`.
  - **Evidence:** Tách `findAllActive`/`findActiveByCategory`; `EXPLAIN ANALYZE` trong `docs/phase2-explain.md` (`MenuQueryExplainTest`): index danh mục và đơn hàng được dùng, list toàn bộ món không hưởng lợi, `idx_foods_status_id` không được dùng; `./mvnw test` pass `117/117`.

---

## Giai đoạn 3 — Tuần 3 (`Bước 3B` — 1 mục)

- [ ] **`T2.6`** *(Owner: TV2 | Depends on: `T2.2`, `T2.3`, `T2.4`, `T2.5` | Status: `IN_PROGRESS` | LOG: `LOG-013` | Updated: `2026-12-04`)*: Viết `MenuCacheAndQueryTest.java` chứng minh warm hit (`0` SQL query), rollback transaction không làm bẩn cache, `ArchitectureTest` pass; và chuẩn bị cấu hình nền cho đối chiếu Tuần 4 cùng TV1.
  - **Evidence (một phần):** `MenuCacheAndQueryTest` 5/5 (warm hit `0` SQL, rollback không đổi cache, đặt/hủy đơn và admin đổi món thấy ngay, Redis tắt vẫn xem và đặt được); `./mvnw test` pass `122/122`, gồm `ArchitectureTest`. **Còn lại:** cấu hình nền cho đối chiếu Tuần 4, chờ chốt với TV1.

---

## Giai đoạn 4 — Tuần 4 (`Bước 4A` — 3 mục)

- [ ] **`T4.5`** *(Owner: TV2 | Depends on: `T1.5`, `T2.6`, `T3.6`, `T4.4` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Cập nhật `kaggle/script/byteme_kaggle_benchmark.ipynb` để cài `redis-server`, đóng gói `kaggle/dataset/` gồm 4 file (`application.jar`, `gatekeeper.jar`, `schema.sql`, `seed.sql`) và khởi chạy song song `gatekeeper.jar` (`:8080`) + `application.jar` (`:8081`).
  - **Evidence:** —
- [ ] **`T4.6`** *(Owner: TV2 | Depends on: `T4.5`, `T3.6`, `T1.7` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chạy thực thi bộ kịch bản k6 (gồm **Retry Workload**) trên Kaggle CPU (4 vCPU / 30 GB RAM), xuất biểu đồ/kết quả `kaggle/results/phase2/` đối chiếu baseline Phase 1 (`P95 8,56 s`, `P99 10,02 s`), và chạy lại kiểm tra OWASP ZAP / BOLA cập nhật `docs/security-report.md`.
  - **Evidence:** —
- [x] **`V2`** *(Owner: TV2 | Depends on: `T2.5`, `T4.6` | Status: `DONE` | LOG: `LOG-TV2-004` | Updated: `2026-12-11`)*: Throughput trung bình tăng rõ rệt trên luồng đọc thực đơn (so với baseline `~99 RPS`), Cache-Aside hit ratio `>= 80%`, `EXPLAIN ANALYZE` chứng minh sử dụng đúng composite index.
  - **Evidence:** Kaggle CPU `PROFILE=full`, commit `026165e`: hit ratio `93,4%`; `120.868` request đọc thực đơn (~570 RPS) so với tổng ~99 RPS của Phase 1; `EXPLAIN ANALYZE` ở `docs/phase2-explain.md`. Đối chiếu ở `docs/phase2-acceptance.md`.
  - **Giới hạn:** một lượt đo; kịch bản khác Phase 1; `idx_foods_status_id` không được dùng.

---

## Giai đoạn 5 — Tuần 5 (`Bước 5C` — 1 mục)

- [x] **`E3`** *(Owner: TV2 | Depends on: `E1`, `V2` | Status: `DONE` | LOG: `LOG-TV2-007` | Updated: `2026-12-11`)*: Chạy thí nghiệm **Ablation Cache-Aside & Fallback** đối chiếu **Phase 2 Cache OFF** vs **Cache ON** vs **Redis Down (fail-fast fallback)** trên workload đọc thực đơn nặng xen kẽ ghi giá/kho; đo RPS, P95/P99 đọc thực đơn, Redis hit ratio (`>= 80%`), tỷ lệ giảm SQL query, `0%` lỗi `5xx` khi Redis tắt và ghép cùng `EXPLAIN ANALYZE` (`docs/phase2-explain.md`).
  - **Evidence:** Kaggle CPU, `n = 3`: hit ratio `99,05%`; SQL `53.519 → 993`; P95 đọc thực đơn `14,8 → 11,3 ms`; `0` SQL lặp khi hỏi lại `404`; Redis tắt `0` lỗi `5xx` / `24.624` request; phục hồi `5,9 s`. Xem `kaggle/results/comparison/e3/`.
