# Quầy Phim

Quầy Phim là dự án gồm ứng dụng Android TV và Stremio addon, dùng cấu hình nguồn nội dung tập trung trong `sources.json`.

> **Trạng thái hiện tại:** nhánh `restore-v1.6-ui-fix`, Android TV **v1.7.2** (versionCode `12`). Nhánh này lấy giao diện v1.6.0 làm baseline phục hồi và giữ các cập nhật điều khiển D-pad của player ở v1.7.2. APK của commit hiện tại chưa được xác nhận build thành công và kiểm thử hoàn chỉnh trên thiết bị sau các thay đổi mới nhất.

## Thành phần dự án

| Thư mục / tệp | Chức năng |
|---|---|
| `android-tv/` | Ứng dụng Android TV; player sử dụng AndroidX Media3/ExoPlayer. |
| `stremio-addon/` | Mã nguồn Stremio addon, script kiểm thử và cấu hình triển khai Cloudflare Workers bằng Wrangler. |
| `sources.json` | Danh sách và cấu hình nguồn nội dung dùng chung: loại nguồn, URL catalog/search/detail, ánh xạ dữ liệu và thiết lập lọc quảng cáo HLS. |
| `TV_UI_V16_RESTORE.md` | Baseline giao diện v1.6, yêu cầu UI và quy tắc/kiểm thử D-pad v1.7.2. |

## Nguồn nội dung

`sources.json` hiện khai báo các nguồn M3U và JSON API, gồm các nhóm KKPhim, NguonC và Phim4K. Cấu hình hỗ trợ phân loại nội dung, ánh xạ trường dữ liệu, URL dự phòng ở những nguồn đã khai báo và thiết lập lọc quảng cáo HLS.

Nguồn bên ngoài có thể thay đổi API, đường dẫn hoặc chính sách truy cập. Việc có cấu hình trong repository không bảo đảm nguồn luôn trực tuyến hoặc mọi nội dung đều phát được. Chỉ cấu hình và sử dụng nguồn mà bạn có quyền truy cập.

## Android TV — v1.7.2

- Baseline giao diện phục hồi từ tag `v1.6.0`; các thay đổi giao diện được giới hạn theo tài liệu `TV_UI_V16_RESTORE.md`.
- Khi thanh điều khiển player đang ẩn: LEFT/RIGHT tua lùi/tiến 10 giây; OK/ENTER phát hoặc tạm dừng; UP/DOWN hiện thanh điều khiển và chuyển focus.
- Khi thanh điều khiển đang hiện, D-pad được chuyển cho cơ chế focus của Media3.
- Có nút **Chọn tập** khi nội dung có nhiều tập và **Chọn nguồn** khi tập đang chọn có nhiều luồng.
- Thanh điều khiển tự ẩn theo timeout hiện tại 5 giây.

Đây là mô tả hành vi đã được cập nhật trong mã nguồn; cần kiểm thử thực tế trên Android TV/emulator để xác nhận điều hướng focus, phát nội dung và tương thích thiết bị.

### Kiểm thử local

Từ thư mục repository:

```bash
cd android-tv
./gradlew :app:testReleaseUnitTest
```

Trên Windows:

```bat
cd android-tv
gradlew.bat :app:testReleaseUnitTest
```

Build APK release local:

```bash
./gradlew :app:assembleRelease
```

Build local không thay thế bước xác minh APK đã ký bằng chứng thư phát hành của dự án. Không coi APK local là bản phát hành chính thức nếu chưa kiểm tra package, version và chữ ký.

## Stremio addon

Từ thư mục addon:

```bash
cd stremio-addon
npm install
npm test
```

Chạy môi trường phát triển hoặc triển khai Cloudflare Workers bằng Wrangler:

```bash
npm run dev
npm run deploy
```

Lệnh deploy thực hiện triển khai lên tài khoản Cloudflare đang được cấu hình trong môi trường; không chạy nếu chưa chủ động thiết lập và muốn triển khai.

## Phát hành Android TV

Quy trình phát hành hiện tại là **thủ công**, không tự chạy khi push commit.

1. Mở [GitHub Actions — Build Android TV APK](https://github.com/blamag999/cleanstream-tv/actions/workflows/android-tv-release.yml).
2. Chọn nhánh `restore-v1.6-ui-fix`.
3. Chọn **Run workflow**, nhập phiên bản `1.7.2`.
4. Workflow build APK, sau đó kiểm tra package `com.cleanyourtv.stream`, `versionName` và SHA-256 của chứng thư ký đã cấu hình.
5. Nếu toàn bộ bước thành công và tag chưa tồn tại, workflow tạo GitHub Release `v1.7.2` và đính kèm APK.

Tên APK phát hành:

```text
QuayPhim-TV-v1.7.2.apk
```

Workflow cũng lưu một artifact Actions tên `QuayPhim-TV-v1.7.2` trong 30 ngày. Nếu tag phiên bản đã tồn tại, workflow sẽ dừng để tránh ghi đè release cũ. Việc tăng `versionName`, `versionCode` và cập nhật điều kiện kiểm tra phiên bản trong workflow phải được thực hiện đồng bộ trước lần phát hành tiếp theo.

**Không có release mới chỉ vì cập nhật README hoặc push code.** Chỉ phát hành khi chủ động chạy workflow thủ công.
