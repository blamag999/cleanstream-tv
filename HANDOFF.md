# HANDOFF — Quầy Phim TV

- Repository: `blamag999/cleanstream-tv`.
- Main work branch: `fix/sidebar-settings-home-version`; PR #4 remains open/unmerged.
- Recovery source branch: `recovery/v1.7.3-importer`, based on tag v1.7.3.
- Stable release: v1.7.3 / versionCode 14.
- Development target: v1.7.4 / versionCode 15.
- No APK build, local tests, device tests, Actions run, merge or new release verified/performed.

## Main branch changes
- IPTV in-player channel drawer; UP opens it only when controls are hidden; visible-controls button opens it otherwise.
- M3U watchdog samples every 2 seconds.
- True no-progress stall threshold: 5 seconds (P001).
- Continuous buffering threshold remains 30 seconds (P002), separate from a true stall.
- Recovery retries max 3, delays 3/6/10 seconds; refresh M3U and resolve current channel by title then ID before retry.
- Playback logs max 200 records with app version metadata; no stream URLs/credentials.
- v1.7.4 adds SAF backup/restore, APK archive/retention and rollback preparation.
- Backup covers settings, watch history/progress and logs; source catalogue is online and excluded.
- BackupManager recognizes recovery APK names containing `-recovery-` as restore-capable.

## v1.7.3 recovery branch
- Added RecoveryActivity, settings entry and manifest registration.
- Imports v1.7.4 backup JSON after validating package, schema and required sections.
- Restores cleanstream_prefs, watch_history and playback_diagnostics.
- Preserves versionName 1.7.3 / versionCode 14 and is separate from the original release APK.
- Original release asset remains unchanged; SHA-256: `9ea71032dbfa01db2520bedec91165afc606d9ea83fe856ca6aadb5cf04ac8f9`.
- Recovery APK is not built or tested; it must use the official release signing identity.

## Rules
- Overwrite HANDOFF.md after every work session; max 80 lines.
- Always overwrite README.md; keep it under 100 lines and describe latest stable plus clearly labeled development scope.
- Functional fixes increment versionName/versionCode; pure merges/syncs do not. Recovery compatibility branch is an explicit exception, retaining 1.7.3/14.
- Local build/tests first; never use Actions for verification.
- No Actions release build, release, merge, or stable tag change without explicit approval.

## Next
1. Local build/test v1.7.3 recovery with official signing config; verify import from a real v1.7.4 backup.
2. Local build/test v1.7.4; validate 5s stall threshold and 30s buffering threshold on TV.
3. Report exact build/test results. Keep both branches and PR #4 unmerged until approval.
