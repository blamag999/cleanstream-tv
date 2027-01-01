# Quầy Phim

Ứng dụng Android TV xem phim và truyền hình trực tuyến, dùng danh mục nguồn tập trung trong `sources.json`. Repository cũng chứa Stremio addon.

## Bản phát hành
- Stable mới nhất: **v1.7.3**, versionCode **14**.
- Bản hiện tại trên main: **v1.7.3.1**, versionCode **15**; bổ sung nhập dữ liệu backup để phục hồi sau khi cài lại ứng dụng.
- Không thay thế tag hoặc APK release gốc v1.7.3.

## Android TV
- Duyệt danh mục phim/TV, tìm kiếm, lịch sử xem và tiếp tục phát.
- Player Media3/ExoPlayer hỗ trợ phim, tập phim, nhiều luồng và điều khiển D-pad.
- Nguồn nội dung được cấu hình trong `sources.json`, gồm M3U và JSON API.
- Mục Recovery trong Cài đặt cho phép chọn backup JSON, kiểm tra package/schema và phục hồi cài đặt, lịch sử xem cùng nhật ký phát lại.
- Quá trình phục hồi thay thế dữ liệu cài đặt/lịch sử hiện tại; đóng và mở lại ứng dụng sau khi hoàn tất.

## Cài đặt và cập nhật
- v1.7.3.1 dùng cùng applicationId và versionCode tăng từ 14 lên 15 để hỗ trợ cập nhật OTA từ v1.7.3.
- APK phải được ký bằng đúng signing identity của bản phát hành chính thức; APK debug không tương thích cập nhật chính thức.

## Quy tắc phiên bản
- Bản chức năng kế tiếp được xác định là **v1.7.4**; versionCode phải tăng đơn điệu từ 15 (dự kiến 16, cần đối chiếu lịch sử trước khi chốt).
- Sau khi phát hành thành công v1.7.4, mỗi lần có thay đổi chức năng hoặc sửa lỗi cần phát hành sẽ tăng patch lần lượt: **v1.7.5**, **v1.7.6**...
- Không dùng hậu tố bốn phần như `1.7.3.1` cho các phiên bản phát hành tiếp theo.
- Chỉ merge/đồng bộ nhánh mà không thay đổi chức năng thì không tăng versionName hoặc versionCode.

## Quy tắc repository
- README dưới 100 dòng; HANDOFF.md tối đa 80 dòng và được ghi đè sau mỗi lượt làm việc.
- Không dùng GitHub Actions để verify. Chỉ dùng workflow phát hành khi được yêu cầu rõ ràng.
- Không merge, phát hành hoặc thay tag nếu chưa được duyệt.
