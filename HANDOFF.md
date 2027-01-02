# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`.
- Stable: v1.7.7 / versionCode 19; chưa có release mới.
- PR #12 (sửa Gradle release version DSL) vẫn là thay đổi riêng, chưa merge.
- Nhánh hiện tại: `ui/five-posters-two-visible-rows`.
- Thay đổi: lưới phim và kết quả tìm kiếm đặt 5 poster mỗi hàng.
- Điều hướng UP/DOWN được ưu tiên theo vị trí cùng cột ở hàng kế tiếp/trước đó, thay vì để focus search chọn theo hình học.
- Chiều cao poster phim được giới hạn theo chiều cao viewport dự kiến để cân đối và hướng tới hiển thị 2 hàng.
- Lưới TV/IPTV giữ số cột thích ứng riêng; lịch sử xem không đổi.
- Đã cập nhật kiểm thử đơn vị cho số cột và chiều cao poster.
- Chưa chạy Gradle build hoặc unit tests; chưa kiểm tra trực tiếp trên Android TV.
- Không chạy GitHub Actions để verify/test; workflow chỉ chạy khi người dùng yêu cầu.
- Chưa merge, chưa tạo release và không thay đổi versionName/versionCode.
- Bước tiếp theo: review diff, chạy build/test local nếu môi trường cho phép, rồi chờ người dùng duyệt trước khi merge.
