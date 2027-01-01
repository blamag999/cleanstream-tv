# Quầy Phim

Ứng dụng Android TV xem phim và truyền hình trực tuyến, dùng danh mục nguồn tập trung trong `sources.json`. Repository cũng chứa Stremio addon.

## Bản phát hành
- Stable mới nhất: **v1.7.3**, versionCode **14**; tag và APK gốc được giữ nguyên.
- Bản chuẩn bị phát hành trên nhánh sửa workflow: **v1.7.4**, versionCode **16**.
- v1.7.4 gồm Recovery importer đã tích hợp; chưa phát hành cho đến khi build, kiểm tra và được yêu cầu phát hành.

## Android TV
- Duyệt danh mục phim/TV, tìm kiếm, lịch sử xem và tiếp tục phát.
- Player Media3/ExoPlayer hỗ trợ phim, tập phim, nhiều luồng và điều khiển D-pad.
- Nguồn nội dung được cấu hình trong `sources.json`, gồm M3U và JSON API.
- Mục Recovery trong Cài đặt cho phép chọn backup JSON, kiểm tra package/schema và phục hồi cài đặt, lịch sử xem cùng nhật ký phát lại.
- Quá trình phục hồi thay thế dữ liệu cài đặt/lịch sử hiện tại; đóng và mở lại ứng dụng sau khi hoàn tất.

## Cài đặt và cập nhật
- v1.7.4 dùng cùng applicationId; versionCode 16 cao hơn bản main trước đó (15) để hỗ trợ OTA.
- APK phải được ký bằng đúng signing identity của bản phát hành chính thức; APK debug không tương thích cập nhật chính thức.

## Quy tắc phiên bản
- Bản kế tiếp: **v1.7.4**. Sau khi phát hành thành công, các bản chức năng/sửa lỗi tiếp theo lần lượt là **v1.7.5**, **v1.7.6**...
- Không dùng hậu tố bốn phần như `1.7.3.1` cho phiên bản phát hành.
- Chỉ merge/đồng bộ nhánh mà không thay đổi chức năng thì không tăng versionName hoặc versionCode.

## Quy tắc repository
- README dưới 100 dòng; HANDOFF.md tối đa 80 dòng và được ghi đè sau mỗi lượt làm việc.
- Không dùng GitHub Actions để verify. Workflow chỉ được chạy để phát hành khi được yêu cầu rõ ràng.
- Không merge, phát hành hoặc thay tag nếu chưa được duyệt.
