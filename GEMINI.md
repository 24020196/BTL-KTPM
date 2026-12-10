# GEMINI.md — Project Rules Pointer (KTPM)

Toàn bộ quy tắc vận hành bắt buộc cho AI Agent trong dự án này được định nghĩa thống nhất tại `AGENTS.md` (cùng thư mục gốc).

Mọi tác vụ chỉnh sửa mã nguồn hoặc thực thi lệnh ghi **bắt buộc** tuân thủ đầy đủ chu trình 5 bước và quy tắc phân vùng log theo thành viên (`docs/logs/tv1..4/`) trong `AGENTS.md`:
1. **Read Log**: Đọc 3 file nền tổng (`docs/logs/{codebase-log,changelog,workload-checklist}.md`) kết hợp bộ log riêng `docs/logs/tv{x}/` của thành viên phụ trách (và chỉ đọc `tv*/codebase-log.md` khác nếu cần nắm delta liên quan).
2. **Grill-Me**: Làm rõ mọi yêu cầu/ràng buộc chưa minh bạch trước khi thiết kế; nếu chưa nhận diện chắc chắn `TV1`–`TV4` từ nhánh git hoặc `Owner` mã việc thì **bắt buộc hỏi xác nhận thành viên** trước khi đi tiếp.
3. **Plan & Approval**: Lập kế hoạch chi tiết và chờ người dùng duyệt trước khi sửa file.
4. **Pre-Execution Log**: Ghi entry `IN_PROGRESS` (`LOG-TV{x}-nnn`) vào `docs/logs/tv{x}/changelog.md` và đánh dấu `IN_PROGRESS` mã việc tương ứng (nếu có) trong `docs/logs/tv{x}/workload-checklist.md` trước khi thực thi.
5. **Execute, Verify & Post-Execution Log**: Thực thi, chạy kiểm chứng, cập nhật `DONE` (`LOG-TV{x}-nnn`) trong `docs/logs/tv{x}/changelog.md`, ghi delta vào `docs/logs/tv{x}/codebase-log.md`, và tick `[x]`/`DONE` kèm bằng chứng trong `docs/logs/tv{x}/workload-checklist.md`.

> **Chống xung đột GitHub:** Trên nhánh cá nhân/PR, **CẤM sửa** 3 file log tổng tại `docs/logs/` và **CẤM sửa** `docs/logs/tv{y}/` của thành viên khác (`y ≠ x`). Chỉ tổng hợp về 3 file tổng khi chốt giai đoạn trên nhánh chính theo lệnh tường minh.
>
> **Điều chỉnh phần việc đã chốt `DONE`:** Nếu tác vụ sửa/mở rộng phần việc đã chốt `DONE`, bắt buộc ghi entry `AMD-nnn` vào `docs/logs/amendments-log.md` (kèm Ma trận Bàn giao `TV1`–`TV4`) và bổ sung dòng `- **Amendment (...):**` dưới từng mục chịu tác động trong `docs/logs/workload-checklist.md` (giữ nguyên `- **Evidence:**` gốc). **Không** tạo `AMD-nnn` khi chỉ sửa mô tả, phạm vi hoặc phân công các mục chưa hoàn thành (`TODO`/`IN_PROGRESS`/`BLOCKED`) — chỉ ghi vào `docs/logs/tv{x}/changelog.md`.
