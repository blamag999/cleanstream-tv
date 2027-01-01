# HANDOFF — Quầy Phim TV

- Repository: `blamag999/cleanstream-tv`.
- Main work branch: `fix/sidebar-settings-home-version`; PR #4 open/unmerged.
- Recovery source branch: `recovery/v1.7.3-importer`, based on original tag v1.7.3.
- Stable release: v1.7.3 / versionCode 14.
- Development target: v1.7.4 / versionCode 15.
- No APK build, local tests, device tests, Actions run, merge or new release verified/performed.

## Main branch
- In-player M3U channel drawer; UP opens only when controls are hidden; visible-controls button opens it otherwise.
- M3U watchdog samples every 2 seconds.
- True no-progress stall threshold: 5 seconds (P001).
- Continuous buffering threshold remains 30 seconds (P002), separate from a true stall.
- Recovery retries max 3 with 3/6/10-second delays; refresh M3U and resolve channel by title then ID before retry.
- Playback log max 200 entries with app version metadata; no stream URLs/credentials.
- v1.7.4 adds SAF backup/restore, APK archive/retention and rollback preparation.
- Backup covers settings, watch history/progress and logs; online source catalogue is excluded.
- BackupManager recognizes APK names containing `-recovery-` as restore-capable.
- PR #4 description updated with 5s/30s behavior and separate recovery branch status.

## v1.7.3 recovery branch
- Added RecoveryActivity, Settings entry and manifest registration.
- Imports v1.7.4 backup JSON after validating package, schema and required sections.
- Restores cleanstream_prefs, watch_history and playback_diagnostics.
- Keeps package, versionName 1.7.3 and versionCode 14; separate from original release APK.
- Original release asset unchanged; SHA-256: `9ea71032dbfa01db2520bedec91165afc606d9ea83fe856ca6aadb5cf04ac8f9`.
- Recovery APK not built/tested; must use official release signing identity.

## Rules
- Overwrite HANDOFF.md after every work session; max 80 lines.
- Always overwrite README.md; keep under 100 lines and describe latest stable plus labeled development scope.
- Functional fixes increment versionName/versionCode; pure merge/sync does not. Recovery compatibility branch intentionally retains 1.7.3/14.
- Local build/tests first; never use Actions for verification.
- No release workflow, release, merge or stable tag change without explicit approval.

## Next
1. Build/test v1.7.3 recovery locally with official signing config; verify import from a real v1.7.4 backup.
2. Build/test v1.7.4 locally; validate 5s stall and 30s buffering thresholds on TV.
3. Report exact build/test results. Keep both branches and PR #4 unmerged until approval.
