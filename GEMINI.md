# GEMINI.md — Project Rules Pointer (KTPM)

Toàn bộ quy tắc vận hành bắt buộc cho AI Agent trong dự án này được định nghĩa thống nhất tại `AGENTS.md` (cùng thư mục gốc).

Mọi tác vụ chỉnh sửa mã nguồn hoặc thực thi lệnh ghi **bắt buộc** tuân thủ đầy đủ chu trình 5 bước trong `AGENTS.md`:
1. **Read Log**: Đọc `docs/logs/codebase-log.md` và `docs/logs/changelog.md`.
2. **Grill-Me**: Làm rõ mọi yêu cầu/ràng buộc chưa minh bạch trước khi thiết kế.
3. **Plan & Approval**: Lập kế hoạch chi tiết và chờ người dùng duyệt trước khi sửa file.
4. **Pre-Execution Log**: Ghi entry `IN_PROGRESS` vào `docs/logs/changelog.md` trước khi thực thi.
5. **Execute, Verify & Post-Execution Log**: Thực thi, chạy kiểm chứng, cập nhật `DONE` trong `docs/logs/changelog.md` và đồng bộ `docs/logs/codebase-log.md`.
