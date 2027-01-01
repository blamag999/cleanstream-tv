# Quầy Phim

Ứng dụng Android TV xem phim và truyền hình trực tuyến, dùng danh mục nguồn nội dung tập trung trong `sources.json`. Repository cũng chứa Stremio addon.

## Thành phần
- `android-tv/`: ứng dụng Android TV với AndroidX Media3/ExoPlayer.
- `stremio-addon/`: Stremio addon và cấu hình Cloudflare Workers.
- `sources.json`: cấu hình nguồn catalog, tìm kiếm, chi tiết và M3U.
- `TV_UI_V16_RESTORE.md`: yêu cầu giao diện, player và kiểm thử.
- `HANDOFF.md`: trạng thái bàn giao gần nhất (tối đa 80 dòng).

## Android TV
**Stable mới nhất:** v1.7.3 (versionCode 14).  
**Đang phát triển:** v1.7.4 (versionCode 15), chưa phát hành.

- Duyệt danh mục phim/TV, tìm kiếm, lịch sử xem và tiếp tục phát.
- Player hỗ trợ phim, tập phim, nhiều luồng và điều khiển D-pad.
- IPTV M3U có drawer danh sách kênh trong player; video tiếp tục phát phía sau drawer.
- Watchdog kiểm tra mỗi 2 giây; phát hiện vị trí phát không tiến triển sau 5 giây (P001). Buffering liên tục có ngưỡng riêng 30 giây (P002).
- Trước retry, tải lại playlist M3U để lấy URL mới của kênh; tối đa 3 lần thử.
- Nhật ký lỗi phát lưu tối đa 200 mục, kèm versionName/versionCode; không lưu URL luồng hoặc thông tin xác thực.
- v1.7.4 bổ sung backup/restore cài đặt, lịch sử xem, tiến độ, nhật ký; lưu APK dự phòng và hướng dẫn rollback.

## Rollback
- Backup JSON lưu trong thư mục dùng chung do người dùng chọn qua Storage Access Framework.
- APK gốc v1.7.3 được giữ nguyên tại GitHub Release.
- Nhánh riêng `recovery/v1.7.3-importer` đã có mã nguồn trình nhập backup tương thích v1.7.3/14; APK chưa build/test và cần đúng signing identity chính thức.
- Sau uninstall, Android thu hồi quyền SAF; cần cấp lại quyền thư mục trước khi restore.

## Phát triển và phát hành
- Build/test local trước khi xác nhận chất lượng.
- Không dùng GitHub Actions để verify/test; workflow chỉ dùng để phát hành khi được yêu cầu rõ ràng.
- Không tự merge, phát hành hoặc cập nhật stable tag.
- Thay đổi chức năng/lỗi phải tăng versionName và versionCode; merge/sync thuần túy không tăng version.

## Stremio addon
Từ `stremio-addon/`: chạy `npm install`, `npm test`; dùng `npm run dev` để chạy local. Chỉ chạy `npm run deploy` khi chủ động yêu cầu triển khai.
