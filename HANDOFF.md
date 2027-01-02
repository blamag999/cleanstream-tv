# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`.
- Nhánh: chỉ còn duy nhất `main` ở cả local và `origin` (đã xóa toàn bộ nhánh phụ của PR #8–#15 và nhánh PR #12 cũ đã đóng).
- `main` (`97cc5cf`) đã tích hợp PR #11, #13, #14 và #15.
- Release mới nhất: **v1.7.9** / `versionCode` **21** (workflow run `53263241702`, asset `QuayPhim-TV-v1.7.9.apk`, SHA-256 `0f6752f095b7f820d26357c3519b4a8d44f1c1a77778344b8592d2533607a562`).
- Mặc định local trong `android-tv/app/build.gradle` vẫn bám `1.7.7` / `19`; workflow release tự đọc APK mới nhất để tăng version kế tiếp.
- Nội dung PR #15 đã phát hành trong **v1.7.9**:
  - **Lưới màn hình chính (phim & kênh TV):** cả hai đều dùng 5 ô/hàng (`TvLayoutMetrics`), giữ nguyên `posterHeightDp`; chặn poster tràn lên chữ cho API 26+ (`clipChildren`/`clipToPadding` trên `item_media`, `cropToPadding` trên poster, `setClipToOutline(true)` bằng Java); chữ gọn `13sp`/`12sp` (`start|top`, giữ `includeFontPadding`), `paddingTop` lưới `10dp`, giữ 2 dòng `ellipsize="end"` khi focus thẻ lưới (thanh **Đang chọn** vẫn hiện đủ tên + marquee).
  - **Chống mất poster khi cuộn:** thêm `ImageCachePolicy` (pure Java) và nâng cấp `ImageLoader` với downsample 2 lượt, cache RAM 16–32 MB + cache ổ đĩa LRU (tối đa 240 file / 32 MB), executor LIFO 4 luồng, tự theo redirect, gộp request trùng (`IN_FLIGHT`), giữ bitmap đang hiển thị khi rebind cùng URL, không để `alpha = 0` trên view tách khỏi cửa sổ, gắn `ensureLoaded`/`cancel` trong `MediaAdapter`.
  - **Hộp chọn tập (`EpisodeGridDialog`):** chuyển từ `GridView` sang `RecyclerView` + `TvGridLayoutManager`, click trực tiếp từng ô kèm guard chống bấm đúp, giao diện `pill_bg`/`pill_text` tương phản cao khi focus, ẩn bàn phím khi mở dialog, hỗ trợ IME Go/Done/Enter + D-pad xuống từ thanh nhảy tập, và khớp số tập dạng số nguyên (`5` / `05`).
  - **Khung chọn kênh trong Player:** giữ nguyên 3 cột/hàng; khóa D-pad nằm gọn bên trong drawer (`TvUiPolicy.nextBoundedGridIndex` + `FOCUS_BLOCK_DESCENDANTS` trên `playerView`), chỉ đóng drawer và trả focus về nút **Kênh** khi nhấn **Back**.
  - **Nút player (Mẫu C):** `ic_select_content.xml` (lưới 2×2 24×24), `ic_select_source.xml` (2 mũi tên `⇄` 24×24), nhãn ngắn `[ ▦ Kênh ]` (TV) và `[ ▦ Tập ]` `[ ⇄ Nguồn ]` + icon Cài đặt (VOD), sửa tint bằng `ColorStateList` (`pill_text`) để icon tối rõ trên nền trắng khi focus.
- Xác minh: Gradle local `:app:testDebugUnitTest` (7 bộ / 26 unit test pass) và `:app:assembleRelease` (`lintVitalRelease` + R8 pass); workflow phát hành `android-tv-release.yml` (run `53263241702`) thành công trong 1m26s.
- Quy ước: không dùng GitHub Actions để verify/test (chỉ chạy workflow phát hành khi người dùng yêu cầu); `README.md` < 100 dòng, `HANDOFF.md` ≤ 80 dòng.
- Bước tiếp theo: cài thử `QuayPhim-TV-v1.7.9.apk` trên Android TV thật để kiểm tra lưới 5 ô phim/TV, chữ dưới thẻ, cuộn lên/xuống giữ poster, chọn tập nhiều tập, khóa D-pad trong khung chọn kênh, nút Mẫu C & độ tương phản focus; ghi nhận tinh chỉnh nếu có.
