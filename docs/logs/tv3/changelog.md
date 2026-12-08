# Nhật ký Thay đổi — TV3 (Dự án ByteMe / KTPM)

> [← Xem Nhật ký Nền chung (`../changelog.md`)](../changelog.md) | [Workload Checklist TV3](./workload-checklist.md) | [Codebase Delta TV3](./codebase-log.md)

> [!IMPORTANT]
> **Quy tắc chống xung đột GitHub:** Chỉ **TV3** (hoặc AI Agent đang làm việc cho TV3) được phép chỉnh sửa file này trên nhánh cá nhân / PR. Sử dụng dải mã **`LOG-TV3-001`**, `LOG-TV3-002`, ... và **KHÔNG** chỉnh sửa `../changelog.md` hay thư mục của TV1, TV2, TV4.

## Quy ước Entry

Mỗi tác vụ thực thi của TV3 phải chèn một entry mới lên đầu mục **Lịch sử Thay đổi** bên dưới theo cấu trúc:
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

> Lịch sử từ `LOG-001` đến `LOG-023` được lưu cố định tại [docs/logs/changelog.md](../changelog.md). TV3 chèn entry `LOG-TV3-001` ngay dưới dòng này khi bắt đầu tác vụ mới.
