# Quầy Phim

Ứng dụng Android TV và addon Stremio. Cấu hình nội dung nằm trong [sources.json](sources.json).

## Kiến trúc Live TV + VOD

Thiết kế tách khu vực Live TV/VOD, mô hình nguồn IPTV cá nhân, failover và tiêu chí kiểm thử: [docs/live-tv-vod-architecture.md](docs/live-tv-vod-architecture.md).

## Kiểm thử local

- Android TV trong `android-tv/` chạy `./gradlew :app:testReleaseUnitTest`.
- Stremio trong `stremio-addon/` chạy `npm test`.

## Phát hành Android TV

Tăng `versionName` và `versionCode`. Khi có yêu cầu phát hành, chạy thủ công workflow **Build Android TV release** trên `main`, nhập `versionName`. Workflow build APK đã ký và đính kèm `QuayPhim-TV.apk` vào Release `vX.Y.Z`. Test chỉ chạy ở máy local.

Trên TV, mở **Cài đặt → Kiểm tra cập nhật ứng dụng**.
