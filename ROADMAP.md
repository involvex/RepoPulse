# Roadmap

**Last reviewed:** 2026-12-30 · **Open GitHub issues:** none · **Baseline:** 20 unit tests green (`:app:testDebugUnitTest`, JDK 21)

## Now

- [ ] **Release history on the existing `release_notes` table** (S–M) — `ReleaseNoteEntity`, `ReleaseNoteDao`, `GitHubReleaseDto` and `GitHubApiService.getReleases(perPage = 10)` already exist but are unused. Save the latest release during `fetchAndSaveGitHubRepoWithAlerts()`, fetch the 10-item history only when the latest tag changes (rate-limit aware), expose `observeNotesForItem`, render release cards in `ItemDetailScreen` under the existing "Latest Release" card. · verify: mapping/upsert unit test + Compose test; `:app:testDebugUnitTest :app:assembleDebug`
- [ ] **Backup rules + token restore hardening** (S) — `AndroidManifest` has `allowBackup="true"` while `res/xml/backup_rules.xml` and `data_extraction_rules.xml` are still commented templates. `TokenCrypto` uses a non-exportable Android Keystore key, so a restored `token_cipher`/`token_iv` cannot decrypt while `PreferencesManager` still reports `hasToken = true`. Exclude the token keys (or DataStore) from cloud backup/device transfer and clear undecryptable token state on read. · verify: Robolectric `PreferencesManager` test; `:app:testDebugUnitTest`
- [ ] **Share-to-watch + launcher shortcuts** (S) — `MainActivity` only handles `MAIN/LAUNCHER`; `openAddDialog()` and the input parsers in `RepoPulseRepository` already exist. Add an `ACTION_SEND` (`text/plain`) intent filter that extracts `github.com/owner/repo` / `npmjs.com/package/<name>` / raw input and prefills the Add dialog, plus `res/xml/shortcuts.xml` for Sync all and Discover using existing ViewModel actions. · verify: parser unit tests + Robolectric intent test; `:app:assembleDebug`
- [ ] **Load more in Discover (GitHub + npm)** (M) — `searchRepositories(perPage = 30)` has no `page`, `searchPackages(size)` has no `from`; `discoverGitHub()`/`discoverNpm()` replace the cache key each time. Append subsequent pages under the same cache key without deleting earlier pages, add `loadMoreDiscover()` in the ViewModel and a list footer in `DiscoverScreen`; keep offline cache behaviour unchanged. · verify: repository page-merge/dedupe test (MockWebServer or fake service) + Compose footer test
- [ ] **Load more in Stars & Lists (GraphQL cursors)** (M) — `GitHubGraphQl.kt` hardcodes `starredRepositories(first: 30)`, `lists(first: 32)`, `items(first: 50)` with no `pageInfo`/`after`; the REST fallbacks already accept `page`. Add `pageInfo { hasNextPage endCursor }`, carry cursors through `StarsGraphQlPayload`, append pages in `refreshStarredNews()` / `refreshStarListItems()`, add "Load more" in `StarsScreen`. · verify: extend `GitHubGraphQlParserTest` with cursor fixtures; `:app:testDebugUnitTest`
- [ ] **CI run jobs & failed-step breakdown** (S–M) — `WorkflowRunDetailSheet` shows run metadata only; no jobs call exists. Add `GET repos/{owner}/{repo}/actions/runs/{runId}/jobs` (`jobs[].name/conclusion/steps[]`), DTO + repository method, load on sheet open, list failed steps and counts, keep "open on GitHub". · verify: Moshi parse test with sample jobs JSON + Compose test
- [ ] **Test seams + first repository/DAO/Compose suites** (M, enabler) — only 20 tests, none touching Room, the repository, ViewModel or UI. Make `ApiClientFactory` base URLs configurable (or extract interfaces), add `mockwebserver`/`room-testing` test deps, in-memory Room DAO tests, sync/alert/release-alert tests, and Robolectric Compose tests using existing `testTag`s (Add dialog, watchlist empty state, settings theme switch). · verify: `:app:testDebugUnitTest`
- [ ] **Build hygiene: drop unused deps/plugins** (S) — `app/build.gradle.kts` / `libs.versions.toml` declare firebase, camera, play-services-location, accompanist-permissions, coil and logging-interceptor with zero code usage; `google-services` runs with no `google-services.json`; `secrets` only reads a GEMINI placeholder `.env.example`. Remove after `rg` confirmation. · verify: `:app:testDebugUnitTest :app:assembleDebug` + merged manifest diff

## Next

- [ ] **Localization foundation** (M–L) — `strings.xml` has 24 entries while screens hardcode most copy (`MainActivity`, `WatchlistScreen`, `DiscoverScreen`, `SettingsScreen`, …). Extract navigation/watchlist/discover/settings strings first, add `values-de`, keep `testTag`s stable. · verify: `:app:assembleDebug` + Compose tests
- [ ] **Versioned backup/restore v2 with SAF file picker** (M) — `exportWatchlistJson()`/`importWatchlistJson()` cover watchlist only; `SettingsScreen` dialogs are clipboard-only. Add a versioned JSON envelope including saved filters + non-secret prefs, keep v1 imports working, add `CreateDocument`/`OpenDocument` save/load buttons beside clipboard. · verify: round-trip unit tests
- [ ] **Room schema export + real migrations** (M) — `RepoPulseDatabase` is `version = 4`, `exportSchema = false`, `fallbackToDestructiveMigration(dropAllTables = true)`. Enable KSP schema output and commit the v4 schema, add `room-testing`, write explicit migration for the next schema bump and stop destructive fallback. · verify: migration test (Robolectric, else `androidTest`)
- [ ] **Signed release pipeline in `release.yml`** (M, needs repo secrets) — `signingConfigs.release` already reads `KEYSTORE_PATH`/`STORE_PASSWORD`/`KEY_PASSWORD`/`KEY_ALIAS`, but the workflow only builds and publishes the debug APK. When secrets exist: decode base64 keystore, run `:app:assembleRelease`, `apksigner verify`, publish `RepoPulse-<tag>.apk`; otherwise keep the current debug path. Update README + AGENTS.md. · verify: release workflow run + artifact signature check
- [ ] **R8 minified release build** (M) — `isMinifyEnabled = false` today. Enable R8 + resource shrinking with keep rules for Retrofit/Moshi/Glance/WorkManager receivers; depends on the signed release item. · verify: `:app:assembleRelease`, then smoke-test on device

## Later

- [ ] **GitHub Issues/PR inbox** (L) — assigned/review-requested issues and PRs via token-backed API, new Room entity + cached feed + alert channel, behind a settings toggle like CI/Stars.
- [ ] **Failed-step log preview** (M–L) — authenticated jobs/logs download with truncation; larger payload and token-scope risk.
- [ ] **F-Droid readiness** (M, gated) — only after dep cleanup + signed release: fastlane/metadata, reproducible build notes; do not open the submission before release flow is stable.
- [ ] **Baseline Profile for startup/scroll** (M) — needs a macrobenchmark module and a physical device.

## Done

- [x] Watchlist for GitHub repos, npm packages and GitHub topics; pinned/notification toggles, saved filters.
- [x] Offline pending-watch queue auto-flushed when connectivity returns.
- [x] Discover for GitHub + npm with filters and offline Room cache/search.
- [x] GitHub Actions CI dashboard with status derivation and workflow rerun (token).
- [x] Stars & Lists tab (GraphQL, REST fallback, cached offline; swaps with CI tab).
- [x] Four Glance widgets: CI pulse, watchlist, daily trending npm, repo updates.
- [x] In-app alert center + grouped notifications (CI failure/recovery, new release, topic update).
- [x] Themes OLED Dark / System / Dynamic; Keystore-encrypted token; rate-limit tracking.
- [x] Watchlist JSON export/import, cache clear, CI + debug release workflows.
