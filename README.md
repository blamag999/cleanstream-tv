# Quầy Phim

Ứng dụng Android TV xem phim và truyền hình trực tuyến, sử dụng danh mục nguồn nội dung tập trung trong `sources.json`. Repository cũng chứa Stremio addon.

## Thành phần
- `android-tv/`: ứng dụng Android TV, player AndroidX Media3/ExoPlayer.
- `stremio-addon/`: Stremio addon và cấu hình triển khai Cloudflare Workers.
- `sources.json`: cấu hình nguồn catalog, tìm kiếm, chi tiết và M3U.
- `TV_UI_V16_RESTORE.md`: yêu cầu giao diện, player và kiểm thử Android TV.
- `HANDOFF.md`: hiện trạng bàn giao gần nhất (tối đa 80 dòng).

## Android TV

**Release ổn định mới nhất:** v1.7.3 (versionCode 14).  
**Bản đang phát triển:** v1.7.4 (versionCode 15), chưa phát hành.

Các chức năng chính:
- Duyệt danh mục phim/TV, tìm kiếm, lịch sử xem và tiếp tục phát.
- Player Media3 hỗ trợ phim, tập phim, nhiều luồng và điều khiển D-pad.
- IPTV M3U có drawer danh sách kênh ngay trong player; video tiếp tục chạy khi drawer mở.
- Tự phục hồi luồng M3U khi vị trí phát không tiến triển trong 5 giây; kiểm tra mỗi 2 giây, tối đa 3 lần thử. Buffering liên tục có ngưỡng riêng 30 giây. Trước retry, ứng dụng tải lại playlist để lấy URL mới của kênh.
- Nhật ký lỗi phát cục bộ tối đa 200 mục; không lưu URL luồng hoặc thông tin xác thực.
- v1.7.4 bổ sung sao lưu/phục hồi cài đặt, lịch sử xem, tiến độ và nhật ký; quản lý APK dự phòng và hướng dẫn rollback.
- APK recovery v1.7.3 có trình nhập backup đang được chuẩn bị để hỗ trợ phục hồi dữ liệu khi quay lại bản ổn định cũ.

## Sao lưu và rollback
- Backup JSON lưu trong thư mục dùng chung do người dùng chọn qua Android Storage Access Framework.
- Trước khi gỡ app để rollback, phải tạo và xác minh backup.
- APK dự phòng được lưu ngoài vùng dữ liệu ứng dụng; Android sẽ yêu cầu cấp lại quyền thư mục sau khi cài lại.
- APK gốc v1.7.3 cần được giữ nguyên; recovery APK cùng versionCode chỉ bổ sung khả năng nhập backup, không thay thế APK gốc.

## Phát triển và phát hành
- Thực hiện build/test local trước khi xác nhận chất lượng.
- Không dùng GitHub Actions để verify hoặc test.
- Workflow phát hành chỉ chạy khi người dùng yêu cầu rõ ràng; không tự phát hành, merge hoặc tạo stable release.
- Mỗi thay đổi chức năng/lỗi phải tăng versionName và versionCode. Chỉ merge hoặc đồng bộ mã nguồn thì không tăng version.

## Stremio addon
Từ `stremio-addon/`: chạy `npm install`, `npm test`; dùng `npm run dev` để chạy local. Chỉ chạy `npm run deploy` khi chủ động yêu cầu triển khai Cloudflare Workers.
