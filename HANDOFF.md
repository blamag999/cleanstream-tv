# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`.
- Main đã tích hợp PR #11, #13 và #14.
- Nhánh làm việc hiện tại: `fix/movie-card-text-and-poster-cache` (PR #15 chờ review/merge vào `main`).
- Giữ nguyên kích thước khung poster (`TvLayoutMetrics.posterHeightDp` không đổi).
- Sửa tràn poster và chữ thẻ phim 5 cột: bật `clipChildren`/`clipToPadding` trên `item_media`, `cropToPadding` trên poster, gọi `setClipToOutline(true)` từ API 26+, giảm `paddingTop` lưới từ `18dp` xuống `10dp`, chỉnh chữ gọn `13sp`/`12sp` (`start|top`, giữ `includeFontPadding`) và giữ 2 dòng `ellipsize="end"` khi focus thẻ lưới (thanh **Đang chọn** vẫn hiện đầy đủ tên + marquee).
- Sửa mất poster khi cuộn xuống rồi kéo lên: thêm `ImageCachePolicy` (pure Java) và nâng cấp `ImageLoader` với downsample theo kích thước hiển thị, cache RAM 16–32 MB + cache ổ đĩa LRU (tối đa 240 file / 32 MB), executor LIFO 4 luồng, gộp request trùng (`IN_FLIGHT`), giữ ảnh đang hiển thị khi rebind cùng URL, không để `alpha = 0` trên view tách khỏi cửa sổ, và gọi `ensureLoaded`/`cancel` theo vòng đời `RecyclerView`.
- Sửa hộp chọn tập phim nhiều tập không bấm chọn được: chuyển `EpisodeGridDialog` từ `GridView` sang `RecyclerView` + `TvGridLayoutManager`, gắn click trực tiếp từng ô (có guard chống bấm đúp), dùng `pill_bg`/`pill_text` tương phản cao khi focus, ẩn bàn phím khi mở dialog, hỗ trợ IME Go/Done/Enter + D-pad xuống từ thanh nhảy tập, và khớp số tập dạng số nguyên (xử lý `05` / `5`).
- Khóa D-pad trong khung chọn kênh IPTV (`TvUiPolicy.nextBoundedGridIndex` + chặn focus trên `playerView` khi mở drawer): bấm trái/phải/lên/xuống đến mép không thoát ra ngoài, nhấn Back đóng drawer và trả focus về nút Danh sách kênh.
- Đã áp dụng **Mẫu C** cho nút player: `ic_select_content.xml` (lưới 2×2 bo tròn 24×24), `ic_select_source.xml` (2 mũi tên đảo nguồn `⇄` 24×24), nút pill có nhãn ngắn (`Kênh` / `Tập` / `Nguồn`) và sửa tint bằng `ColorStateList` (`pill_text`) cho cả nút pill lẫn nút Cài đặt để icon không chìm trắng-trên-trắng khi focus.
- Danh sách kênh TV ở màn hình chính cũng dùng lưới 5 ô/hàng và cỡ chữ `13sp`/`12sp` đồng bộ với lưới phim; khung chọn kênh trong Player vẫn giữ 3 kênh/hàng.
- Đã dọn 7 nhánh phụ trên `origin` có code đã hợp nhất vào `main` (PR #8, #9, #10, #11, #13, #14 và nhánh PR #12 đã thay bằng #14).
- Stable hiện tại trước phát hành mới: v1.7.8 (workflow tự tính bản kế tiếp từ release mới nhất).
- Kiểm tra local: chạy `./gradlew :app:testDebugUnitTest :app:assembleRelease` trước khi merge PR #15 và chạy workflow phát hành theo yêu cầu người dùng.
- Không dùng GitHub Actions để verify/test; workflow chỉ chạy khi người dùng yêu cầu.
- Bước tiếp theo: hợp nhất PR #15 vào `main`, chạy workflow `android-tv-release.yml` để tạo bản cài thử mới.
