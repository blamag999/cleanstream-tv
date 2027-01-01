# Quầy Phim

Quầy Phim là dự án gồm ứng dụng Android TV và Stremio addon, dùng cấu hình nguồn nội dung tập trung trong `sources.json`.

> **Trạng thái hiện tại:** nhánh sửa lỗi `fix/sidebar-settings-home-version`, Android TV **v1.7.4** (versionCode `15`). Nhánh này lấy giao diện v1.6.0 làm baseline phục hồi, giữ cập nhật điều khiển D-pad của player và bổ sung danh sách kênh IPTV trong Player, tự khôi phục luồng M3U khi phát đứng, nhật ký lỗi gắn với phiên bản và sao lưu/rollback; danh sách kênh IPTV được tích hợp ngay trong Player. Chưa build hoặc kiểm thử APK; cần xác minh trên Android TV trước khi phát hành.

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

## Android TV — v1.7.4

- Baseline giao diện phục hồi từ tag `v1.6.0`; các thay đổi giao diện được giới hạn theo tài liệu `TV_UI_V16_RESTORE.md`.
- Phiên bản ứng dụng (ví dụ `v1.7.4`) hiển thị ngay trên thanh tiêu đề màn hình chính; trong Cài đặt vẫn có mục **Phiên bản đang dùng** để xem thêm `versionCode`.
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

Quy trình phát hành hiện tại vẫn là thủ công, nhưng workflow và các điều kiện phiên bản chưa được đồng bộ với nhánh PR này. **Không chạy workflow phát hành** cho đến khi có yêu cầu phát hành riêng và cập nhật đồng bộ `versionName`, `versionCode`, tag và kiểm tra phiên bản. Không có release tự động khi push code.

## Sao lưu, phục hồi và rollback

- Phạm vi sao lưu: cài đặt, lịch sử/danh sách đang xem, tiến độ xem và mốc bỏ qua QC; không sao lưu nguồn phim/IPTV do tải online.
- Trước khi gỡ ứng dụng để cài APK cũ, phải xuất và xác minh dữ liệu trong thư mục dùng chung; không gỡ nếu backup lỗi.
- Giữ 2 APK dự phòng gần nhất, hỗ trợ ghim một bản ổn định; rollback cài lại APK gốc sau uninstall nên không cần nâng versionCode giả.
- Xuất log lỗi riêng theo versionName/versionCode ra thư mục dùng chung trước khi uninstall để log vẫn tồn tại sau rollback.
- Bản hiện tại cung cấp chọn thư mục qua Android Storage Access Framework; sao lưu JSON có manifest/schema và kiểm tra đọc lại; phục hồi cài đặt, danh sách đang xem, tiến độ, mốc bỏ qua QC và nhật ký lỗi; không xuất danh sách nguồn online; URL sources.json tùy chỉnh được giữ như một thiết lập.
- Trước mỗi OTA, ứng dụng lưu APK đang cài vào thư mục dùng chung; giữ 2 APK gần nhất và cho phép ghim một APK ổn định. APK dự phòng nằm ngoài vùng dữ liệu riêng và sống sót sau uninstall.
- Rollback chuẩn bị gói sao lưu rồi hướng dẫn người dùng gỡ ứng dụng, cài APK cũ từ trình quản lý tệp, chọn lại thư mục và phục hồi. Android thu hồi quyền SAF khi uninstall nên phải cấp quyền thư mục lại.
- Lưu ý tương thích: bản stable hiện tại v1.7.3 chưa có trình nhập backup. Bản v1.7.4 có thể tạo và phục hồi backup, nhưng rollback trực tiếp từ v1.7.4 về v1.7.3 sẽ không thể nhập backup bằng giao diện v1.7.3; cần một APK recovery tương thích nếu muốn bảo toàn dữ liệu ngay trong lần rollback đầu tiên.
- Chưa build hoặc kiểm thử runtime; không phát hành cho đến khi kiểm tra backup/restore, quản lý APK, luồng rollback và IPTV trên Android TV.
