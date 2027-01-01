# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`.
- Nhánh làm việc: `ui/pro-player-selection-icons-versioning`; PR #11 vẫn mở, chưa merge.
- Stable: v1.7.7 / versionCode 19.
- Icon Chọn tập/Danh sách kênh: `ic_select_content`; icon Nguồn phát: `ic_select_source`.
- IPTV drawer focus kênh đang phát; sidebar và lưới nội dung nhớ focus độc lập.
- Watchdog IPTV: lần tải đầu chờ 60 giây.
- Sau mỗi lần tự khôi phục, luồng có tối đa 30 giây để buffer lại; không áp dụng ngưỡng 5 giây trong khoảng chờ này.
- Chỉ kiểm tra đứng hình sau khi player đã phát ổn định 30 giây; sau đó đứng hình quá 5 giây mới kích hoạt phục hồi.
- Mỗi lần phục hồi chờ 10 giây; tối đa 3 lần tự động.
- Lỗi mạng/timeout: thử prepare lại URL hiện tại trước, không tải lại M3U ngay.
- Lỗi HTTP hoặc watchdog phát hiện luồng đứng/buffering: làm mới M3U để tìm URL mới; nếu refresh lỗi thì dùng URL cũ.
- HLS `BehindLiveWindowException`: seek về vị trí live mặc định rồi prepare lại, không thay URL.
- Grace period 30 giây được giữ qua READY để bao phủ cả trường hợp vừa phát đã rebuffer; hết thời hạn hoặc đổi kênh mới reset. Đổi kênh cũng reset bộ đếm watchdog.
- Gradle mặc định stable v1.7.7/code19; workflow tự tính version kế tiếp từ release mới nhất.
- Không chạy GitHub Actions để verify/test; workflow chỉ chạy khi người dùng yêu cầu.
- Chưa chạy Gradle build, unit tests, emulator hoặc Android TV thực tế.
- Bước tiếp theo: review diff và build local; chỉ merge khi người dùng duyệt.
