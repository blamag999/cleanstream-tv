# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`; stable v1.7.3 / code14, tag/APK gốc giữ nguyên.
- Nhánh làm việc: `ui/live-channel-logo-grid`, PR #10.
- Phiên bản chức năng kế tiếp: **v1.7.10 / code22**.
- Danh sách TV/IPTV hiển thị logo và tên đầy đủ bên dưới, bố cục ba kênh mỗi hàng; logo FIT_CENTER.
- Panel danh sách dùng nền xanh bán trong suốt, gradient và viền sáng kiểu kính mờ; đây là hiệu ứng giả lập, chưa blur video thực.
- Focus D-pad theo hàng/cột, ưu tiên kênh đang phát.
- Nút Play/Pause và Danh sách kênh trên TV player được gom thành một cụm canh giữa.
- Player tự ẩn thanh điều khiển sau **5 giây** (app/src/main/res/layout/activity_player.xml).
- Khi thanh điều khiển đang hiện, nhấn Back chỉ ẩn thanh và đưa focus về player; không tính là lần xác nhận thoát.
- Khi thanh đã ẩn, vẫn giữ cơ chế nhấn Back hai lần trong 2 giây để thoát kênh/phim.
- Khi panel danh sách kênh mở, Back chỉ đóng panel.
- Đã tăng versionName/versionCode lên 1.7.10 / 22 cho thay đổi hành vi điều khiển.
- README đã cập nhật; stable v1.7.3 và tag/APK không thay đổi.
- Chưa chạy Gradle build, unit tests, emulator hoặc Android TV thực tế.
- Không chạy GitHub Actions để verify; chưa tạo release/merge.
- Bước tiếp theo: build local và thử Back với thanh điều khiển hiện/ẩn, panel danh sách kênh mở, và xác nhận thoát hai lần.
