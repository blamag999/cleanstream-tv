# Android TV — phục hồi giao diện v1.6

## Baseline
- Bắt đầu từ tag `v1.6.0`; không mang các tính năng hoặc thay đổi của `v1.7.0` sang nhánh phục hồi.
- Nhánh làm việc: `restore-v1.6-ui-fix`.
- Không đổi logic nguồn phát, phân trang, tìm kiếm, lịch sử xem hoặc player.

## Yêu cầu giao diện
1. Nút **Cài đặt** nằm cố định ở đáy sidebar trái; danh sách danh mục cuộn độc lập phía trên.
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
