# HANDOFF — QuayPhim TV

- Repository: `blamag999/cleanstream-tv`.
- Stable release: v1.7.3 / versionCode 14; original tag and APK unchanged.
- Work branch: `fix/release-workflow-version-validation`.
- Prepared app version: v1.7.4 / versionCode 16 (not released).

## Implemented
- Recovery importer remains included: TV file picker, backup validation and restore of settings/history/playback logs.
- Release workflow now accepts three-part versions and checks requested version against `android-tv/app/build.gradle`.
- APK metadata verification reads expected versionCode from Gradle instead of hardcoding 14.
- Default workflow input and app Gradle version aligned to v1.7.4 / code 16.

## Workflow failure diagnosis
- Runs #17 and #18 failed at `Validate release input`, before Java/SDK/Gradle.
- Run #17 supplied 1.7.3.1; run #18 supplied 1.7.4.
- Root cause: workflow hardcoded `RELEASE_VERSION == 1.7.3`; it also only accepted X.Y.Z.
- A second latent failure was found: APK check hardcoded versionCode 14 while Gradle had versionCode 15 and versionName 1.7.3.1.
- Fix compares workflow input to Gradle versionName and verifies APK versionCode against Gradle.

## Verification / next
- No GitHub Actions run was started; workflow is for release only, not verification.
- No local Android build or signed APK test has been run.
- Review branch diff and validate YAML/shell locally before merging.
- After approval, merge the fix; only invoke release workflow when explicitly requested.
- Confirm official signing secrets/certificate remain configured; debug signing is not acceptable.
- After successful v1.7.4 release, next functional releases advance to v1.7.5, v1.7.6, etc.
- Merge/sync-only changes do not increment version.
