# Nhật ký Thay đổi (Changelog) — TV2 (Dự án ByteMe / KTPM)

> [← Changelog tổng (FROZEN)](../changelog.md) | [Codebase Delta TV2](./codebase-log.md) | [Workload Checklist chung](../workload-checklist.md) | [Quy tắc AGENTS.md](../../../AGENTS.md)

Tài liệu này ghi nhận các tác vụ của **TV2** sau mốc đóng băng log tổng (`LOG-023` nghiệp vụ / `LOG-024` chốt mốc quản trị). Trên nhánh cá nhân/PR của **TV2**, mọi nhật ký thay đổi chỉ được ghi tại file này để tránh xung đột merge.

## Quy ước Entry

- **Mã log:** Tăng dần độc lập cho TV2: `LOG-TV2-001`, `LOG-TV2-002`, ... (entry mới nhất đặt ở trên cùng).
- **Timestamp**: Thời điểm khởi tạo / hoàn tất (`YYYY-MM-DD HH:mm (+07:00)`)
- **Status**: `IN_PROGRESS` (ghi ở Bước 4 trước khi sửa code) → `DONE` (cập nhật ở Bước 5 sau khi verify thành công) hoặc `ROLLED_BACK`
- **Baseline Commit**: Mã commit git tại thời điểm bắt đầu
- **Request**: Tóm tắt yêu cầu của người dùng
- **Design Decisions**: Các quyết định kiến trúc/thiết kế đã chốt qua Grill-Me
- **Planned / Changed Files**: Danh sách file dự kiến và thực tế thay đổi (`[NEW]`, `[MODIFY]`, `[DELETE]`)
- **Summary of Changes**: Tóm tắt nội dung thực hiện (cập nhật khi `DONE`)
- **Verification**: Lệnh kiểm chứng và kết quả thực tế (cập nhật khi `DONE`)

---

## [LOG-TV2-001] Thí nghiệm index trên Kaggle: từ Phase 1, đề xuất và nghiệm thu bằng cùng bài đo (`T2.5`)

- **Timestamp:** 2026-12-13 01:40 (+07:00)
- **Status:** `DONE`
- **Baseline Commit:** `a9eba5c` (nhánh `feat/tv2-index-experiment`)
- **Migrated From:** `LOG-024` (PR #57, commit `c2a0cfb`) — di dời sang `docs/logs/tv2/` khi đóng băng log tổng ở mốc `LOG-023`.
- **Request:** Nhóm yêu cầu làm lại thí nghiệm index theo ba bước: đo Phase 1 để chứng minh vấn đề, đề xuất index kèm lý do, nghiệm thu bằng đúng bài đo đó. Lưu ở `kaggle/index/`.
- **Design Decisions:**
  - Dùng schema Phase 1 thật (`be5eb8a`), giữ index MySQL tự tạo cho khóa ngoại; bài đo cũ (`MenuQueryExplainTest`) tắt index trên schema Phase 2 nên mất cả index này, so sánh chưa công bằng.
  - Câu SQL giống câu app Phase 1 sinh ra (giá trị điền thẳng, giá trị trạng thái đúng enum). Nghiệm thu bằng file nâng cấp thật `02_p2_menu_query_indexes.sql` trên cùng database, chạy lại y hệt bài đo và so kết quả trả về.
  - MySQL 8.4 bản chính thức, ghim phiên bản; ba cỡ 10.000 / 100.000 / 1.000.000 đơn; dữ liệu riêng, không đụng `seed.sql`; ngưỡng đặt trước trong `run_index.py`.
- **Planned / Changed Files:** `[NEW]` `kaggle/index/{README.md,index_experiment.ipynb,run_index.py,data.sql,setup_mysql.sh}`, `kaggle/index/results/` (sau khi chạy); `[MODIFY]` `docs/phase2-explain.md` (ghi chú trỏ sang kết quả mới), `docs/logs/{changelog,codebase-log,workload-checklist}.md`. Không sửa mã sản phẩm.
- **Summary of Changes:** Thêm thí nghiệm ở `kaggle/index/` và kết quả hai lượt ở `results/run1`, `results/run2`. Ở 1.000.000 đơn: hàng đợi nhân viên 2.000.006 → 408 dòng đọc (khoảng 2–3 giây → 4 ms), lọc đơn chờ tại bàn 2.000.006 → 51 dòng. Lọc đơn đã hoàn tất không đạt (thời gian tăng khoảng gấp đôi). Ghi 2.000 đơn chậm hơn khoảng 3 lần, index phụ của `orders` 51 → 92 MB. Đề xuất giữ hai index đơn hàng, có thể bỏ hai index thực đơn (chưa xóa).
- **Verification:** Hai lượt Kaggle CPU độc lập (commit `950fa21` và `a59b4c3`, khác nhau chỉ ở notebook): 144 giá trị đếm giống nhau, kết quả trả về trước/sau giống nhau ở mọi cỡ, kết luận trùng nhau; thời gian lệch tới khoảng 50% ở các câu quét cả bảng. Không chạy lại `./mvnw test` vì không sửa mã sản phẩm.
