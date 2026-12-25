# Tài liệu phân tích kỹ thuật: NetTVgo (`vn.nettv.go.apk`)

> Tài liệu này tổng hợp kết quả phân tích tĩnh (static analysis) kiến trúc ứng dụng **NetTVgo** phục vụ mục đích tham khảo kỹ thuật cho Android TV. Các thông tin nhạy cảm (token xác thực OTA, khóa DRM) và danh sách luồng không bản quyền được lược bỏ.

---

## 1. Thông tin tổng quan

| Thuộc tính | Giá trị |
| :--- | :--- |
| **Tên hiển thị** | NetTVgo |
| **Application ID** | `vn.nettv.go` |
| **Package mã nguồn nội bộ** | `com.sportsai.tv` (không bị obfuscate) |
| **Phiên bản** | `1.4.8` (`versionCode = 36`) |
| **Build Type / Flavor** | `release` / `locked` (`BuildConfig.LOCKED = true`) |
| **Nền tảng mục tiêu** | Android TV (hỗ trợ `android.software.leanback`, `LEANBACK_LAUNCHER`) |
| **Trình phát media** | AndroidX Media3 (ExoPlayer) + fallback `WebView` |
| **SDK quảng cáo / tracking** | Không nhúng SDK quảng cáo hay analytics thương mại |

### Quyền trong `AndroidManifest.xml`
- `android.permission.INTERNET`
- `android.permission.ACCESS_NETWORK_STATE`
- `android.permission.WAKE_LOCK`
- `android.permission.REQUEST_INSTALL_PACKAGES` (phục vụ cài đặt bản cập nhật OTA)

---

## 2. Cấu trúc đóng gói & mã nguồn

### Thư mục `assets/` trong APK
- `assets/sources.json`: cấu hình danh sách nguồn mặc định và chu kỳ làm mới (`refresh_hours: 6`).
- `assets/channels.json`: bản sao offline nguồn kênh dạng JSON (246 kênh, 13 nhóm).
- `assets/channels.m3u`: bản sao offline nguồn kênh dạng M3U (526 mục `#EXTINF`).
- `assets/vtv.m3u`: bản sao offline nguồn ưu tiên cho nhóm kênh VTV (80 mục `#EXTINF`).
- `assets/logos/*.webp`: bộ logo kênh nén định dạng WebP đóng gói sẵn trong APK để tải nhanh, giảm phụ thuộc mạng.

### Các gói mã nguồn chính (`com.sportsai.tv`)
- **Màn hình (Activities):**
  - `MainActivity`: giao diện lưới kênh + tab nhóm cho Android TV, hỗ trợ chế độ overlay khi mở từ trình phát (`openedFromPlayer`, tự ẩn overlay sau timeout) và lưu kênh xem gần nhất (`last_channel`).
  - `PlayerActivity`: trình phát chính dùng Media3 ExoPlayer, quản lý danh sách nguồn dự phòng, watchdog timeout, phát hiện clip ngắn (`SHORT_CLIP_MS`) và tự chuyển nguồn.
  - `WebViewPlayerActivity`: trình phát dự phòng bằng `WebView` toàn màn hình khi luồng yêu cầu trình duyệt hoặc ExoPlayer không phát được.
- **Tầng dữ liệu (`com.sportsai.tv.data`):**
  - `SourceConfig`: đọc cấu hình nguồn (`name`, `type`, `url`, `enabled`, `refresh_hours`), có danh sách mặc định hardcode nếu file cấu hình hỏng.
  - `ChannelRepository`: điều phối tải cấu hình từ xa, cache bằng `ETag` (`If-None-Match`), kiểm tra tính hợp lệ dữ liệu (`"channels"` cho JSON, `#EXTM3U` cho M3U), ghi file nguyên tử (`writeAtomic` qua `.tmp`) và gộp kênh (`merge`).
  - `JsonParser` & `M3uParser`: phân tích hai định dạng nguồn kênh, hỗ trợ đọc `User-Agent`, `Referer`, `#EXTVLCOPT:`, headers tuỳ chỉnh.
  - `FlowResolver`: giải quyết các nguồn dạng `flow` (gọi HTTP lấy JSON trung gian rồi trích xuất URL phát thực tế theo `jsonPath`).
  - `VtvOverrides`: ưu tiên/ghi đè nguồn phát cho nhóm kênh VTV theo chuẩn hoá `tvg-id`.
  - `TvChannelCatalog`: lọc, gộp và sắp xếp lại nhóm kênh hiển thị trên giao diện TV.
- **Giao diện (`com.sportsai.tv.ui`):**
  - `GroupTabAdapter`, `TvChannelAdapter`, `ChannelAdapter`, `SectionAdapter`, `ImageLoader`.
- **Cập nhật & tiện ích (`com.sportsai.tv.update`, `com.sportsai.tv.util`):**
  - `OtaUpdater` & `OtaInstallReceiver`: kiểm tra, tải, xác thực và cài đặt bản cập nhật APK.
  - `DeviceLock`: cơ chế khóa chạy ứng dụng theo thông tin ROM thiết bị.
  - `Network`: lớp HTTP client nhẹ hỗ trợ `ETag` và `User-Agent` riêng (`NetTVgo/1.0 (Android TV)`).

---

## 3. Kiến trúc tải và tổng hợp nguồn kênh

Ứng dụng không vận hành máy chủ phát trực tiếp riêng mà hoạt động theo mô hình **tổng hợp nguồn công khai 3 tầng**:

1. **Tầng cấu hình từ xa (Remote Master Config):**
   - `ChannelRepository` tải file JSON cấu hình nguồn từ GitHub (`nettvgo_sources.json`), sử dụng header `If-None-Match` (`ETag`) để tiết kiệm băng thông và tự làm mới định kỳ mỗi 6 giờ (`refresh_hours: 6`).
   - Nếu không tải được từ xa, ứng dụng rơi về bản cache cục bộ hoặc `assets/sources.json` đóng gói sẵn.
2. **Tầng nguồn danh sách kênh (3 nguồn mặc định):**
   - `main_json` (kiểu `json`): danh sách kênh có cấu trúc nhóm, nhiều URL dự phòng trên mỗi kênh và nhiều kiểu `provider` (`direct`, `webview`, `json`, `flow`, `parser`).
   - `main_m3u` (kiểu `m3u`): danh sách M3U tổng hợp nhiều nhóm kênh và sự kiện.
   - `vtv_m3u` (kiểu `vtv`): danh sách M3U dùng để ghi đè/ưu tiên nguồn cho các kênh VTV qua `VtvOverrides`.
3. **Tầng lọc và chuẩn hóa hiển thị (`TvChannelCatalog`):**
   - Dù dữ liệu nguồn có nhiều nhóm tạp (sự kiện, thể thao, phim, radio, kênh nước ngoài...), `TvChannelCatalog` dùng danh sách `PREFERRED_GROUPS` và `HIDDEN_GROUP_MARKERS` để **ẩn các nhóm không thuộc truyền hình chính** và sắp xếp thứ tự tab ưu tiên (`VTV`, `VTVcab`, `SCTV`, `HTV`, `THVL`, `Quốc Tế`, `Địa phương`, `Phim Truyện`, `Thiếu Nhi`, `Âm Nhạc`, `Khám Phá`, `Tin Tức`, `Giải Trí`...).

---

## 4. Cơ chế phát video & xử lý lỗi (`PlayerActivity`)

- **Đa nguồn dự phòng (Auto-failover):** Mỗi kênh giữ danh sách nhiều URL kèm `headers`, `labels`, `types`. Khi một nguồn lỗi, quá thời gian khởi tạo (`START_TIMEOUT_MS`), hết luồng sớm (`SHORT_CLIP_MS`), hoặc không hỗ trợ container, trình phát tự động chuyển sang nguồn kế tiếp (`switchToNext`).
- **Xử lý đa giao thức:**
  - Phát trực tiếp HLS (`.m3u8`) và MPEG-DASH (`.mpd`) qua AndroidX Media3.
  - Hỗ trợ luồng `flow` (tự động resolve URL động qua `FlowResolver` với giới hạn `FLOW_TIMEOUT_MS`).
  - Hỗ trợ fallback sang `WebViewPlayerActivity` nếu luồng không phát được trên ExoPlayer.
- **Trải nghiệm Android TV:** Lưu `last_channel`, hiển thị thông tin kênh dạng `%02d  %s`, hỗ trợ mở danh sách kênh dạng overlay ngay trên màn hình đang phát.

---

## 5. Cơ chế OTA & Khóa thiết bị

### Tự cập nhật OTA (`OtaUpdater`)
- Kiểm tra file metadata phiên bản trên Cloudflare Workers (URL và token xác thực `X-OTA-Token` được mã hoá Base64 trong `BuildConfig`, có thêm query chống cache `?t=...` và header `Cache-Control: no-cache`).
- Tải file `NetTVgo_update.apk`, kiểm tra toàn vẹn bằng **SHA-256**, kiểm tra phiên bản mới hơn và **xác thực chữ ký APK** khớp với ứng dụng hiện tại trước khi kích hoạt cài đặt qua `PackageInstaller` (`vn.nettv.go.OTA_INSTALL_STATUS`).

### Khóa thiết bị (`DeviceLock`)
- Kiểm soát bởi cờ `BuildConfig.LOCKED` (bật ở flavor `locked`).
- Kiểm tra thuộc tính hệ thống của ROM thiết bị (`REQUIRED_DISPLAY = "boxtruyenhinhos"`). Nếu không khớp, ứng dụng hiển thị hộp thoại thông báo và đóng ứng dụng.

---

## 6. Các điểm kỹ thuật có thể tham khảo cho `cleanstream-tv`

1. **Cache thông minh + Fallback offline:** Kết hợp `ETag` (`If-None-Match`), chu kỳ làm mới cấu hình (`refresh_hours`), ghi file nguyên tử (`.tmp` -> rename) và nhúng sẵn file fallback + logo WebP trong `assets/` giúp app khởi động tức thì kể cả khi mạng chậm.
2. **Tự động chuyển nguồn (Auto-failover) ở Player:** Bắt thêm các trường hợp *timeout khởi tạo*, *clip ngắn bất thường*, và *lỗi container* để tự chuyển nguồn dự phòng mượt hơn.
3. **Bộ lọc & chuẩn hóa danh mục (`TvChannelCatalog`):** Tách bước parse nguồn khỏi bước sắp xếp/lọc nhóm hiển thị giúp giao diện Android TV gọn gàng, nhất quán ngay cả khi danh sách M3U đầu vào có tên nhóm không đồng nhất.
4. **Mở danh sách kênh dạng Overlay khi đang xem:** Cho phép người dùng chuyển kênh nhanh bằng điều khiển TV mà không phải thoát hẳn `PlayerActivity`.
