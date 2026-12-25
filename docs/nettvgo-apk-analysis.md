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

## 4. Cơ chế phát video, xử lý luồng & ClearKey DRM (`PlayerActivity`)

### A. Cách phân tích định dạng nguồn (`JsonParser`, `M3uParser`, `FlowResolver`)
- **Định dạng `channels.json` (`JsonParser`):**
  - Mỗi kênh gồm `id`, `title`, `tvgId`, `thumbnail`, `group`, `isHidden` và mảng `urls[]`.
  - Mỗi phần tử trong `urls[]` có thể chỉ định `provider` và `headers` / `httpConfig`:
    - `direct` (mặc định): phát trực tiếp URL HLS (`.m3u8`) hoặc DASH (`.mpd`) bằng Media3 ExoPlayer.
    - `flow`: không phải URL video trực tiếp mà là cấu hình bước gọi API trung gian; `FlowResolver` gửi HTTP request (kèm `headers`/`httpConfig`), đọc JSON phản hồi và trích xuất URL phát thực tế theo đường dẫn `jsonPath` (tách bằng dấu `.`), giới hạn thời gian `FLOW_TIMEOUT_MS`.
    - `json` / `parser`: các nguồn cần bước tiền xử lý/trích xuất URL từ phản hồi dữ liệu trước khi phát.
    - `webview`: mở trực tiếp trong `WebViewPlayerActivity` (toàn màn hình, ẩn system UI).
- **Định dạng M3U (`M3uParser`):**
  - Hỗ trợ đọc thuộc tính `#EXTINF`: `group-title`, `tvg-logo`, `tvg-id`.
  - Hỗ trợ đọc header tùy chỉnh theo 2 chuẩn phổ biến của IPTV:
    - Dòng `#EXTVLCOPT:` (`http-user-agent`, `http-referrer` / `referer`).
    - Hậu tố pipe sau URL (`<stream_url>|User-Agent=...&Referer=...`).
- **Cách ứng dụng lọc các nhóm không mong muốn (`TvChannelCatalog`):**
  - Nguồn đầu vào từ cộng đồng thường trộn lẫn nhiều nhóm (sự kiện thể thao, phim lẻ, radio, kênh quốc tế không liên quan).
  - `TvChannelCatalog` áp dụng danh sách từ khóa ẩn (`HIDDEN_GROUP_MARKERS`) để loại bỏ các nhóm này ở tầng hiển thị, chỉ giữ lại và chuẩn hoá tên (`canonicalTitle`) cho nhóm kênh truyền hình chính theo `PREFERRED_GROUPS`.

### B. Cách xử lý luồng DASH + ClearKey DRM trong Media3
- Khi gặp URL có dạng trang player nhúng (`shaka.html`) chứa tham số query `videoUrl` cùng cặp khóa `keyId`/`key` (hoặc `keys=<kid_hex>:<key_hex>`):
  1. `PlayerActivity` tách lấy URL manifest `.mpd` (`application/dash+xml`) và chuyển cặp hex `kid`/`key` sang byte (`hexToBytes`).
  2. Hàm `buildClearKeyResponse` đóng gói thành JSON chuẩn JWK ClearKey:
     ```json
     {
       "keys": [{ "kty": "oct", "kid": "<base64url>", "k": "<base64url>" }],
       "type": "temporary"
     }
     ```
  3. Tạo phiên DRM cục bộ với `C.CLEARKEY_UUID` (URL license giả lập `https://localhost/clearkey`) để phát trực tiếp bằng ExoPlayer thay vì mở WebView.
  4. Nếu khởi tạo ClearKey lỗi (`clearkey init failed`) hoặc phát thất bại (`ClearKey playback failed, trying webview`), app tự động fallback sang `WebViewPlayerActivity` (đánh dấu bằng cờ `webViewFallbackTried` để tránh lặp vô hạn).

### C. Đa nguồn dự phòng & trải nghiệm TV
- **Auto-failover (`switchToNext`):** Mỗi kênh giữ danh sách nhiều URL kèm `headers`, `labels`, `types`. Khi gặp lỗi phát, quá thời gian khởi tạo (`START_TIMEOUT_MS`), luồng kết thúc sớm bất thường (`SHORT_CLIP_MS`), hoặc container không hỗ trợ, trình phát tự động chuyển sang nguồn kế tiếp.
- **Trải nghiệm Android TV:** Lưu `last_channel`, hiển thị thông tin kênh dạng `%02d  %s` kèm thông số chất lượng (`Video quality: WxH ... kbps`), hỗ trợ mở danh sách kênh dạng overlay ngay trên màn hình đang phát.

---

## 5. Cơ chế OTA & Khóa thiết bị

### A. Quy trình tự cập nhật OTA (`OtaUpdater` & `OtaInstallReceiver`)
1. **Kiểm tra phiên bản (`checkAsync`):**
   - Giải mã Base64 URL cấu hình OTA (host trên Cloudflare Workers) và token xác thực gửi qua header `X-OTA-Token` (giá trị token gốc đã được lược bỏ khỏi tài liệu công khai).
   - Gắn tham số chống cache `?t=<timestamp>` kèm header `Cache-Control: no-cache`.
   - Phân tích nội dung file cấu hình dạng phân tách bằng ký tự `|` (gồm version code/name, URL tải APK, mã băm SHA-256, cờ bắt buộc cập nhật).
2. **Tải và xác thực an toàn (`downloadApk`, `validateApk`):**
   - Xóa file `NetTVgo_update.apk` cũ nếu có, tải bản mới về thư mục cache nội bộ (`ota/`), kiểm tra dung lượng tối thiểu và đối chiếu **SHA-256**.
   - Kiểm tra file APK hợp lệ, `versionCode` lớn hơn bản đang cài, và **chữ ký số (APK signature)** trùng khớp với chữ ký của ứng dụng hiện tại (tránh cài nhầm/giả mạo APK).
3. **Cài đặt (`install`, `OtaInstallReceiver`):**
   - Nếu máy chưa cấp quyền cài ứng dụng không rõ nguồn gốc, mở thẳng `Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES` (fallback `SECURITY_SETTINGS`) kèm hướng dẫn bật quyền.
   - Ghi stream APK vào `PackageInstaller.Session` và lắng nghe kết quả qua `OtaInstallReceiver` với action `vn.nettv.go.OTA_INSTALL_STATUS`.
   - Khi có bản cập nhật bắt buộc (`Bắt buộc cập nhật NetTVgo v...`), hiển thị hộp thoại chặn thao tác cho tới khi cập nhật hoặc đóng app.

### B. Khóa thiết bị (`DeviceLock`)
- Kiểm soát bởi cờ `BuildConfig.LOCKED` (bật ở flavor `locked`).
- Khi khởi chạy `MainActivity`, `DeviceLock.enforce()` đối chiếu thông tin bản dựng hệ thống (`Build.DISPLAY`) với chuỗi định danh ROM `REQUIRED_DISPLAY = "boxtruyenhinhos"`. Nếu không khớp, ứng dụng hiển thị hộp thoại thông báo và thoát.

> **Lưu ý bảo mật & bản quyền:** Tài liệu này chỉ mô tả **cơ chế xử lý kỹ thuật** bên trong APK để tham khảo thiết kế. Repo công khai không lưu trữ token xác thực OTA thật, khóa giải mã DRM thật hay danh sách link luồng không bản quyền.

---

## 6. Các điểm kỹ thuật có thể tham khảo cho `cleanstream-tv`

1. **Cache thông minh + Fallback offline:** Kết hợp `ETag` (`If-None-Match`), chu kỳ làm mới cấu hình (`refresh_hours`), ghi file nguyên tử (`.tmp` -> rename) và nhúng sẵn file fallback + logo WebP trong `assets/` giúp app khởi động tức thì kể cả khi mạng chậm.
2. **Tự động chuyển nguồn (Auto-failover) ở Player:** Bắt thêm các trường hợp *timeout khởi tạo*, *clip ngắn bất thường*, và *lỗi container* để tự chuyển nguồn dự phòng mượt hơn.
3. **Bộ lọc & chuẩn hóa danh mục (`TvChannelCatalog`):** Tách bước parse nguồn khỏi bước sắp xếp/lọc nhóm hiển thị giúp giao diện Android TV gọn gàng, nhất quán ngay cả khi danh sách M3U đầu vào có tên nhóm không đồng nhất.
4. **Mở danh sách kênh dạng Overlay khi đang xem:** Cho phép người dùng chuyển kênh nhanh bằng điều khiển TV mà không phải thoát hẳn `PlayerActivity`.
