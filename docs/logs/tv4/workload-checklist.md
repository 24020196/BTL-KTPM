# Workload Checklist — TV4 (`feat/tv4-gatekeeper-infra`)

> [← Xem Checklist Tổng (`../workload-checklist.md`)](../workload-checklist.md) | [Nhật ký TV4](./changelog.md) | [Codebase Delta TV4](./codebase-log.md)

> [!IMPORTANT]
> **Quy tắc chống xung đột GitHub:** Chỉ **TV4** được phép cập nhật file này trên nhánh cá nhân / PR (`LOG-TV4-nnn`). Các mục `C1`–`C5` (Shared Contracts đã `DONE`) và phần việc của TV1, TV2, TV3 nằm ở checklist tổng hoặc thư mục riêng tương ứng.

## Tổng quan Tiến độ TV4 (Progress Summary)

| Giai đoạn | Mã việc của TV4 | Hoàn thành | Tỷ lệ |
| :--- | :--- | :---: | :---: |
| **Giai đoạn 1 — Tuần 1** | `T4.1` | `1 / 1` | `100%` |
| **Giai đoạn 2 — Tuần 2 (`Bước 2D`)** | `T4.2`, `T4.3` | `2 / 2` | `100%` |
| **Giai đoạn 3 — Tuần 3 (`Bước 3D`)** | `T4.4` | `1 / 1` | `100%` |
| **Giai đoạn 4 — Tuần 4 (`Bước 4D`)** | `V6` | `0 / 1` | `0%` |
| **Giai đoạn 5 — Tuần 5 (`Bước 5E`)** | `E5`, `E6` | `0 / 2` | `0%` |
| **Tổng cộng của TV4** | **7 hạng mục** | **`4 / 7`** | **`57%`** |

---

## Giai đoạn 1 — Tuần 1 (1 mục)

- [x] **`T4.1`** *(Owner: TV4 | Depends on: `C2`, `C4` | Status: `DONE` | LOG: `LOG-006` | Updated: `2026-12-03`)*: Khởi tạo module `gatekeeper/` (Spring Cloud Gateway, `pom.xml`, `Dockerfile`, đóng gói `gatekeeper.jar`) **chỉ mount `public.pem` (read-only)**, không có `private.pem` hay `DB_*`.
  - **Evidence:** Tạo Maven project độc lập `gatekeeper/` (`Spring Cloud 2025.0.0`, `GatekeeperProperties` chỉ dùng `public.pem`); `.\mvnw.cmd -f gatekeeper/pom.xml test package` pass `GatekeeperApplicationTest` (`1/1`) và đóng gói `gatekeeper/target/gatekeeper.jar` (`45,781,751` bytes).

---

## Giai đoạn 2 — Tuần 2 (`Bước 2D` — 2 mục)

- [x] **`T4.2`** *(Owner: TV4 | Depends on: `C2`, `C5`, `T4.1` | Status: `DONE` | LOG: `LOG-017, LOG-018` | Updated: `2026-12-06`)*: Cài đặt chuỗi filter biên trên Gatekeeper: body size limit, strip header giả mạo, edge IP rate limit (Redis), verify JWT RS256, gắn `X-Correlation-Id` + `X-Gateway-Signature` + trusted `X-Forwarded-For`, và cấu hình **`Retry` GatewayFilter non-nested theo hợp đồng `6.5` của TV1** (`502`/`504` chỉ cho `GET` và `POST /api/orders` có `Idempotency-Key`, không retry `4xx`/`429`/`503`).
  - **Evidence:** Cài đặt `HeaderSanitizationFilter`, `RequestBodySizeLimitFilter` (`413` + bounded cache replay body), `EdgeRateLimitFilter` + `RedisEdgeRateLimitStore`/`InMemoryEdgeRateLimitStore`, `EdgeJwtVerificationFilter` + `PublicKeyJwtVerifier`, `TrustedForwardingFilter` + `GatewayHmacSigner`, và 3 route `Retry` (`series: []`) trong `gatekeeper/src/main/resources/application.yml`. Full `.\mvnw.cmd -f gatekeeper/pom.xml test` trên Docker `29.8.1` pass `7/7` (`GatekeeperApplicationTest` 1/1, `GatekeeperE2eTest` 5/5, `GatekeeperRedisRateLimitIntegrationTest` 1/1) và `package` đóng gói `gatekeeper.jar` (`46,455,899` bytes).
- [x] **`T4.3`** *(Owner: TV4 | Depends on: `T4.2` | Status: `DONE` | LOG: `LOG-017, LOG-018` | Updated: `2026-12-06`)*: Cập nhật `compose.yaml` chạy 4 container (`byteme-gatekeeper`, `byteme-backend`, `mysql`, `redis`) cô lập `internal-net`; gắn `InternalGatewayFilter` tại backend chống truy cập trực tiếp (tắt ở test MockMvc qua cờ `gateway.trust.enabled=false`).
  - **Evidence:** Thêm `ClientIpResolver.hasValidGatewaySignature` + `InternalGatewayFilter` (chặn bypass cả `/actuator/health/**` khi `byteme.gateway.enforce-internal-auth=true`) trong `SecurityConfiguration`; nâng cấp `compose.yaml` 4 container cô lập `internal-net`. Full `.\mvnw.cmd test` trên Docker `29.8.1` pass `145/145` (gồm `ArchitectureTest` 5/5, `InternalGatewayFilterTest` 4/4, `GatewayBypassWebTest` 1/1, `GatewayBypassIntegrationTest` 1/1); `docker compose up -d --build --wait` khởi chạy đủ 4 container healthy, `byteme-gatekeeper` chỉ giữ `public.pem` (không có `DB_*` / `private.pem`), và truy cập trực tiếp `byteme-backend:8080/api/foods` bị chặn `403 FORBIDDEN`.

---

## Giai đoạn 3 — Tuần 3 (`Bước 3D` — 1 mục)

- [x] **`T4.4`** *(Owner: TV4 | Depends on: `T4.2`, `T4.3` | Status: `DONE` | LOG: `LOG-017, LOG-018` | Updated: `2026-12-06`)*: Viết E2E test kiểm tra chặn bypass gateway, từ chối token rác tại biên (`401`), giới hạn body quá lớn (`413`), và chặn giả mạo `X-Forwarded-For`.
  - **Evidence:** `GatekeeperE2eTest` (`5/5`), `GatekeeperRedisRateLimitIntegrationTest` (`1/1`), `InternalGatewayFilterTest` (`4/4`), `GatewayBypassWebTest` (`1/1`), `GatewayBypassIntegrationTest` (`1/1`) đều pass trong lượt full Docker (`.\mvnw.cmd test` `145/145`, `.\mvnw.cmd -f gatekeeper/pom.xml test` `7/7`), cùng smoke test `docker compose up --build` (`200` qua Gatekeeper có `X-Correlation-Id`, `401` thiếu/sai JWT tại biên, `403` khi bypass backend).

---

## Giai đoạn 4 — Tuần 4 (`Bước 4D` — 1 mục)

- [ ] **`V6`** *(Owner: TV4 | Depends on: `V1`, `V2`, `V3`, `V4`, `V5` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Cổng kiểm chứng cuối trước merge/nộp — full `./mvnw test` (`ArchitectureTest` + `DatabaseDesignTests` + toàn bộ integration tests) pass, `docker compose up` chạy đủ 4 container cô lập `internal-net`, và chạy lại OWASP ZAP / BOLA không phát sinh lỗ hổng mới.
  - **Evidence:** —

---

## Giai đoạn 5 — Tuần 5 (`Bước 5E` — 2 mục)

- [ ] **`E5`** *(Owner: TV4 | Depends on: `E1`, `V1` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chạy thí nghiệm **Apples-to-Apples Phase 1 (`ed8be73`) vs Phase 2** trên Kaggle CPU (`4 vCPU / 30 GB RAM`) sử dụng **đúng kịch bản k6 gốc của Phase 1** (`50→200→500 VUs`, 4 endpoints) ở 2 chế độ (tắt rate limit so sức chịu tải thuần, và bật bảo vệ đầy đủ), xuất biểu đồ & bảng so sánh P50/P95/P99 theo từng endpoint (`2xx` riêng, `429`/`503` riêng) và RPS.
  - **Evidence:** —
- [ ] **`E6`** *(Owner: TV4 | Depends on: `E1`, `V6` | Status: `TODO` | LOG: `—` | Updated: `—`)*: Chạy thí nghiệm **Gatekeeper Overhead & Edge Blocking** đối chiếu **Direct Backend (Phase 1)** vs **Qua Gatekeeper (Phase 2)**: đo latency overhead (ms) trên request hợp lệ, tỷ lệ chặn sớm lưu lượng độc hại tại biên (`401` token rác, `413` body > 1 MB, `429` edge spam, `403` bypass), và lập bảng đối chiếu cảnh báo OWASP ZAP / BOLA trước & sau (`docs/security-report.md`).
  - **Evidence:** —
