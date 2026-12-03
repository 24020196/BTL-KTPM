# Nhật ký Thay đổi (Changelog) — Dự án KTPM

> [← Quay lại README chính](../../README.md) | [Xem Bản đồ Mã nguồn (`codebase-log.md`)](./codebase-log.md)

Tài liệu này ghi nhận mọi thay đổi quan trọng về mã nguồn, cấu hình, database migration, kiểm thử và tài liệu theo quy trình bắt buộc trong [`AGENTS.md`](../../AGENTS.md).

## Quy ước Entry

Mỗi tác vụ thực thi phải có một entry theo cấu trúc:
- **Timestamp**: Thời điểm khởi tạo / hoàn tất (`YYYY-MM-DD HH:mm (+07:00)`)
- **Status**: `IN_PROGRESS` (ghi trước khi sửa code) → `DONE` (cập nhật sau khi verify thành công) hoặc `ROLLED_BACK`
- **Baseline Commit**: Mã commit git tại thời điểm bắt đầu
- **Request**: Tóm tắt yêu cầu của người dùng
- **Design Decisions**: Các quyết định kiến trúc/thiết kế đã chốt qua Grill-Me
- **Planned / Changed Files**: Danh sách file dự kiến và thực tế thay đổi (`[NEW]`, `[MODIFY]`, `[DELETE]`)
- **Summary of Changes**: Tóm tắt nội dung thực hiện (cập nhật khi `DONE`)
- **Verification**: Lệnh kiểm chứng và kết quả thực tế (cập nhật khi `DONE`)

---

## [LOG-001] Khởi tạo Codebase Log & Agent Workflow Rules

- **Timestamp:** 2026-12-03 15:01 → 15:04 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `d2bcd85`
- **Request:** Log toàn bộ mã nguồn hiện tại vào thư mục `docs/logs/` và thêm rule cho AI Agent luôn đọc log, Grill-Me, lập plan, cập nhật log trước và sau khi thực thi.
- **Design Decisions:**
  - **Định dạng log (A1 + góp ý thư mục):** Lưu trong `docs/logs/` gồm `docs/logs/codebase-log.md` (bản đồ kiến trúc & danh mục chi tiết toàn bộ codebase) và `docs/logs/changelog.md` (nhật ký thay đổi theo vòng đời).
  - **Phạm vi log ban đầu (A2):** Toàn bộ `src/main`, Flyway migrations, `src/test`, và cấu hình build/deploy (`pom.xml`, `Dockerfile`, `docker-compose.yml`, `.env.example`, `.gitignore`); tuyệt đối không đọc/ghi dữ liệu từ `.env`.
  - **Vị trí & tối ưu token Rule (A3):** Đặt bộ quy tắc đầy đủ tại `AGENTS.md` ở root dự án và tạo file trỏ gọn `GEMINI.md` để tránh nhân đôi ngân sách token rules.
  - **Chu trình Rule (A4):** `Read Log` → `Grill-Me` → `Plan & Approval` → `Pre-Execution Log (IN_PROGRESS)` → `Execute & Verify` → `Post-Execution Log (DONE) & đồng bộ codebase-log.md` (bắt buộc cho mọi tác vụ chỉnh sửa/thực thi; miễn trừ câu hỏi read-only thuần túy).
- **Planned / Changed Files:**
  - `[NEW]` `docs/logs/changelog.md`
  - `[NEW]` `docs/logs/codebase-log.md`
  - `[NEW]` `AGENTS.md`
  - `[NEW]` `GEMINI.md`
  - `[MODIFY]` `README.md`
- **Summary of Changes:**
  - Tạo `docs/logs/codebase-log.md` ghi nhận chi tiết kiến trúc, tech stack, schema Flyway (`V1`, `V2`), 8 Entity/Enum, 5 Repository, Security & JWT, `GlobalExceptionHandler`, 14 DTO, 5 Mapper, 5 Service, 16 REST endpoints, 8 test suite (`Controllers/` & `Concurrency/`), và chỉ mục đầy đủ 71 file.
  - Tạo `docs/logs/changelog.md` theo quy ước vòng đời `IN_PROGRESS` → `DONE` / `ROLLED_BACK`.
  - Tạo `AGENTS.md` và `GEMINI.md` tại root repo để tự động áp dụng quy trình 5 bước bắt buộc cùng các ràng buộc kỹ thuật & bảo mật của KTPM.
  - Bổ sung mục `5.7. Tài liệu theo dõi mã nguồn & quy trình Agent` vào `README.md`.
- **Verification:**
  - Đối chiếu độ phủ file trong `docs/logs/codebase-log.md`: `Total expected: 71 Missing: 0`.
  - Kiểm tra kích thước rule Antigravity (< 24,000 bytes): `AGENTS.md` = `4,246` bytes, `GEMINI.md` = `939` bytes.
  - Kiểm tra `git status -u -s`: chỉ gồm đúng 5 file (` M README.md`, `?? AGENTS.md`, `?? GEMINI.md`, `?? docs/logs/changelog.md`, `?? docs/logs/codebase-log.md`).
  - Xác nhận an toàn bảo mật: không đọc và không lưu nội dung từ `.env`.
