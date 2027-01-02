# Quầy Phim

Ứng dụng Android TV xem phim và truyền hình trực tuyến, dùng danh mục nguồn tập trung trong `sources.json`. Repository cũng chứa Stremio addon.

## Bản phát hành
- Stable mới nhất: **v1.7.10**, versionCode **22**; tag và APK phát hành được giữ nguyên.
- Version trong Gradle mặc định bám stable; workflow tự tính phiên bản kế tiếp tại thời điểm build/release.

## Android TV
- Duyệt danh mục phim/TV, tìm kiếm, lịch sử xem và tiếp tục phát.
- Lưới phim và danh sách kênh TV ở màn hình chính đều dùng 5 ô mỗi hàng; poster/logo được cắt gọn trong khung bo góc để không tràn lên tên, cỡ chữ thu gọn phía dưới (13sp / 12sp trên màn nhỏ) và giữ ổn định 2 dòng có `...` khi focus.
- Ảnh poster và logo được giảm kích thước khi decode, lưu cache RAM/ổ đĩa (LRU), ưu tiên tải LIFO và chống mất ảnh khi cuộn lên/xuống.
- Điều hướng D-pad UP/DOWN trong lưới phim ưu tiên đúng poster cùng cột ở hàng liền kề.
- Player Media3/ExoPlayer hỗ trợ phim, tập phim, nhiều luồng và điều khiển D-pad.
- Danh sách tập dùng lưới nhiều cột (6–8 tùy chiều rộng), nền kính mờ trong (frosted glass, blur API 31+), cuộn dọc; focus mở tại tập hiện tại/tập xem tiếp và có ô nhảy thẳng đến số tập.
- VOD: thời gian bên trái; cụm `[ ↺10 ] [ ▶/⏸ ] [ 10↻ ]` canh giữa; bên phải có `[ ▦ Tập ]`, `[ ⇄ Nguồn ]`, `[ CC ]` (chỉ hiện khi có phụ đề rời: chọn phụ đề + cỡ chữ 6 mức), `[ 🔊 ]` (chỉ hiện khi có ≥ 2 kênh âm thanh) và Cài đặt phát.
- TV/IPTV: Play/Pause và nút `[ ▦ Kênh ]` gom thành cụm canh giữa (tự thêm `[ CC ]` / `[ 🔊 ]` khi luồng có hỗ trợ); nhấn UP khi player ẩn mở danh sách kênh.
- Toàn bộ nút điều khiển player dùng nền focus tương phản cao (trắng + viền vàng 3dp + icon/chữ tối + phóng nhẹ 1.08×).
- Menu Cài đặt phát tinh gọn còn `Tốc độ phát` (5 mức), `Bỏ qua QC`, `Tự chuyển tập` và `Xem từ đầu`; menu Cài đặt màn chính còn 5 mục (gộp phiên bản vào `Kiểm tra cập nhật (v...)`). Thoát/Hủy ở menu phụ quay về đúng menu cha.
- Danh sách kênh hiển thị logo và tên bên dưới, ba kênh mỗi hàng; panel kính xanh bán trong suốt, tự focus kênh đang phát, giữ D-pad nằm gọn trong khung chọn kênh và chỉ đóng về nút Danh sách kênh khi nhấn Back.
- Sidebar (`Cài đặt` + danh sách danh mục) khóa D-pad UP/DOWN/LEFT thống nhất; sidebar và lưới nội dung nhớ focus độc lập.
- Player tự ẩn thanh điều khiển sau 5 giây; Back khi thanh đang hiện chỉ ẩn thanh. Khi thanh đã ẩn, nhấn Back hai lần trong 2 giây để thoát.
- Watchdog IPTV tự giám sát buffering/đứng hình và thử khôi phục có giới hạn.
- Cập nhật OTA xác minh package, version và chữ ký trước khi cài.

## Phát triển và phát hành
- Không dùng GitHub Actions để verify/test; workflow chỉ build/release khi người dùng yêu cầu.
- Workflow đọc versionName/versionCode từ APK của release mới nhất, tăng đúng một patch và một code.
- Gradle resolve RELEASE_VERSION_CODE và RELEASE_VERSION thành biến trung gian trước khối Android DSL; build local mặc định dùng stable hiện tại.
- README dưới 100 dòng; HANDOFF tối đa 80 dòng.
