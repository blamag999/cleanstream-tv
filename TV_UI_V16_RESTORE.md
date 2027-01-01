# Android TV — phục hồi giao diện v1.6

## Baseline
- Bắt đầu từ tag `v1.6.0`; không mang các tính năng hoặc thay đổi của `v1.7.0` sang nhánh phục hồi.
- Nhánh làm việc: `restore-v1.6-ui-fix`.
- Giữ nguyên logic nguồn phát, phân trang, tìm kiếm và lịch sử xem; các điều khiển player chỉ được thay đổi theo tài liệu D-pad v1.7.2.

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
- Workflow trigger remains **manual only** (`workflow_dispatch`); pushing commits does not start a build or publish a release.
- When manually triggered with the approved version, the workflow builds and verifies the signed APK, names it `QuayPhim-TV-v1.7.2.apk`, and uploads an artifact named `QuayPhim-TV-v1.7.2` (30-day retention).
- The same manual run then creates GitHub Release `v1.7.2` and attaches the versioned APK. Existing release tags are checked before building; an existing tag blocks the run rather than being overwritten.
- Required validation includes package name, versionName, and signing certificate SHA-256. The build has not yet been verified successfully for the latest source until a manual Actions run completes.
