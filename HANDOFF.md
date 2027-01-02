# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`.
- Main đã tích hợp PR #11 và PR #13; PR #13 bổ sung lưới phim 5 cột, điều hướng D-pad theo cột và lưới chọn tập 6–8 cột có nhảy số tập.
- Stable mới nhất: v1.7.7 / versionCode 19.
- PR #12 sửa lỗi Gradle release version DSL: resolve RELEASE_VERSION_CODE/RELEASE_VERSION trước khối Android DSL.
- Workflow run #24 trước đó lỗi tại `android-tv/app/build.gradle:15` với `Value is null`; bước tính version đã ra v1.7.8 / code20 nhưng không tạo APK/release.
- PR #12 giữ nguyên logic workflow; chỉ sửa cách truyền biến version vào `defaultConfig`.
- Không có thay đổi package, signing certificate hoặc stable version.
- Chưa chạy Gradle build local; chưa chạy workflow trong phiên này.
- Workflow chỉ chạy khi người dùng yêu cầu; không dùng Actions để verify/test.
- Sau khi PR #12 được merge, có thể yêu cầu chạy workflow để kiểm tra release build.
