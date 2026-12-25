# QuayPhim Live TV + VOD Architecture

Status: implementation in progress — VOD bounded failover, startup watchdog, pure-Java policy tests, and Live TV separation updated; full Gradle/Android SDK build and real-device verification still pending (Android SDK absent in local environment)  
Branch: `feature/live-tv-vod`  
Baseline reviewed: `main` at `b78d6c0e3ad7069ed775ae6e8250fabd38e146b7`  
Reference: `docs/nettvgo-apk-analysis.md` and the user-provided `vn.nettv.go.apk`.

## 1. Product goal

Split QuayPhim Android TV into two clearly separated destinations:

- **Live TV**: linear television channels, channel groups, EPG, favorites, recent channels, and channel playback.
- **VOD**: movies and series catalogs, search, details, episode selection, watch history, resume, and VOD playback.

The existing VOD experience and its data must remain intact while Live TV is introduced. The Stremio addon remains a separate surface and must not be coupled to Android TV navigation changes.

## 2. Baseline findings

- Android TV currently launches directly into `MainActivity`, which owns source loading, sidebar categories, search, catalog cards, and settings.
- `SourceConfig` already loads remote/bundled `sources.json`, parses `json_api` catalogs, and parses M3U into items. The current M3U path is represented in the same catalog model and is not a complete Live TV experience.
- `PlayerActivity` is VOD-oriented: it resolves details/episodes, supports embedded links, skip ranges, resume position, and watch history. It should not be overloaded with channel-zapping behavior.
- Media3 ExoPlayer HLS support is already included. A dedicated Live TV player can reuse the dependency without inheriting VOD episode semantics.
- Current VOD providers in `sources.json`: KKPhim, NguonC, and Phim4K. Some source-level fallback URLs already exist, but cross-provider catalog fallback and reliable playback failover need explicit behavior.
- NetTVgo reference provides useful patterns: remote source configuration with ETag/cache, JSON and M3U ingestion, channel groups, channel overlay while watching, last-channel persistence, multiple candidate URLs, startup watchdog, short-stream detection, and player failover.

## Next implementation slice

The next slice is local Live TV state: persist favorites, recent-channel order, and the last selected channel using stable channel IDs; restore selection safely after playlist reload; keep this state separate from VOD history. Add focused unit tests for state ordering and missing-channel recovery before moving to VOD provider redundancy. No private playlist URLs or headers may enter preferences or repository files.

## Implementation progress

- Hardened VOD detail retrieval: if the primary provider endpoint returns an HTTP error, malformed response, or a structurally valid response with no playable links, the configured mirror endpoint is tried with the same provider item ID.
- The detail fallback is provider-local only. It does not search another provider or substitute a title based on fuzzy matching. If both endpoints fail to produce links, primary metadata is retained when available.
- Catalog and search already had provider-local endpoint fallback for HTTP failures and empty/unparseable results; this change brings detail retrieval closer to the same behavior.


- Added device-local Live TV state keyed only by stable channel IDs: favorites, a bounded recent-channel list, and the last watched channel. No playlist URLs or HTTP headers are copied into preferences.
- Added favorite toggles and a favorites-only view to the channel browser. The player updates recent/last-channel state when a channel is selected; the browser can reopen the last channel after returning from playback.
- State restoration is ID-based, so playlist reordering does not silently point to a different channel. If the last channel is absent from the current playlist, the action reports that no recent channel is available.
- The recent list is persisted for a future dedicated recent-channels view; the current UI exposes the last-channel shortcut only.


- Added a Home selector that separates the existing VOD activity from the new Live TV area; the launcher now opens this selector.
- Added a local-first Live TV browser. Users can import an M3U playlist or a NetTVgo-style JSON export through Android's document picker. The imported source is stored in app-private internal storage, not in the repository or shared remote configuration.
- Added a dedicated Media3/ExoPlayer Live TV activity with channel up/down navigation and ordered candidate retry after player errors. It does not write to VOD watch history.
- NetTVgo JSON import intentionally imports only direct HTTP(S) candidates. Dynamic resolvers and entries containing DRM/license/token/authorization material remain unsupported.
- The initial parser/model unit tests are committed. **No Gradle build or tests have been run yet**, so compilation and Android TV device behavior remain unverified.

### Parser foundation

- Added `LiveChannel` as a separate normalized channel model; it does not reuse the VOD `MediaItem`.
- Added `LiveTvParser` for M3U metadata and the NetTVgo-style `channels` JSON structure.
- M3U parsing captures `tvg-id`, `tvg-logo`, `group-title`, User-Agent, and Referer metadata.
- NetTVgo JSON parsing currently accepts only direct HTTP(S) candidates and skips entries carrying key/license/DRM/token/authorization fields. WebView, flow, parser, and other dynamic resolver types are intentionally not imported.
- Added unit tests for M3U metadata/headers, direct-only JSON candidate selection, malformed JSON, and tvg-id normalization.
- These tests have been authored but have **not yet been executed**. The repository connector can update source files, but this session does not currently have a local Android/Gradle checkout to run the build.

## 3. Application navigation

Introduce a small home/section selector before the current catalog screen:

- `Live TV` opens the Live TV area.
- `VOD` opens the existing `MainActivity` catalog.

Preserve the existing VOD layout and navigation as much as possible. The home screen must be D-pad/remote friendly, restore the last selected section, and avoid a full redesign of the VOD catalog.

Suggested component boundaries:

- `HomeActivity`: section selection and last-section restoration.
- `MainActivity`: remain the VOD catalog entry point.
- `LiveTvActivity`: channel groups, channel list, search, favorites, and recent channels.
- `LivePlayerActivity`: continuous channel playback, channel zapping, overlay, and stream failover.

## 4. Live TV data model and ingestion

Normalize all supported input formats into a common channel model:

- stable channel ID
- display title
- group/category
- logo/thumbnail
- EPG/tvg ID
- ordered list of playback candidates
- optional HTTP headers only when supplied by a legitimate provider
- source ID and source label
- enabled/hidden state

Initial ingestion formats:

1. M3U/M3U8 playlists: reuse and extract the existing M3U attribute/header parser where practical.
2. NetTVgo-style channel JSON: add a dedicated adapter that maps channel metadata and candidate URL records into the normalized model.
3. VTV override playlist: treat as a normal priority/override source keyed by normalized `tvg-id`; do not hardcode VTV-specific behavior into the generic parser.

Do not expose Live TV entries as VOD catalog items. Do not mix Live TV groups into the VOD sidebar.

### Personal IPTV data handling

The user states that their NetTVgo use permits personal viewing. Support a personal, local import path for the supplied APK's channel assets and/or an exported playlist, subject to these constraints:

- Only import direct, non-DRM playback candidates that the user is authorized to use in QuayPhim.
- Do not extract, copy, store, or implement DRM keys, license tokens, protected playback credentials, or DRM-bypass behavior.
- Do not commit personal stream URLs, authorization headers, tokens, or account-specific playlist URLs to this public repository.
- Keep private playlist data in an ignored local file or import it on-device through a file/URL picker. Ship only non-sensitive schema, parser code, and channel metadata that is safe to publish.
- If a channel has only protected/unsupported candidates, retain it only as optional metadata if useful, but mark it unavailable until the user supplies a supported authorized source.

NetTVgo APK assets observed: `channels.json` (246 channel records), `channels.m3u` (526 EXTINF records), and `vtv.m3u` (80 EXTINF records). Its JSON uses channel fields such as `id`, `title`, `tvgId`, `urls`, `thumbnail`, and `group`. Candidate provider types include `direct`, `webview`, `json`, `flow`, and `parser`; not all are suitable for direct integration. The presence of a candidate in the APK is not by itself proof that it can legally or technically be replayed by another app.

## 5. Live TV user experience

- Home/section selector separates Live TV and VOD.
- Live TV screen uses a channel/group navigation layout suitable for TV remotes.
- Channel rows show logo, title, and a compact availability/loading state.
- D-pad up/down changes channel while watching; OK opens a channel list overlay without leaving playback.
- Left/right or a dedicated control opens group selection and channel details without trapping focus.
- Favorites and recent channels persist locally.
- Restore the last watched channel on re-entry, with a safe fallback if it is unavailable.
- EPG is a separate optional layer. Initially show current/next program only when a valid EPG source exists; do not fabricate schedule data.

## 6. Live playback reliability

Use a dedicated Live TV playback state machine:

1. Attempt candidates in configured priority order.
2. Apply provider-supplied headers only when required and authorized.
3. Detect connection/startup timeout and player errors.
4. Move to the next candidate after a bounded timeout/error.
5. Detect streams that terminate immediately or return no playable media.
6. Avoid infinite retry loops; show a clear channel-unavailable state after all candidates fail.
7. Allow manual retry and manual source selection for diagnostics.
8. Preserve channel identity while switching candidate URLs.

Do not reuse VOD resume/episode-completion logic for Live TV.

## 7. VOD source redundancy

Keep existing providers and catalog behavior. Improve redundancy in separate layers:

### Catalog layer
- Keep provider-specific endpoint fallback (primary host -> configured fallback host).
- Add optional provider groups/aliases for cross-provider fallback only when a stable matching key exists.
- Deduplicate by normalized title, year, and episode/season metadata; do not merge records solely because titles are similar.
- Keep source attribution visible in diagnostics.
- Avoid serially querying every provider for every page; use bounded parallel requests and short timeouts.

### Detail and playback layer
- If a detail endpoint fails, try that provider's configured detail fallback.
- If a stream candidate fails, try other candidates for the same episode before declaring playback failure.
- Preserve the user's selected server preference, but temporarily fall through to another server when the selected one fails.
- Never silently substitute a different film/episode based only on fuzzy title matching.

### Health and caching
- Track source health locally with last-success/last-failure timestamps and bounded backoff.
- Cache catalog responses with a freshness policy; stale cache may be shown with a stale indicator if all providers are offline.
- Keep logs concise and redact URL query strings, credentials, and authorization headers.

## 8. Remote source configuration

Continue using remote `sources.json` for public, non-sensitive configuration. Add a separate Live TV configuration section/schema instead of treating `catalogType: tv` as a movie provider.

Requirements:
- ETag / conditional requests where supported.
- Atomic cache writes and bundled safe defaults.
- Last-known-good config fallback when remote config is unavailable.
- Schema versioning and validation; reject malformed updates without replacing the last-known-good config.
- Private user playlist imports must remain local and must not be uploaded to GitHub or telemetry.

## 9. Testing and acceptance criteria

### Unit tests
- M3U parsing: group-title, tvg-id, tvg-logo, User-Agent/Referer, malformed rows, duplicate channels.
- NetTVgo JSON mapping: channel identity, groups, logos, candidate ordering, hidden state, invalid/missing fields.
- VTV override matching by normalized tvg-id.
- Candidate failover state machine: success, timeout, immediate end, all-candidates-failed, retry cap.
- VOD source fallback and deduplication must not cross-match unrelated films.
- Config schema version, malformed remote config, ETag/cache fallback.

### Device acceptance
- Android TV home shows exactly two primary destinations: Live TV and VOD.
- VOD browsing, search, details, episode selection, resume, skip ranges, and watch history continue to work.
- Live TV channel list and overlay are navigable with D-pad/OK/Back.
- Channel up/down switching works without returning to the home/catalog screen.
- Live TV failover does not trigger VOD history or episode completion.
- App starts and opens cached configuration while offline.
- No private URLs, credentials, tokens, or DRM key material are present in the public repository or build logs.

## 10. Delivery sequence

1. Documentation and architecture (this document).
2. Add normalized Live TV model, M3U/JSON adapters, local private import, and unit tests.
3. Add home section selector and dedicated Live TV browsing UI.
4. Add dedicated Live TV player, channel overlay, and failover.
5. Improve VOD catalog/detail/playback fallback and source health, starting with provider-local endpoint redundancy.
6. Run local Android unit tests and build; inspect APK and test on Android TV.
7. Only publish a release when explicitly requested. Do not trigger GitHub Actions or release automatically.

## 11. Explicit non-goals

- No DRM circumvention, license extraction, or credential copying.
- No public redistribution of personal IPTV URLs.
- No forced replacement of the existing VOD player.
- No automatic GitHub Actions, OTA publication, or stable release as part of implementation.
- No coupling between Android TV Live TV and the Stremio addon unless a separate requirement is approved.

### Next playback reliability slice

- VOD playback should automatically advance to the next untried direct stream candidate for the same episode after a Media3 playback error.
- Each candidate is attempted at most once per episode selection. Embedded/WebView links remain manual choices and are never auto-opened during failover.
- A new episode selection starts a fresh attempt cycle. Manual stream selection remains available after automatic candidates are exhausted.
- This is an error-triggered fallback only; startup/no-data watchdogs and real-device validation remain pending.

- Implemented the first VOD playback fallback pass in `PlayerActivity`: after a Media3 error it tries the next unattempted direct stream for the same episode, preserving the current playback position when available.
- Each direct URL is attempted once per episode selection. A new episode or an explicit manual server choice resets the attempt set; the existing retry action can retry the current server.
- Embedded links are excluded from automatic failover and remain available through the manual stream picker.

### Audit, Startup Watchdog & Policy Extraction (2026-12-26)

- **Pure-Java policies extracted:**
  - `VodFailoverPolicy`: bounded same-episode candidate selection. Fixes an off-by-one bug where the last candidate was skipped if `currentLink` was not present in the episode list; skips null/blank/duplicate/embedded URLs; resets on episode switch or manual server pick.
  - `VodDetailFallbackPolicy`: provider-local detail fallback used by `SourceConfig.fetchDetail`. Keeps primary metadata when the mirror returns no streams or errors; does not call the mirror when primary already has streams.
  - `StartupWatchdogPolicy`: single-generation startup timeout state machine (`DEFAULT_TIMEOUT_MS = 15_000L`) and completion guard (`canCompleteEpisode`).
- **Playback Startup Watchdog (`PlayerActivity`):**
  - Arms a 15-second startup timeout only when the activity is started, `playWhenReady` is true, and `STATE_READY` has not been reached.
  - Cancelled immediately on `STATE_READY`, `STATE_IDLE`, `STATE_ENDED`, pause (`playWhenReady == false`), episode switch, URL/server switch, `onPlayerError`, and `onStop`/release.
  - On timeout, routes through the same bounded `VodFailoverPolicy`; if candidates are exhausted, stops playback and shows the error dialog with Retry and manual server picker.
  - Completion guard: `STATE_ENDED` only triggers `finishPlayback()` when `trackHistory && playbackReady && hasFixedDuration()`, preventing live or unknown-duration streams from being marked completed.
- **Live TV / VOD separation & parser audit:**
  - `MainActivity.visibleSidebarSources()` now filters strictly to `json_api` sources so `public-m3u-example` (`type: "m3u"`) is not mixed into the VOD sidebar or VOD global search.
  - `LiveTvActivity.pickPlaylist()` adds `application/json` to `EXTRA_MIME_TYPES`.
  - `LiveTvParser.parseNetTvJson()` handles array-typed `group` fields, accepts direct `provider` entries, and blocks `keys`, `clearkey`, `widevine`, `cookie`, `headers`, `httpConfig`, and `shaka.html`/`keys=`/`token=` URLs.
- **Live TV RecyclerView UI & Startup Watchdog:**
  - `LiveTvActivity` upgraded from `ScrollView` + dynamic `Button` list to a two-column TV layout backed by `RecyclerView` (`GroupAdapter` sidebar with All/Favorites/Groups + numbered `ChannelAdapter` with favorite toggles) for smooth D-pad scrolling across large playlists.
  - `LivePlayerActivity` now uses `StartupWatchdogPolicy` (`DEFAULT_TIMEOUT_MS = 15_000L`) to advance candidates when a channel stalls buffering or ends before `STATE_READY`, and adds an in-playback left-side `RecyclerView` channel overlay drawer (opened with OK/Enter/Left/Menu, closed with Back/Right) while keeping Up/Down channel zapping.
- **VOD endpoint verification (`sources.json`):**
  - Verified live HTTP 200 JSON responses for KKPhim (`phimapi.com`), NguonC primary (`phim.nguonc.com`) + mirror (`nguonc.com` with same slug), and Phim4K (`vsmov.com`). No unverified mirrors were added.
- **Build & test status (local environment: Windows 11, OpenJDK 17.0.20.1, Gradle 8.9, Android SDK NOT installed):**
  - `./gradlew testDebugUnitTest` & `./gradlew assembleDebug`: **FAILED (environment error)** — `SDK location not found` (`ANDROID_HOME` / `local.properties` not configured and no Android SDK installed on host).
  - Standalone JDK 17 + JUnit 4.13.2 execution of pure-Java tests (`VodFailoverPolicyTest`, `VodDetailFallbackPolicyTest`, `StartupWatchdogPolicyTest`, `PlaybackEndTest`, `TvLayoutMetricsTest`, `TvUiPolicyTest`): **PASS (29/29 tests)**.
  - Android-dependent unit tests (`LiveTvParserTest`, `EpisodeGroupingTest`, `SkipRangesTest`) and APK compilation (`assembleDebug`) have **not** been executed yet and require an Android SDK 34 environment.
- **Remaining limitations & Android TV device checks needed:**
  - Run `./gradlew testDebugUnitTest` and `./gradlew assembleDebug` in an environment with Android SDK 34 installed.
  - Verify on a real Android TV device: Home Live TV/VOD separation, D-pad focus, VOD startup watchdog timeout failover on slow/dead streams, manual Retry/server selection, episode completion & watch history, and Live TV local M3U/JSON import + channel zapping.
