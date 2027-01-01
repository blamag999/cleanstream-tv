# Quầy Phim

Ứng dụng Android TV xem phim và truyền hình trực tuyến, dùng danh mục nguồn tập trung trong `sources.json`. Repository cũng chứa Stremio addon.

## Bản phát hành
- Stable mới nhất: **v1.7.3**, versionCode **14**.
- Nhánh này tạo mã nguồn cho APK recovery v1.7.3, không thay đổi tag hoặc APK release gốc.
- APK recovery giữ package, versionName và versionCode của v1.7.3; bổ sung trình nhập backup JSON được tạo từ v1.7.4.

## Android TV
- Duyệt danh mục phim/TV, tìm kiếm, lịch sử xem và tiếp tục phát.
- Player Media3/ExoPlayer hỗ trợ phim, tập phim, nhiều luồng và điều khiển D-pad.
- Nguồn nội dung được cấu hình trong `sources.json`, gồm M3U và JSON API.
- Recovery entry nằm trong Cài đặt, cho phép chọn backup JSON, kiểm tra package/schema và phục hồi cài đặt, lịch sử xem/tiến độ cùng nhật ký lỗi.
- Phục hồi thay thế cài đặt và lịch sử hiện tại. Sau khi hoàn tất, đóng và mở lại ứng dụng.

## Quy trình
- Cài APK recovery sau khi gỡ bản versionCode cao hơn; không thể cài đè downgrade.
- Dùng đúng APK ký bằng cùng signing identity của bản phát hành chính thức.
- Chưa xác minh build hoặc phục hồi trên thiết bị; không coi nhánh này là APK sẵn sàng sử dụng.
- Không thay thế hoặc xóa APK gốc v1.7.3 trên GitHub Release.

## Quy tắc repository
- README luôn dưới 100 dòng; HANDOFF.md tối đa 80 dòng và được ghi đè sau mỗi lượt làm việc.
- Thay đổi chức năng phải tăng versionName/versionCode, ngoại trừ nhánh recovery tương thích cố ý giữ nguyên 1.7.3/14.
- Không dùng GitHub Actions để verify. Không phát hành, merge hoặc thay tag nếu chưa được yêu cầu.
