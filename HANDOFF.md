# HANDOFF — v1.7.3.1 Recovery Importer

- Repository: `blamag999/cleanstream-tv`.
- Branch: `recovery/v1.7.3-importer`, based on original stable tag v1.7.3.
- Stable v1.7.3 / versionCode 14 and its release APK remain unchanged.
- Target: v1.7.3.1 / versionCode 15; same applicationId for OTA upgrade.

## Implemented
- TV-friendly RecoveryActivity file picker and confirmation.
- Validates backup packageName, schema, settings, watchHistory and playbackLogs.
- Restores cleanstream_prefs, watch_history and playback_diagnostics.
- Recovery entry added to Settings; activity is non-exported.
- Version bumped to 1.7.3.1 / code 15.
- README updated; remains below 100 lines.

## Not verified
- No local Gradle build, APK build/signing or Android TV device test has been run.
- No real backup import test has been performed.
- Use only the exact signing identity used for official releases; debug signing is not acceptable for OTA.
- Original v1.7.3 APK SHA-256: `9ea71032dbfa01db2520bedec91165afc606d9ea83fe856ca6aadb5cf04ac8f9`.

## Next
1. Build locally with official signing configuration in a secure environment.
2. Test OTA installation from v1.7.3 and import a real backup from the newer app.
3. Check restored string sets, numeric preferences, empty history and playback logs.
4. Review PR before merge; do not overwrite the original v1.7.3 release asset.
5. Do not use GitHub Actions for verification or merge/release without approval.
