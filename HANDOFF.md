# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`.
- Stable: v1.7.7 / versionCode 19; chưa có release mới.
- PR #12 (sửa Gradle release version DSL) vẫn là thay đổi riêng, chưa merge.
- Nhánh làm việc: `ui/five-posters-two-visible-rows`; PR #13 vẫn mở, chưa merge.
- Lưới phim và kết quả tìm kiếm: 5 poster/hàng; chiều cao poster hướng tới 2 hàng hiển thị.
- D-pad UP/DOWN trong lưới phim ưu tiên poster cùng cột ở hàng liền kề.
- Danh sách tập chuyển sang lưới 6–8 cột theo chiều rộng, cuộn dọc; focus tại tập hiện tại/tập xem tiếp.
- Có ô nhập số tập để nhảy nhanh; chọn tập vẫn gọi luồng phát hiện có.
- Lưới TV/IPTV và lịch sử xem không đổi.
- Chưa chạy Gradle build hoặc unit tests; chưa kiểm tra trực tiếp trên Android TV.
- Không chạy GitHub Actions để verify/test; workflow chỉ chạy khi người dùng yêu cầu.
- Chưa merge, chưa tạo release và không thay đổi versionName/versionCode.
- Bước tiếp theo: build/test local, kiểm tra D-pad trên Android TV; chờ người dùng duyệt trước khi merge.
