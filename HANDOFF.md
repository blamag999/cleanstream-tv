# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`.
- Main đã tích hợp PR #11, #13 và #14.
- Nhánh làm việc hiện tại: `fix/movie-card-text-and-poster-cache` (chờ review/merge PR vào `main`).
- Giữ nguyên kích thước khung poster (`TvLayoutMetrics.posterHeightDp` không đổi).
- Sửa tràn poster và chữ thẻ phim 5 cột: bật `clipChildren`/`clipToPadding` trên `item_media`, `cropToPadding` trên poster, gọi `setClipToOutline(true)` từ API 26+, giảm `paddingTop` lưới từ `18dp` xuống `10dp`, chỉnh chữ gọn `13sp`/`12sp` (`start|top`, giữ `includeFontPadding`) và giữ 2 dòng `ellipsize="end"` khi focus thẻ lưới (thanh **Đang chọn** vẫn hiện đầy đủ tên + marquee).
- Sửa mất poster khi cuộn xuống rồi kéo lên: thêm `ImageCachePolicy` (pure Java) và nâng cấp `ImageLoader` với downsample theo kích thước hiển thị, cache RAM 16–32 MB + cache ổ đĩa LRU (tối đa 240 file / 32 MB), executor LIFO 4 luồng, gộp request trùng (`IN_FLIGHT`), giữ ảnh đang hiển thị khi rebind cùng URL, không để `alpha = 0` trên view tách khỏi cửa sổ, và gọi `ensureLoaded`/`cancel` theo vòng đời `RecyclerView`.
- Đã dọn 7 nhánh phụ trên `origin` có code đã hợp nhất vào `main` (PR #8, #9, #10, #11, #13, #14 và nhánh PR #12 đã thay bằng #14).
- Stable mới nhất: v1.7.7 / versionCode 19; chưa phát hành release mới từ nhánh này.
- Kiểm tra local: chạy `./gradlew :app:testDebugUnitTest :app:assembleDebug` (cần kiểm tra giao diện thực tế trên Android TV/emulator trước khi phát hành).
- Không dùng GitHub Actions để verify/test; workflow chỉ chạy khi người dùng yêu cầu.
- Bước tiếp theo: duyệt PR `fix/movie-card-text-and-poster-cache`, build/kiểm thử trên Android TV thật rồi mới phát hành khi người dùng yêu cầu.
