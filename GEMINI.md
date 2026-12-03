# GEMINI.md — Project Rules Pointer (KTPM)

Toàn bộ quy tắc vận hành bắt buộc cho AI Agent trong dự án này được định nghĩa thống nhất tại `AGENTS.md` (cùng thư mục gốc).

Mọi tác vụ chỉnh sửa mã nguồn hoặc thực thi lệnh ghi **bắt buộc** tuân thủ đầy đủ chu trình 5 bước trong `AGENTS.md`:
1. **Read Log**: Đọc `docs/logs/codebase-log.md`, `docs/logs/changelog.md` và `docs/logs/workload-checklist.md`.
2. **Grill-Me**: Làm rõ mọi yêu cầu/ràng buộc chưa minh bạch trước khi thiết kế.
3. **Plan & Approval**: Lập kế hoạch chi tiết và chờ người dùng duyệt trước khi sửa file.
4. **Pre-Execution Log**: Ghi entry `IN_PROGRESS` vào `docs/logs/changelog.md` và đánh dấu `IN_PROGRESS` mã việc tương ứng (nếu có) trong `docs/logs/workload-checklist.md` trước khi thực thi.
5. **Execute, Verify & Post-Execution Log**: Thực thi, chạy kiểm chứng, cập nhật `DONE` trong `docs/logs/changelog.md`, đồng bộ `docs/logs/codebase-log.md`, và tick `[x]`/`DONE` kèm bằng chứng kiểm chứng trong `docs/logs/workload-checklist.md`.
