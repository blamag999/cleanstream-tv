# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`; stable release vẫn v1.7.3 / code14, tag/APK gốc không đổi.
- PR #7 đã merge vào main: `bb7276de83194a859c8e3309889a8664e9222a0a`.
- Mã nguồn main chuẩn bị build chức năng: **v1.7.5 / versionCode 17**; chưa build/test/release.
- Tích hợp IPTV M3U channel drawer/cache; watchdog/retry và refresh playlist; playback diagnostics.
- Tích hợp SAF backup/restore, lưu APK trước OTA, retention/pinning và hướng dẫn rollback thủ công.
- Giữ RecoveryActivity + đăng ký manifest từ main; giữ workflow release đã sửa ở PR #6.
- PR #4 cũ đã đóng vì được thay thế bởi PR #7.
- Không chạy GitHub Actions để verify; chưa chạy release workflow.
- Chưa có local Gradle build, APK signature verification hoặc test Android TV.
- Người dùng có thể chạy build APK kế tiếp theo workflow thủ công với version **1.7.5**.
- Test cần tập trung: M3U drawer/D-pad, watchdog 5s stall và 30s buffering, retry khi pause/đổi kênh, backup/restore, APK archive/pinning/rollback.
