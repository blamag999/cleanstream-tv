# Quầy Phim

Ứng dụng Android TV và addon Stremio. Cấu hình nội dung nằm trong [sources.json](sources.json).

## Kiểm thử local

- Android TV trong `android-tv/` chạy `./gradlew :app:testReleaseUnitTest`.
- Stremio trong `stremio-addon/` chạy `npm test`.

## Phát hành Android TV

Tăng `versionName` và `versionCode`. Khi có yêu cầu phát hành, chạy thủ công workflow **Build Android TV release** trên nhánh phát hành tương ứng và nhập `versionName`. Với bản kiểm tra giao diện phục hồi, chọn nhánh `restore-v1.6-ui-fix` và phiên bản `1.7.1`. Workflow build APK đã ký và đính kèm `QuayPhim-TV.apk` vào Release `vX.Y.Z`. Test chỉ chạy ở máy local.

Trên TV, mở **Cài đặt → Kiểm tra cập nhật ứng dụng**.
