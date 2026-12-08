# Nhật ký Thay đổi — TV2 (Dự án ByteMe / KTPM)

> [← Xem Nhật ký Nền chung (`../changelog.md`)](../changelog.md) | [Workload Checklist TV2](./workload-checklist.md) | [Codebase Delta TV2](./codebase-log.md)

> [!IMPORTANT]
> **Quy tắc chống xung đột GitHub:** Chỉ **TV2** (hoặc AI Agent đang làm việc cho TV2) được phép chỉnh sửa file này trên nhánh cá nhân / PR. Sử dụng dải mã **`LOG-TV2-001`**, `LOG-TV2-002`, ... và **KHÔNG** chỉnh sửa `../changelog.md` hay thư mục của TV1, TV3, TV4.

## Quy ước Entry

Mỗi tác vụ thực thi của TV2 phải chèn một entry mới lên đầu mục **Lịch sử Thay đổi** bên dưới theo cấu trúc:
- **Timestamp**: Thời điểm khởi tạo / hoàn tất (`YYYY-MM-DD HH:mm (+07:00)`)
- **Status**: `IN_PROGRESS` (ghi trước khi sửa code) → `DONE` (cập nhật sau khi verify thành công) hoặc `ROLLED_BACK`
- **Baseline Commit**: Mã commit git tại thời điểm bắt đầu
- **Request**: Tóm tắt yêu cầu của người dùng
- **Design Decisions**: Các quyết định kiến trúc/thiết kế đã chốt qua Grill-Me
- **Planned / Changed Files**: Danh sách file dự kiến và thực tế thay đổi (`[NEW]`, `[MODIFY]`, `[DELETE]`)
- **Summary of Changes**: Tóm tắt nội dung thực hiện (cập nhật khi `DONE`)
- **Verification**: Lệnh kiểm chứng và kết quả thực tế (cập nhật khi `DONE`)

---

## Lịch sử Thay đổi (Từ sau `LOG-023`)

> Lịch sử từ `LOG-001` đến `LOG-023` được lưu cố định tại [docs/logs/changelog.md](../changelog.md). TV2 chèn entry `LOG-TV2-001` ngay dưới dòng này khi bắt đầu tác vụ mới.
