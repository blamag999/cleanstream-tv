# Android TV — phục hồi giao diện v1.6

## Baseline
- Bắt đầu từ tag `v1.6.0`; không mang các tính năng hoặc thay đổi của `v1.7.0` sang nhánh phục hồi.
- Nhánh chính: `main`.
- Giữ nguyên logic nguồn phát, phân trang, tìm kiếm và lịch sử xem; các điều khiển player được giữ từ nhánh phục hồi.

## Yêu cầu giao diện
1. Nút **Cài đặt** nằm cố định ở đầu sidebar trái; danh sách danh mục cuộn độc lập bên dưới.
2. Thanh tiêu đề nội dung nằm ngoài RecyclerView, luôn ở vị trí cố định phía trên danh sách và hiển thị tên thẻ phim đang focus.
3. Tên dài không bị cắt cụt: tự xuống tối đa hai dòng; nếu vượt khả năng hiển thị thì dùng marquee để người xem đọc hết.
4. RecyclerView chỉ cuộn trong viewport của nó. Thẻ focus được phép phóng to bên trong viewport nhưng không được vẽ tràn lên thanh tiêu đề hoặc ra ngoài vùng danh sách.
5. Giữ nguyên phong cách và kích thước bố cục tổng thể của v1.6; chỉ điều chỉnh cấu trúc cần thiết.

## Kiểm thử bắt buộc
- Mở màn hình và focus thẻ đầu tiên; tiêu đề phải hiện.
- Di chuyển xuống qua nhiều hàng rồi di chuyển ngược lên; danh sách không tràn qua thanh tiêu đề.
- Kiểm tra thẻ focus ở sát mép trên/dưới viewport.
- Kiểm tra tiêu đề ngắn, dài và tiêu đề rất dài.
- Chuyển danh mục, mở Cài đặt, quay lại danh sách.
- Kiểm tra tìm kiếm, phát nội dung và lịch sử xem không bị ảnh hưởng.

## Giới hạn xác nhận
Không tuyên bố UI đã đạt nếu chưa build và chạy thử trên Android TV/emulator. Không tạo release hoặc cập nhật tag ổn định khi chưa có yêu cầu riêng.


## Bổ sung v1.7.2 — Player Android TV
- Khi thanh điều khiển ẩn: LEFT/RIGHT tua lùi/tiến 10 giây; OK/ENTER phát/tạm dừng; UP hiện thanh và focus nút phát/tạm dừng; DOWN hiện thanh và focus điều khiển cuối.
- Khi thanh điều khiển hiện: phím điều hướng được chuyển cho hệ thống focus của Media3; OK kích hoạt nút đang focus. Không dùng DOWN để mở danh sách tập.
- Nút **Chọn tập** và **Chọn nguồn** được đưa ra thanh điều khiển riêng, chỉ hiện khi có nhiều lựa chọn tương ứng. Các mục vẫn giữ trong menu cài đặt phát để tương thích.
- Live stream không hỗ trợ seek sẽ không bị tua; phím media rewind/fast-forward tiếp tục tuân theo khả năng seek của stream.
- Tự ẩn thanh điều khiển sau thời gian mặc định 5 giây.

## Kiểm thử bắt buộc cho v1.7.2
- D-pad khi thanh điều khiển ẩn và khi hiện; focus UP/DOWN và điều hướng qua các nút.
- OK/ENTER trên nút phát/tạm dừng và các nút chọn tập/nguồn.
- Phát phim đơn, phim nhiều tập, tập có nhiều nguồn; đổi tập/nguồn không làm mất vị trí xem ngoài hành vi hiện có.
- Live stream không seek; Media keys; menu cài đặt phát; tự ẩn thanh điều khiển.
- Build APK và kiểm tra trên Android TV/emulator trước khi tuyên bố đạt.

## Build workflow correction — 2027-01-01
- GitHub Actions run #11 failed at `PlayerActivity.java:157`: a call to `revealControls()` did not match the method signature `revealControls(boolean)`. Fixed by calling `revealControls(false)`.
- Workflow phát hành vẫn là **thủ công** (`workflow_dispatch`) và chỉ chạy trên `main`; không tự phát hành khi push.
- Giữ `versionName 1.7.2` để không đổi nhãn phiên bản; tăng `versionCode` từ 12 lên 13 để Android chấp nhận cài OTA.
- Lỗi biên dịch ở lần chạy #11 là lời gọi `revealControls()` thiếu tham số. Mã hiện tại dùng `revealControls(false)`.
- Các lần chạy #12 và #13 dừng ở bước kiểm tra đầu vào/nhánh, không phải kết quả build Java. Cần chạy workflow xác minh build riêng để xác nhận bản mã hiện tại.


## v1.7.6 — Danh sách và chuyển kênh IPTV trong player
- Danh sách M3U được cache trong bộ nhớ tiến trình theo `sourceId`; Player chỉ nhận ID nguồn/kênh, không truyền toàn bộ playlist qua Intent.
- Khi danh mục M3U đã tải ở màn hình chính, Player dùng ngay playlist cache. Nếu tiến trình Android được tạo lại và cache trống, Player tải lại playlist từ URL nguồn M3U.
- Thêm nút **Danh sách kênh** trên thanh điều khiển khi phát M3U. Nhấn UP khi thanh điều khiển đang ẩn cũng mở danh sách; UP/DOWN khi thanh điều khiển đang hiện vẫn dành cho điều hướng focus của player.
- Panel danh sách nằm bên trái, video tiếp tục phát phía sau; kênh hiện tại được đánh dấu. UP/DOWN duyệt, OK chọn, BACK/LEFT đóng. Di chuyển focus không tự chuyển kênh.
- Chọn kênh mới phát luồng đó ngay trong Player; không quay về màn hình danh mục.
- Cần kiểm thử trên Android TV: danh sách lớn, logo/tiêu đề dài, UP/DOWN, OK, BACK/LEFT, mở từ nút khi controls hiện, mở bằng UP khi controls ẩn, chuyển kênh nhiều lần, mất tiến trình và tải lại playlist, nguồn M3U lỗi/mất mạng.
- Phiên bản mã nguồn: versionName 1.7.6, versionCode 17. Chưa xác minh build hoặc hành vi runtime.

## v1.7.5 — Khôi phục luồng TV và nhật ký lỗi
- Chỉ áp dụng watchdog cho nguồn M3U/live TV; không thay đổi cơ chế phát phim VOD.
- Kiểm tra mỗi 2 giây. Ghi nhận đứng hình khi player báo đang phát nhưng vị trí phát không tiến triển trong 20 giây; buffering liên tục 30 giây được ghi nhận riêng.
- Tự tải lại luồng hiện tại tối đa 3 lần, với khoảng chờ 3 / 6 / 10 giây. Khi phát ổn định trở lại, bộ đếm phục hồi được đặt lại sau 30 giây tiến triển liên tục.
- Mã lỗi: P001 đứng hình; P002 buffering kéo dài; P003 lỗi mạng; P004 lỗi HTTP/nguồn từ chối; P006 hết lượt tự khôi phục; P007 lỗi Media3/giải mã. Mã chỉ phản ánh tín hiệu chẩn đoán quan sát được, không khẳng định nguyên nhân thuộc ứng dụng hay máy chủ.
- Nhật ký lưu tối đa 200 mục trong SharedPreferences; có thể xem và xóa trong Cài đặt. Không lưu URL luồng hoặc thông tin xác thực.
- Cần kiểm tra trên thiết bị thật: stream hoạt động bình thường trên 30 phút, ngắt mạng tạm thời, máy chủ không phản hồi, buffering kéo dài, phục hồi thành công/thất bại và vòng đời pause/resume.
- Phiên bản mã nguồn: versionName 1.7.5, versionCode 16. Chưa xác minh build hoặc hành vi runtime.


## v1.7.7 — Tăng độ an toàn phục hồi IPTV và chuẩn bị sao lưu/rollback

### Khôi phục IPTV
- Giữ cơ chế watchdog cho M3U: kiểm tra mỗi 2 giây, phát hiện vị trí phát không tiến triển trong 20 giây hoặc buffering kéo dài 30 giây.
- Khi phát hiện đứng luồng hoặc Media3 báo lỗi, tải lại URL của kênh hiện tại ngay trong Player; không yêu cầu thoát Player và mở lại kênh.
- Mỗi lần đổi kênh hoặc chủ động khởi chạy lại luồng sẽ tăng generation token. Retry đã lên lịch của kênh trước bị vô hiệu hóa, không được phép khởi động nhầm kênh mới.
- Retry chờ phải tôn trọng thao tác tạm dừng của người dùng; không tự phát lại khi người dùng đã pause.
- Giới hạn tối đa 3 lượt phục hồi liên tiếp, thời gian chờ 3 / 6 / 10 giây. Sau khi hết lượt, ghi P006 và hiển thị lựa chọn xử lý thủ công; không lặp vô hạn.
- Tiếp tục phân biệt P001 đứng hình, P002 buffering kéo dài, P003 lỗi mạng, P004 lỗi HTTP/nguồn từ chối, P006 hết lượt khôi phục và P007 lỗi Media3/giải mã.

### Nhật ký lỗi theo phiên bản
- Mỗi bản ghi mới lưu versionName và versionCode của ứng dụng tại thời điểm lỗi phát sinh.
- Khi xem log, hiển thị phiên bản ngay cạnh thời gian và mã lỗi. Các log cũ chưa có metadata phiên bản được hiển thị là chưa xác định, không tự suy đoán.

### Sao lưu và rollback — phạm vi đã thống nhất, cần triển khai/kiểm thử
- Chỉ sao lưu cài đặt ứng dụng và lịch sử/danh sách đang xem, bao gồm tiến độ xem và mốc bỏ qua quảng cáo (QC).
- Không sao lưu danh sách nguồn phim/IPTV vì được cập nhật online.
- Trước khi uninstall để rollback, phải xuất dữ liệu ra thư mục dùng chung do người dùng chọn và xác minh file sao lưu; nếu sao lưu thất bại thì không được tiếp tục gỡ ứng dụng.
- Kho APK dự phòng giữ 2 bản gần nhất và cho phép ghim một APK ổn định; APK dự phòng phải nằm ngoài vùng dữ liệu riêng của ứng dụng để không bị xóa khi uninstall.
- Rollback cài APK cũ sau khi gỡ bản hiện tại, do đó không cần giả lập versionCode cao hơn cho APK cũ. Người dùng phải xác nhận uninstall/cài đặt và phục hồi dữ liệu.
- Log lỗi được xuất/lưu riêng theo phiên bản ra thư mục dùng chung trước khi uninstall; không bị ghi đè khi cập nhật hoặc rollback và vẫn còn sau khi gỡ ứng dụng.
- Phải kiểm tra tương thích schema khi phục hồi dữ liệu giữa các phiên bản; không giả định bản cũ luôn đọc được dữ liệu mới.

### Kiểm thử bắt buộc
- Để IPTV chạy liên tục qua mốc 24 phút 07 giây và lâu hơn trên nhiều kênh; xác nhận không bị đứng luồng hoặc tự phục hồi đúng kênh.
- Mô phỏng mất mạng, buffering kéo dài, HTTP error, Media3 playback error; kiểm tra số lần retry và P006 sau khi hết lượt.
- Đổi kênh trong thời gian đang chờ retry; xác nhận retry cũ không làm phát lại kênh trước hoặc can thiệp kênh mới.
- Pause trong thời gian đang chờ retry; xác nhận app không tự phát lại.
- Kiểm tra log mới hiển thị đúng versionName/versionCode; log cũ vẫn đọc được.
- Kiểm thử đầy đủ export/import settings, watch history/progress, mốc bỏ qua QC, kho APK và rollback trước khi phát hành.
- Chưa build hoặc kiểm thử runtime; không tuyên bố các thay đổi đã được xác minh.
