# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`.
- Nhánh: `main` (`e7d8a8f` đã phát hành **v1.7.10**).
- Release mới nhất: **v1.7.10** / `versionCode` **22** (workflow run `53268002319`, 2m6s, assets `QuayPhim-TV-v1.7.10.apk` và `QuayPhim-TV.apk`, 3,453,584 bytes, SHA-256 `591590ff3fe9c41cba254e3b1f81f230422e218a68a890622f1d90b25b30b97f`).
- Mặc định local trong `android-tv/app/build.gradle` vẫn bám `1.7.7` / `19`; workflow release tự đọc APK mới nhất để tăng version kế tiếp.
- Nội dung đã phát hành trong **v1.7.10** (`e7d8a8f`):
  - **Khóa D-pad sidebar (`TvUiPolicy.nextSidebarSlot`, `MainActivity`):** gộp `btnConfig` (slot 0) và `categorySidebar` thành một cột dọc thống nhất với `nextFocus*` tường minh; bấm `UP`/`LEFT` trên `Cài đặt` giữ nguyên, `DOWN` xuống mục đầu (cuộn `sidebarCategoryScroll` lên đầu), `RIGHT` sang nội dung; chặn `UP` từ hàng đầu vùng nội dung nhảy chéo sang `Cài đặt`.
  - **Player canh giữa & focus rõ (`PlayerActivity`, `player_control_bg.xml`):** đưa `exo_center_controls` (`↺10`, `▶/⏸`, `10↻`) vào `Gravity.CENTER` trên `exo_bottom_bar` không đè `exo_time`; ẩn thanh Chrome mặc định thừa của Media3; đồng bộ nền focus trắng + viền vàng `3dp` + tint `pill_text` + phóng nhẹ `1.08×` cho mọi nút player.
  - **Nút nhanh Phụ đề & Âm thanh (`ic_subtitles.xml`, `ic_audio_track.xml`):** `[ CC ]` chỉ hiện khi có phụ đề rời (`C.TRACK_TYPE_TEXT`), mở menu **Phụ đề** gồm chọn phụ đề và **Cỡ chữ phụ đề** 6 mức (mặc định hệ thống / 75% / 100% / 125% / 150% / 175%, lưu `SharedPreferences` và áp dụng lên `SubtitleView`); `[ 🔊 ]` chỉ hiện khi có ≥ 2 track âm thanh; cập nhật động qua `onTracksChanged`.
  - **Hộp chọn tập kính mờ (`EpisodeGridDialog`, `episode_glass_surface.xml`, `episode_tile_bg.xml`):** nền gradient kính bán trong suốt, ô tập nền kính nhẹ, `dimAmount = 0.35f`, thêm `FLAG_BLUR_BEHIND` + `setBackgroundBlurRadius` trên API 31+.
  - **Tinh gọn menu & Back về menu cha (`TvMenu`, `MainActivity`, `PlayerActivity`):** `Cài đặt phát` bỏ `Chọn tập`, `Chọn nguồn`, `Phụ đề`, `Âm thanh`, giữ `Tốc độ phát` (5 mức `0.75×`–`2×`), `Bỏ qua QC`, `Tự chuyển tập` và `Xem từ đầu`; `Cài đặt` màn chính còn 5 mục (gộp version vào `Kiểm tra cập nhật (v...)`). Thoát/Hủy ở menu phụ quay về đúng menu cha và nhớ dòng focus.
- Xác minh: Gradle local `:app:testDebugUnitTest` (7 bộ / 29 unit test pass) và `:app:assembleRelease` (`lintVitalRelease` + R8 pass); workflow `android-tv-release.yml` (run `53268002319`) thành công trong 2m6s.
- Quy ước: không dùng GitHub Actions để verify/test (chỉ chạy workflow phát hành khi người dùng yêu cầu); `README.md` < 100 dòng, `HANDOFF.md` ≤ 80 dòng.
- Bước tiếp theo: cài thử `QuayPhim-TV-v1.7.10.apk` trên Android TV thật để kiểm tra khóa D-pad sidebar (đặc biệt `Cài đặt` bấm `DOWN`), căn giữa cụm nút player không đè thời gian, độ rõ viền focus nút player, nút `[ CC ]`/`[ 🔊 ]` tự ẩn/hiện & cỡ chữ phụ đề, nền kính mờ hộp chọn tập, menu tinh gọn và quay về menu cha khi nhấn Back/Hủy.
