# CleanStream TV — Monorepo (Stremio Addon + Android TV App)

Một repo duy nhất gom cả 2 nền tảng, dùng **chung 1 file `sources.json`** để cập nhật nguồn và mốc tua quảng cáo (`skipRanges`) mà không cần build lại app:

- [sources.json](sources.json): Danh sách nguồn công khai (`m3u` & `json_api`) kèm `skipRanges` theo từng nguồn.
- `stremio-addon/`: Cloudflare Worker cho Stremio kèm `/proxy/m3u8` lọc quảng cáo HLS & cắt `skipRanges`.
- `android-tv/`: App **CleanStream** siêu nhẹ cho Android TV (Android 8–14, Media3/ExoPlayer), hiển thị đúng **Tên phim · Ảnh bìa · Tóm tắt · Các link xem** và tự động `seekTo` qua các mốc `skipRanges` cho cả MP4 lẫn M3U8.

## Kiểm thử nhanh
```powershell
# 1. Test Stremio Addon
cd stremio-addon; npm test

# 2. Test & build APK CleanStream TV
$env:ANDROID_HOME = 'C:\Android'
cd ..\android-tv; .\gradlew.bat :app:testReleaseUnitTest :app:assembleRelease
```
