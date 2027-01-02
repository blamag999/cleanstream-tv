# HANDOFF — Quầy Phim TV

- Repo: `blamag999/cleanstream-tv`.
- Main hiện tại đã merge PR #11; merge commit `9b1ae797ff4a469c94f54cae4da694c3385f8e80`.
- Stable mới nhất: v1.7.7 / versionCode 19.
- PR #11 gồm icon chọn tập/nguồn, focus sidebar/grid, IPTV watchdog và version injection qua workflow.
- Workflow run #24 thất bại ở bước Gradle build, file `android-tv/app/build.gradle:15`.
- Log: Gradle báo `Value is null` khi evaluate project `:app`; bước tính version đã thành công với v1.7.8 / code20.
- Không có APK artifact hoặc GitHub Release được tạo; stable vẫn là v1.7.7 / code19.
- Bản sửa chuyển việc đọc và parse RELEASE_VERSION_CODE/RELEASE_VERSION ra biến trung gian ở cấp file, trước khối `android {}`.
- Trong `defaultConfig`, `versionCode` và `versionName` chỉ nhận các biến đã resolve, tránh chain-call ambiguity của Groovy DSL.
- Workflow vẫn tính version kế tiếp từ APK của release mới nhất; không thay đổi logic versioning.
- Không chạy workflow trong phiên sửa này.
- Chưa có kết quả Gradle build local; cần xác minh bằng build local trước khi yêu cầu chạy workflow.
- Không thay đổi mã ứng dụng, package, signing certificate hoặc stable version.
- Bước tiếp theo: review PR sửa lỗi; sau khi được duyệt mới merge. Workflow chỉ chạy khi người dùng yêu cầu.
