# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`.
- Nhánh làm việc: `ui/pro-player-selection-icons-versioning`; chưa merge, chưa tạo release.
- Stable đã phát hành: v1.7.7 / versionCode 19.
- Chọn tập và Danh sách kênh dùng icon vector riêng `ic_select_content` (khung phim + danh sách).
- Nguồn phát dùng icon vector `ic_select_source` (màn hình + sơ đồ kết nối).
- PlayerActivity mở danh sách IPTV và focus kênh đang phát; nếu không tìm thấy thì focus kênh đầu.
- MainActivity lưu vị trí focus sidebar và vị trí focus phim riêng biệt; lần đầu đi sang lưới focus item đầu tiên, các lần sau khôi phục item trước đó.
- Khi rời lưới sang sidebar, focus trở lại đúng mục sidebar gần nhất thay vì chọn mục theo khoảng cách hình học.
- IPTV watchdog: lần tải đầu chờ 60 giây; sau READY, buffering liên tục hoặc vị trí phát đứng quá 5 giây mới khôi phục; mỗi lần retry chờ cố định 10 giây (tối đa 3 lần).
- Reset cờ READY khi đổi kênh để áp dụng lại thời gian chờ tải đầu.
- Gradle lấy RELEASE_VERSION và RELEASE_VERSION_CODE từ environment; mặc định local là stable v1.7.7/code19.
- Workflow tự tính bản kế tiếp từ tag và APK release mới nhất; không sửa file Gradle trong runner.
- Không commit version tăng trước; tránh code/name xung đột với stable.
- Workflow chưa chạy; không build/test qua Actions.
- Chưa chạy Gradle build, unit tests, emulator hoặc Android TV thực tế.
- README đã cập nhật trạng thái stable và hành vi focus mới.
- Bước tiếp theo: review diff, build local; chỉ chạy workflow khi người dùng yêu cầu.
