# HANDOFF — QuayPhim TV

- Repository: `blamag999/cleanstream-tv`.
- Main contains merged v1.7.3.1 Recovery Importer, versionCode 15.
- Stable release v1.7.3 / versionCode 14 and its original APK/tag remain unchanged.

## Implemented
- TV-friendly RecoveryActivity file picker and confirmation.
- Validates backup packageName, schema, settings, watchHistory and playbackLogs.
- Restores cleanstream_prefs, watch_history and playback_diagnostics.
- Recovery entry added to Settings; activity is non-exported.
- README updated with current product scope and versioning policy.

## Verification status
- No local Gradle build, APK build/signing or Android TV device test has been run.
- No real backup import test has been performed.
- Use only the exact signing identity used for official releases; debug signing is not acceptable for OTA.
- Original v1.7.3 APK SHA-256: `9ea71032dbfa01db2520bedec91165afc606d9ea83fe856ca6aadb5cf04ac8f9`.

## Version policy
- Next functional release target: v1.7.4; versionCode must be greater than 15 (expected 16, verify release history before committing).
- After v1.7.4 is successfully released, subsequent functional changes/fixes advance to v1.7.5, v1.7.6, etc.
- Do not use four-part version names such as 1.7.3.1 for future releases.
- Merge/sync-only changes do not increment versionName or versionCode.
- Confirm PR #4 scope separately; do not merge it without explicit approval.

## Next
1. Inspect release workflow/version inputs and confirm next versionCode.
2. Build locally with official signing configuration in a secure environment.
3. Test OTA from v1.7.3 and import a real backup.
4. Do not use GitHub Actions for verification; invoke release workflow only when explicitly requested.
5. Do not merge, release, or replace existing release assets without approval.
