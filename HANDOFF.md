# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`; stable release vẫn v1.7.3 / code14, tag/APK gốc không đổi.
- Nhánh hiện tại: `ui/player-controls-tv-vod`, tách từ main.
- Mã nguồn nhánh: **v1.7.6 / versionCode 18**; chưa build, test thiết bị hoặc phát hành.
- Player VOD: timeline, nhóm transport bên trái; icon tập/nguồn/cài đặt bên phải, có divider dọc.
- Player TV: chỉ Play/Pause và icon danh sách kênh; UP khi ẩn mở danh sách kênh.
- VOD: UP khi ẩn mở danh sách tập khi có nhiều tập.
- Danh sách kênh đã chuyển thành lưới hai cột, nhãn chữ tối đa bốn ký tự; focus/active state vẫn được giữ.
- Giữ nguyên Media3 playback, watchdog/retry M3U, diagnostics, backup/restore và Recovery Importer.
- Chưa chạy Gradle build, unit tests, emulator hoặc Android TV thực tế.
- Không chạy GitHub Actions để verify; chưa chạy release workflow.
- Cần kiểm tra: bố cục thực tế trên TV, thứ tự focus D-pad, timeline VOD, ẩn timeline ở TV, mở/đóng danh sách bằng UP/Back, đổi kênh/tập/nguồn.
- README đã cập nhật; giới hạn dưới 100 dòng. HANDOFF giới hạn dưới 80 dòng.
