# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`; stable v1.7.3 / code14, tag/APK gốc giữ nguyên.
- Nhánh làm việc: `remove/backup-restore`, tách từ main v1.7.6 / code18.
- Phiên bản chức năng kế tiếp: **v1.7.7 / code19**.
- Đã bỏ mục Sao lưu/Phục hồi và Recovery Importer khỏi Settings.
- Đã bỏ BackupManager, luồng chọn thư mục SAF, sao lưu dữ liệu, quản lý APK dự phòng và rollback dựa trên thư mục.
- OTA không còn bắt buộc chọn thư mục và không còn lưu APK hiện tại ra thư mục ngoài; vẫn tải vào cache riêng và xác minh chữ ký/package/version trước khi cài.
- Player VOD/TV, lịch sử xem, nguồn, watchdog M3U và nhật ký lỗi được giữ nguyên.
- Chưa chạy Gradle build, unit tests, emulator hoặc Android TV thực tế.
- Không chạy GitHub Actions để verify; chưa chạy release workflow.
- Cần build local và kiểm tra: mở Settings, OTA, phát VOD/TV, D-pad/focus, lịch sử xem.
