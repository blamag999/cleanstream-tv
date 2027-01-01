# HANDOFF — v1.7.3 Recovery

- Repository: `blamag999/cleanstream-tv`.
- Branch: `recovery/v1.7.3-importer`, created from tag `v1.7.3`.
- Original stable release/tag is unchanged: v1.7.3 / versionCode 14.
- Original APK asset: `QuayPhim-TV-v1.7.3.apk`; SHA-256 `9ea71032dbfa01db2520bedec91165afc606d9ea83fe856ca6aadb5cf04ac8f9`.
- This branch keeps package/versionName/versionCode unchanged for rollback compatibility.

## Implemented in source
- Added RecoveryActivity with a TV-friendly file picker and confirmation.
- Validates backup packageName, schema, settings, watchHistory and playbackLogs.
- Restores cleanstream_prefs, watch_history and playback_diagnostics.
- Added a Recovery item to v1.7.3 Settings.
- Registered RecoveryActivity as non-exported.
- README rewritten and kept under 100 lines.

## Not verified
- No local Gradle build or Android TV/device test has been run.
- APK has not been built or signed.
- Recovery APK must use the exact signing identity used for official releases; a debug-signed APK is not an acceptable substitute for future OTA compatibility.
- Test import using a real backup from v1.7.4, including string sets, numeric preferences, empty history and playback logs.

## Next
1. Obtain the official release signing configuration in a secure local build environment.
2. Run local compile/build only; do not use Actions for verification.
3. Verify recovery install and backup import on a test device.
4. Export the recovery APK separately; never overwrite the original v1.7.3 release asset.
5. Keep this branch separate from the v1.7.4 PR branch.
