# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`; stable v1.7.3 / code14, tag/APK gốc giữ nguyên.
- Nhánh làm việc: `ui/live-channel-logo-grid`, tách từ main v1.7.7 / code19.
- Phiên bản chức năng kế tiếp: **v1.7.9 / code21**.
- Danh sách TV/IPTV đổi từ nhãn viết tắt hai cột sang logo kênh và tên đầy đủ bên dưới.
- Bố cục ba kênh mỗi hàng; logo dùng FIT_CENTER để giữ tỷ lệ và tránh cắt logo.
- Panel danh sách dùng nền xanh bán trong suốt, gradient và viền sáng kiểu kính mờ để giảm che khuất video. Đây là hiệu ứng kính giả lập; chưa có blur nền video thực sự.
- Focus D-pad được cập nhật theo chỉ số hàng/cột mới, ưu tiên focus đúng kênh đang phát.
- Nút Play/Pause và Danh sách kênh trên TV player được gom thành một cụm và canh giữa màn hình.
- Giữ nguyên hành vi chọn kênh, đóng danh sách và phát luồng.
- Đã cập nhật README và versionName/versionCode.
- Chưa chạy Gradle build, unit tests, emulator hoặc Android TV thực tế.
- Không chạy GitHub Actions để verify; chưa tạo release.
- Bước tiếp theo: kiểm tra build local và thử danh sách kênh trên Android TV, đặc biệt logo thiếu, tên dài, điều hướng D-pad và focus kênh đang phát.
