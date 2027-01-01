# HANDOFF — Quầy Phim TV

- Repository: `blamag999/cleanstream-tv`.
- Working branch: `fix/sidebar-settings-home-version`.
- PR #4 remains open; do not merge without approval.
- Stable release: v1.7.3 / versionCode 14.
- Development target: v1.7.4 / versionCode 15.
- No APK build, device test, Actions run, or release has been verified in this session.

## Current changes
- IPTV channel drawer is integrated in Player; UP opens it only when controls are hidden, and a visible-controls button opens it otherwise.
- M3U watchdog checks every 2 seconds.
- Stalled playback threshold is 5 seconds (P001).
- Continuous buffering threshold remains 30 seconds (P002), intentionally separate from a true no-progress stall.
- Recovery retries are bounded to 3 attempts with 3/6/10-second delays.
- Before retry, refresh M3U and resolve the current channel by title, then ID; fall back to the last URL if refresh fails.
- Playback error log stores up to 200 entries with app version metadata; no stream URLs/credentials.
- v1.7.4 adds SAF backup/restore, APK archive/retention and rollback preparation.
- Backup contains settings, watch history/progress and playback logs; online source catalogue is excluded.

## Rollback
- Original stable v1.7.3 APK must be preserved unchanged.
- Original v1.7.3 cannot import the v1.7.4 backup.
- User approved preparing a separate recovery-capable v1.7.3 APK (same package/versionCode/signing identity) with backup import support.
- Recovery APK source/build is not yet complete or verified. Do not claim data-safe rollback until installed and tested.

## Working rules
- After every work session overwrite this file; maximum 80 lines.
- Always overwrite README.md; keep it under 100 lines and describe the app through the latest stable release plus clearly labeled development scope.
- Functional changes/bug fixes increment versionName and versionCode; pure merge/sync does not.
- Local build/tests first. Never use Actions for verification.
- Run release workflow, create release, merge PR, or update stable tags only with explicit user approval.

## Next
1. Prepare a recovery branch from tag v1.7.3 without altering the original tag or APK.
2. Port only the validated backup importer and a minimal TV-accessible restore entry point.
3. Keep package ID, signing identity, versionName 1.7.3 and versionCode 14.
4. Build locally and verify install/import on a test device before calling it a usable recovery APK.
5. Build/test v1.7.4 locally; then report results without merging or releasing.
