# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`; stable: v1.7.3 / code14 (tag/APK gốc giữ nguyên).
- Nhánh tích hợp: `integrate/iptv-backup-v1.7.5`, tạo từ main sau PR #6.
- Mục tiêu mã nguồn: v1.7.5 / code17; chưa build, chưa test thiết bị, chưa phát hành.
- Giữ RecoveryActivity + manifest + workflow release đã sửa trên main.
- Tích hợp từ PR #4: IPTV channel drawer/cache, watchdog/retry + playlist refresh, playback diagnostics, SAF backup/restore, APK archive/pinning/rollback.
- MainActivity đã ghép mục Recovery importer cùng các menu nhật ký và backup.
- Workflow giữ nguyên logic semver 3 phần và đối chiếu versionName/versionCode từ Gradle; không chạy Actions để verify.
- Cần local Gradle build, kiểm tra APK/signature và test Android TV trước phát hành.
- Test trọng tâm: M3U drawer/D-pad, watchdog 5s stall và 30s buffering, retry khi đổi kênh/pause, backup/restore, OTA archive, pin/retention và rollback.
- Không chạy release workflow hoặc tạo release/tag.
- Sau khi PR được review/merge, báo người dùng chạy build APK theo quy trình thủ công.
