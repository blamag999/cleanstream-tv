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


## v1.7.4 — Gộp tính năng IPTV, nhật ký phiên bản và sao lưu/rollback

> Đây là phiên bản kế tiếp sau release ổn định v1.7.3 / versionCode 14. Các nhãn 1.7.5–1.7.7 ở những ghi chú triển khai phía trên là mốc làm việc chưa phát hành; tính năng được gộp lại vào v1.7.4 / versionCode 15 theo yêu cầu.

### IPTV trong Player
- Danh sách kênh M3U được cache theo sourceId; không truyền toàn bộ playlist qua Intent. Có fallback tải lại playlist nếu cache mất sau khi tiến trình bị tạo lại.
- Nút **Danh sách kênh** trên thanh điều khiển; UP khi controls ẩn mở drawer. Video tiếp tục phát phía sau; UP/DOWN duyệt, OK xác nhận đổi kênh, BACK/LEFT đóng drawer.
- Watchdog kiểm tra mỗi 2 giây; phát hiện vị trí phát không tiến triển trong 20 giây hoặc buffering liên tục 30 giây.
- Trước mỗi lượt retry, tải lại playlist M3U để lấy URL mới của đúng kênh (ưu tiên khớp tên kênh, sau đó ID); nếu refresh playlist lỗi hoặc không tìm thấy kênh thì fallback URL cũ. Tự phát lại trong Player, tối đa 3 lượt, delay 3/6/10 giây. Khi đổi kênh hoặc pause, retry/refresh đang chờ bị vô hiệu hóa; không tự phát lại sau khi người dùng resume.
- Cần kiểm thử đặc biệt qua mốc 24 phút 07 giây trên các kênh đã từng đứng hình. Chưa xác nhận lỗi đã được khắc phục khi chưa chạy trên thiết bị thật.

### Nhật ký lỗi theo phiên bản
- Mỗi log mới ghi versionName và versionCode tại thời điểm phát sinh.
- Giới hạn 200 mục trong bộ nhớ ứng dụng; khi sao lưu, log được đưa vào backup JSON và xuất thêm thành các file riêng theo versionName/versionCode.
- Không lưu URL luồng hoặc thông tin xác thực.

### Sao lưu và phục hồi dữ liệu
- Người dùng chọn thư mục dùng chung bằng Storage Access Framework; file nằm ngoài vùng dữ liệu riêng để còn sau khi uninstall.
- Backup gồm: cài đặt ứng dụng (bao gồm hidden categories, lựa chọn server, tự chuyển tập và các mốc skip QC), watch history, episode/position, các mục đã đánh dấu bỏ khỏi danh sách, và playback logs.
- Không backup sources.json hoặc danh sách nguồn phim/IPTV vì nguồn được tải online. Có backup tùy chọn URL sources.json do người dùng cấu hình vì đây là một thiết lập ứng dụng, không phải bản sao danh sách nguồn.
- Backup JSON có packageName, schema, versionName/versionCode, thời điểm tạo; đọc lại và xác minh manifest/settings/history trước khi coi backup thành công.
- Restore chỉ nhận đúng package, schema và đủ các phần settings/history/logs; settings và URL sources.json tùy chỉnh được phục hồi; watch history được thay thế theo bản backup; logs được hợp nhất và khử trùng lặp.

### APK dự phòng và rollback
- Trước khi cài OTA, ứng dụng sao lưu APK đang cài vào thư mục dùng chung. Nếu chưa chọn thư mục, OTA bị chặn và yêu cầu chọn trước.
- Giữ tối đa 2 APK không ghim gần nhất; cho phép ghim duy nhất một APK ổn định. APK ghim không bị tự xóa.
- Rollback tạo và xác minh backup dữ liệu/log trước, sau đó hướng dẫn người dùng gỡ app hiện tại, cài APK đã chọn từ trình quản lý tệp, mở app, cấp lại quyền thư mục và phục hồi file backup.
- Android thu hồi quyền SAF khi uninstall; người dùng phải chọn lại cùng thư mục sau khi cài lại.
- Android không cho cài đè APK có versionCode thấp hơn; uninstall trước khi cài APK cũ nên không cần giả lập versionCode tăng.
- **Giới hạn lần rollback đầu tiên:** release ổn định v1.7.3 / code14 chưa có giao diện nhập backup. Vì vậy v1.7.4 có thể xuất backup nhưng khi rollback về đúng APK v1.7.3, APK đó không thể phục hồi dữ liệu qua giao diện. Muốn bảo toàn dữ liệu ngay trong lần rollback đầu tiên cần có một APK recovery dựa trên mã nguồn v1.7.3 nhưng bổ sung trình nhập backup; chưa tạo APK recovery này.

### Kiểm thử bắt buộc trước phát hành
- Build release local và xác minh package, versionName 1.7.4, versionCode 15, chữ ký.
- IPTV: chạy qua 24:07 và trên 30 phút; lỗi mạng, buffering, HTTP/Media3; đổi kênh khi retry chờ; pause/resume; retry exhaustion; drawer D-pad.
- Backup: chọn folder, ghi file, đọc kiểm chứng, kiểm tra settings, skip QC, history/progress, log phiên bản.
- Restore: dữ liệu hợp lệ, file sai package/schema, file hỏng, thư mục bị thu hồi quyền, dữ liệu history rỗng và history nhiều mục.
- APK: lưu APK hiện tại trước OTA, giữ 2 bản gần nhất, ghim/bỏ ghim, bảo đảm chỉ một bản ghim, không xóa APK ghim.
- Rollback: tạo backup thành công mới cho phép tiếp tục; sao lưu lỗi phải dừng; xác nhận uninstall/cài thủ công; cấp lại quyền folder; restore và đối chiếu dữ liệu.
- Không chạy GitHub Actions để verify/build. Chỉ dùng workflow release khi người dùng yêu cầu phát hành rõ ràng.
- Hiện chưa có local build hoặc kiểm thử runtime; các mục trên vẫn là cổng kiểm thử bắt buộc.


## Điều chỉnh ngưỡng watchdog IPTV — 2027-01-01
- Phát hiện treo thật (player READY/đang phát nhưng vị trí phát không tiến triển) giảm còn **5 giây**; watchdog vẫn lấy mẫu mỗi 2 giây nên thời điểm phát hiện thực tế tối đa xấp xỉ 6 giây kể từ lần tiến triển cuối.
- Buffering liên tục vẫn giữ ngưỡng riêng **30 giây** để không coi mọi lần mạng chậm ngắn là treo kênh.
- Retry vẫn tối đa 3 lượt với delay 3/6/10 giây; trước retry tải lại playlist M3U để lấy URL hiện hành.
- Cần kiểm thử trên Android TV với stream khỏe, buffering ngắn, stream đứng hình, mất mạng và pause/resume để đánh giá false-positive ở ngưỡng 5 giây.

## APK recovery v1.7.3
- Nhánh riêng `recovery/v1.7.3-importer` được tạo từ tag `v1.7.3`; không thay đổi tag/release gốc.
- Bổ sung RecoveryActivity trong Cài đặt để nhập backup JSON từ v1.7.4; xác minh packageName/schema và phục hồi settings, watch_history, playback_diagnostics.
- Giữ versionName 1.7.3 / versionCode 14 để tương thích rollback. Tên APK dự kiến: `QuayPhim-TV-recovery-v1.7.3-c14.apk`.
- Release gốc có asset `QuayPhim-TV-v1.7.3.apk`, SHA-256 `9ea71032dbfa01db2520bedec91165afc606d9ea83fe856ca6aadb5cf04ac8f9`; không ghi đè asset này.
- Recovery source chưa build/test. APK phải được ký bằng đúng signing identity phát hành chính thức; debug signature không được chấp nhận.
