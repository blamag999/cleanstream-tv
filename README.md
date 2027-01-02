# Quầy Phim

Ứng dụng Android TV xem phim và truyền hình trực tuyến, dùng danh mục nguồn tập trung trong `sources.json`. Repository cũng chứa Stremio addon.

## Bản phát hành
- Stable mới nhất: **v1.7.7**, versionCode **19**; tag và APK phát hành được giữ nguyên.
- Version trong Gradle mặc định bám stable; workflow tự tính phiên bản kế tiếp tại thời điểm build/release.

## Android TV
- Duyệt danh mục phim/TV, tìm kiếm, lịch sử xem và tiếp tục phát.
- Lưới phim dùng 5 poster mỗi hàng; chiều cao poster được thu gọn theo chiều cao màn hình để cân đối và hướng tới hiển thị 2 hàng cùng lúc.
- Điều hướng D-pad UP/DOWN trong lưới phim ưu tiên đúng poster cùng cột ở hàng liền kề, tránh nhảy chéo do khác biệt kích thước thẻ.
- Player Media3/ExoPlayer hỗ trợ phim, tập phim, nhiều luồng và điều khiển D-pad.
- VOD: timeline và nhóm điều khiển phát bên trái; nút Chọn tập, Nguồn phát và Cài đặt bên phải.
- Nút Chọn tập dùng biểu tượng danh sách/phim; nút Danh sách kênh dùng cùng biểu tượng để nhất quán.
- Nút Nguồn phát dùng biểu tượng màn hình/kết nối riêng, dễ phân biệt với chọn tập.
- TV/IPTV: Play/Pause và Danh sách kênh được gom thành một cụm canh giữa; nhấn UP khi player ẩn mở danh sách kênh.
- Danh sách kênh hiển thị logo và tên bên dưới, ba kênh mỗi hàng; panel kính xanh bán trong suốt và tự focus kênh đang phát.
- Sidebar và lưới nội dung nhớ focus độc lập: lần đầu chuyển sang lưới focus phim đầu tiên; các lần sau khôi phục đúng phim và đúng mục sidebar trước đó.
- VOD: nhấn UP khi player ẩn mở danh sách tập nếu nội dung có nhiều tập.
- Player tự ẩn thanh điều khiển sau 5 giây; Back khi thanh đang hiện chỉ ẩn thanh. Khi thanh đã ẩn, nhấn Back hai lần trong 2 giây để thoát.
- Watchdog IPTV: lần tải đầu chờ tối đa 60 giây; sau mỗi lần tải lại cho luồng tối đa 30 giây để buffer. Chỉ giám sát đứng hình sau khi phát ổn định 30 giây; khi đã ổn định, vị trí phát đứng quá 5 giây mới khôi phục. Mỗi lần thử lại chờ 10 giây, tối đa 3 lần. Lỗi mạng thử lại URL hiện tại; lỗi HTTP/stall làm mới M3U để lấy URL mới; HLS BehindLiveWindow đồng bộ lại vị trí live thay vì đổi URL.
- Cập nhật OTA xác minh package, version và chữ ký trước khi cài.

## Phát triển và phát hành
- Không dùng GitHub Actions để verify/test; workflow chỉ build/release khi người dùng yêu cầu.
- Workflow đọc versionName/versionCode từ APK của release mới nhất, tăng đúng một patch và một code, truyền vào Gradle qua biến môi trường.
- Gradle không chứa version kế tiếp được chuẩn bị sẵn; build local mặc định dùng stable hiện tại.
- README dưới 100 dòng; HANDOFF tối đa 80 dòng.
