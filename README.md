# Quầy Phim

Ứng dụng Android TV xem phim và truyền hình trực tuyến, dùng danh mục nguồn tập trung trong `sources.json`. Repository cũng chứa Stremio addon.

## Bản phát hành
- Stable mới nhất: **v1.7.3**, versionCode **14**; tag và APK gốc không thay đổi.
- Mã nguồn kế tiếp: **v1.7.7**, versionCode **19**; chưa build hoặc phát hành.

## Android TV
- Duyệt danh mục phim/TV, tìm kiếm, lịch sử xem và tiếp tục phát.
- Player Media3/ExoPlayer hỗ trợ phim, tập phim, nhiều luồng và điều khiển D-pad.
- VOD: timeline và nhóm điều khiển phát bên trái; icon Chọn tập, Chọn nguồn phát và Cài đặt bên phải.
- TV/IPTV: chỉ hiển thị Play/Pause và danh sách kênh; nhấn UP khi player ẩn mở thẳng danh sách kênh.
- VOD: nhấn UP khi player ẩn mở thẳng danh sách tập nếu nội dung có nhiều tập.
- Danh sách kênh dạng hai cột, nhãn chữ viết tắt tối đa bốn ký tự.
- Watchdog theo dõi luồng M3U, tự thử phục hồi và ghi nhật ký lỗi.
- Đã loại bỏ sao lưu/phục hồi dữ liệu, quản lý APK dự phòng và Recovery Importer.
- Cập nhật OTA tải APK vào bộ nhớ cache riêng, xác minh package/version/chữ ký trước khi cài; không yêu cầu chọn thư mục.

## Phát triển và phát hành
- Build và kiểm tra local trước khi xác nhận chất lượng.
- Không dùng GitHub Actions để verify/test; workflow chỉ dùng để build/release khi người dùng yêu cầu.
- Bản chức năng tiếp theo tự tăng versionName/versionCode; sửa lỗi không tự tăng; merge/sync thuần túy không tăng.
- README dưới 100 dòng; HANDOFF tối đa 80 dòng.
