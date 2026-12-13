# GEMINI.md — Project Rules Pointer (KTPM)

Toàn bộ quy tắc vận hành bắt buộc cho AI Agent trong dự án này được định nghĩa thống nhất tại `AGENTS.md` (cùng thư mục gốc).

Mọi tác vụ chỉnh sửa mã nguồn hoặc thực thi lệnh ghi **bắt buộc** tuân thủ đầy đủ chu trình 5 bước trong `AGENTS.md`:
1. **Read Log**: Đọc 2 file nền lịch sử `docs/logs/codebase-log.md`, `docs/logs/changelog.md`, file checklist chung `docs/logs/workload-checklist.md`, và các file log phân vùng trong `docs/logs/tv1..4/`.
2. **Grill-Me**: Làm rõ mọi yêu cầu/ràng buộc chưa minh bạch và **xác định `TVx`** (tự động qua tên nhánh git `tv1..tv4`, hoặc `Owner` duy nhất trong `workload-checklist.md`; nếu chưa rõ — ví dụ nhánh tên cá nhân hoặc mã việc đồng sở hữu — **bắt buộc hỏi xác nhận**).
3. **Plan & Approval**: Lập kế hoạch chi tiết (ghi rõ `TVx` và đường dẫn log mục tiêu `docs/logs/tv{x}/`) và chờ người dùng duyệt trước khi sửa file.
4. **Pre-Execution Log**: Ghi entry `IN_PROGRESS` với mã `LOG-TV{x}-xxx` vào `docs/logs/tv{x}/changelog.md`; nếu tác vụ gắn mã việc thuộc mình trong `docs/logs/workload-checklist.md`, chỉ cập nhật đúng dòng mã việc đó sang `IN_PROGRESS` (**không sửa `Progress Summary`**).
5. **Execute, Verify & Post-Execution Log**: Thực thi, chạy kiểm chứng, cập nhật `DONE` trong `docs/logs/tv{x}/changelog.md`, ghi delta vào `docs/logs/tv{x}/codebase-log.md`, và tick `[x]`/`DONE` + `Evidence` chỉ trên dòng mã việc thuộc sở hữu của mình trong `docs/logs/workload-checklist.md`.

> **Chống xung đột merge GitHub:** Trên mọi nhánh cá nhân / PR, **CẤM tuyệt đối** ghi/sửa `docs/logs/changelog.md` (tổng), `docs/logs/codebase-log.md` (tổng), 2 bảng `Progress Summary` trong `docs/logs/workload-checklist.md`, hoặc thư mục `docs/logs/tv{y}/` của thành viên khác. Chỉ tổng hợp lại trên nhánh chính (`main`) khi có lệnh tường minh của người dùng.
