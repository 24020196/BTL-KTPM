# Codebase Log (Delta) — TV2 (Dự án ByteMe / KTPM)

> [← Xem Bản đồ Nền chung (`../codebase-log.md`)](../codebase-log.md) | [Nhật ký TV2](./changelog.md) | [Workload Checklist TV2](./workload-checklist.md)

> [!IMPORTANT]
> **Quy tắc chống xung đột GitHub:** File này chỉ ghi **phần bổ sung / thay đổi (delta)** do **TV2** thực hiện sau mốc nền [docs/logs/codebase-log.md](../codebase-log.md) (`LOG-023`, baseline `f0264f0`). **KHÔNG** chỉnh sửa file tổng `../codebase-log.md` trên nhánh cá nhân / PR.

---

## 1. File / Class / Endpoint thêm, sửa hoặc xóa

| Mã LOG | Thao tác | Đường dẫn | Class / Endpoint / Mô tả thay đổi |
| :--- | :---: | :--- | :--- |
| — | — | — | *(Chưa có delta mới sau `LOG-023`)* |

## 2. Database Schema / Upgrades

| Mã LOG | File SQL / Entity | Mô tả thay đổi |
| :--- | :--- | :--- |
| — | — | *(Chưa có thay đổi)* |

## 3. Cấu hình & Biến môi trường *(Không ghi giá trị bí mật)*

| Mã LOG | File cấu hình | Key / Biến môi trường & Giá trị mặc định |
| :--- | :--- | :--- |
| — | — | *(Chưa có thay đổi)* |

## 4. Kiểm thử, Benchmark & Scripts mới

| Mã LOG | Đường dẫn | Phạm vi & Ghi chú |
| :--- | :--- | :--- |
| `LOG-TV2-001` | `kaggle/results/phase2/` | `[NEW]` Kết quả Kaggle CPU `PROFILE=full` (k6 mixed + retry, telemetry, BOLA, biểu đồ) và `README.md` |
| `LOG-TV2-001` | `zap/phase2/` | `[NEW]` Báo cáo OWASP ZAP của cùng lượt chạy |
| `LOG-TV2-002` | `src/test/java/org/example/OpsBulkheadIsolationIntegrationTest.java` | `[MODIFY]` Đọc gauge làn `ops` từ `MeterRegistry` thay vì qua HTTP (`AMD-005`) |
| `LOG-TV2-003` | `docs/phase2-concurrency-verification.md` | `[NEW]` Báo cáo 20 vòng `OrderConcurrencyTest` (`T1.6`, `V3`) |
| `LOG-TV2-004` | `docs/phase2-acceptance.md` | `[NEW]` Bảng nghiệm thu `T4.6`, `V1`–`V5` |
| `LOG-TV2-004` | `docs/security-report.md` | `[MODIFY]` Mục 9: kiểm thử lại Phase 2 |
| `LOG-TV2-005` | `docs/phase2-acceptance.md` | `[MODIFY]` Kết quả cổng `V6` |
| `LOG-TV2-006` | `kaggle/compare/` | `[NEW]` Bộ chạy so sánh dùng chung (`E1`) |
| `LOG-TV2-007` | `kaggle/compare/e3.py`, `k6-e3-cache.js` | `[NEW]` Thí nghiệm cache `E3` (chưa chạy) |
| `LOG-TV2-008` | `kaggle/compare/e5.py`, `k6-e5-step.js` | `[NEW]` Thí nghiệm `E5` |
| `LOG-TV2-009` | `kaggle/compare/e2.py`, `e4.py`, `e6.py` và kịch bản k6 | `[NEW]` Thí nghiệm `E2`, `E4`, `E6`  |
| `LOG-TV2-007` | `kaggle/results/comparison/e3/` | `[NEW]` Kết quả lượt đầy đủ `E3` |
| `LOG-TV2-008` | `kaggle/results/comparison/e5/` | `[NEW]` Kết quả lượt đầy đủ `E5` |
| `LOG-TV2-009` | `kaggle/results/comparison/e2/` | `[NEW]` Kết quả lượt đầy đủ `E2` |
| `LOG-TV2-009` | `kaggle/results/comparison/e4/` | `[NEW]` Kết quả lượt đầy đủ `E4` |
| `LOG-TV2-009` | `kaggle/results/comparison/e6/` | `[NEW]` Kết quả lượt đầy đủ `E6` |
