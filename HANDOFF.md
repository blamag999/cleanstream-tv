# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`.
- Main đã tích hợp PR #11, #13 và #14.
- PR #13: lưới phim 5 poster/hàng, chiều cao hướng tới 2 hàng; D-pad UP/DOWN giữ cùng cột; chọn tập dạng lưới 6–8 cột, cuộn dọc và nhảy số tập.
- PR #14: sửa Gradle release version DSL bằng cách resolve RELEASE_VERSION_CODE/RELEASE_VERSION trước khối Android DSL.
- PR #12 cũ đã đóng vì xung đột với main; nội dung sửa Gradle được chuyển sang PR #14 và đã merge.
- Stable mới nhất: v1.7.7 / versionCode 19; chưa có release mới.
- Workflow run #24 trước đó lỗi tại `android-tv/app/build.gradle:15` với `Value is null`; tính version ra v1.7.8 / code20 nhưng không tạo APK/release.
- PR #14 giữ nguyên logic workflow và chỉ sửa cách cung cấp version cho Gradle.
- Chưa chạy Gradle build local; chưa chạy workflow trong phiên này.
- Không dùng GitHub Actions để verify/test; workflow chỉ chạy khi người dùng yêu cầu.
- Bước tiếp theo: người dùng có thể yêu cầu chạy workflow phát hành; workflow tự tính v1.7.8 / code20 từ stable hiện tại.
