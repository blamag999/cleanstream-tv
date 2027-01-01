# Quầy Phim

Quầy Phim là dự án gồm ứng dụng Android TV và Stremio addon, dùng cấu hình nguồn nội dung tập trung trong `sources.json`.

> **Trạng thái hiện tại:** nhánh sửa lỗi `fix/sidebar-settings-home-version`, Android TV **v1.7.7** (versionCode `18`). Nhánh này lấy giao diện v1.6.0 làm baseline phục hồi, giữ cập nhật điều khiển D-pad của player và bổ sung danh sách kênh IPTV trong Player, tự khôi phục luồng M3U khi phát đứng và nhật ký lỗi gắn với phiên bản ứng dụng. Chưa build hoặc kiểm thử APK; cần xác minh trên Android TV trước khi phát hành.

## Thành phần dự án

| Thư mục / tệp | Chức năng |
|---|---|
| `android-tv/` | Ứng dụng Android TV; player sử dụng AndroidX Media3/ExoPlayer. |
| `stremio-addon/` | Mã nguồn Stremio addon, script kiểm thử và cấu hình triển khai Cloudflare Workers bằng Wrangler. |
| `sources.json` | Danh sách và cấu hình nguồn nội dung dùng chung: loại nguồn, URL catalog/search/detail, ánh xạ dữ liệu và thiết lập lọc quảng cáo HLS. |
| `TV_UI_V16_RESTORE.md` | Baseline giao diện v1.6 và yêu cầu/kiểm thử player. |

## Nguồn nội dung

`sources.json` khai báo các nguồn nội dung theo định dạng M3U và JSON API. Cấu hình hỗ trợ phân loại nội dung, ánh xạ trường dữ liệu, URL dự phòng ở những nguồn đã khai báo và thiết lập lọc quảng cáo HLS.

Nguồn bên ngoài có thể thay đổi API, đường dẫn hoặc chính sách truy cập. Việc có cấu hình trong repository không bảo đảm nguồn luôn trực tuyến hoặc mọi nội dung đều phát được. Chỉ cấu hình và sử dụng nguồn mà bạn có quyền truy cập.

## Android TV — v1.7.7

- Baseline giao diện phục hồi từ tag `v1.6.0`; các thay đổi giao diện được giới hạn theo tài liệu `TV_UI_V16_RESTORE.md`.
- Phiên bản ứng dụng (ví dụ `v1.7.5`) hiển thị ngay trên thanh tiêu đề màn hình chính; trong Cài đặt vẫn có mục **Phiên bản đang dùng** để xem thêm `versionCode`.
- UP/DOWN điều hướng trong thanh bên; từ mục đầu tiên có thể nhấn UP để vào **Cài đặt**, và từ Cài đặt nhấn DOWN để quay lại danh mục đầu tiên. LEFT/RIGHT vẫn chuyển vùng focus.
- Với luồng M3U/TV: watchdog kiểm tra tiến trình phát, tự thử khôi phục tối đa 3 lần khi phát đứng hoặc buffering kéo dài; nếu thất bại hiển thị lỗi để người dùng chọn thao tác tiếp.
- Nhật ký lỗi phát video lưu cục bộ tối đa 200 mục, xem/xóa trong Cài đặt. Mỗi mục ghi versionName/versionCode của bản app tại thời điểm lỗi; không lưu URL luồng hoặc thông tin xác thực.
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
2. Chọn nhánh `main`.
3. Chọn **Run workflow**, nhập phiên bản `1.7.4`.
4. Workflow build APK, sau đó kiểm tra package `com.cleanyourtv.stream`, `versionName` và SHA-256 của chứng thư ký đã cấu hình.
5. Nếu toàn bộ bước thành công và tag chưa tồn tại, workflow tạo GitHub Release `v1.7.4` và đính kèm APK.

Tên APK phát hành:

```text
QuayPhim-TV-v1.7.4.apk
```

Workflow cũng lưu một artifact Actions tên `QuayPhim-TV-v1.7.4` trong 30 ngày. Nếu tag phiên bản đã tồn tại, workflow sẽ dừng để tránh ghi đè release cũ. Việc tăng `versionName`, `versionCode` và cập nhật điều kiện kiểm tra phiên bản trong workflow phải được thực hiện đồng bộ trước lần phát hành tiếp theo.

Nhánh PR này đã nâng mã nguồn lên v1.7.5 / versionCode 16, nhưng workflow hiện vẫn khóa ở v1.7.4 / versionCode 15. Vì vậy **không chạy workflow phát hành cho đến khi có yêu cầu phát hành riêng và cập nhật đồng bộ các điều kiện phiên bản**. Không có release mới chỉ vì cập nhật README hoặc push code.


## Kế hoạch bản kế tiếp — sao lưu và rollback

- Phạm vi sao lưu: cài đặt, lịch sử/danh sách đang xem, tiến độ xem và mốc bỏ qua QC; không sao lưu nguồn phim/IPTV do tải online.
- Trước khi gỡ ứng dụng để cài APK cũ, phải xuất và xác minh dữ liệu trong thư mục dùng chung; không gỡ nếu backup lỗi.
- Giữ 2 APK dự phòng gần nhất, hỗ trợ ghim một bản ổn định; rollback cài lại APK gốc sau uninstall nên không cần nâng versionCode giả.
- Đây là phạm vi đã thống nhất, chưa được triển khai/kiểm thử đầy đủ. Không phát hành cho đến khi hoàn tất backup/restore, kiểm tra tương thích dữ liệu và kiểm thử trên Android TV.
