# Roadmap

**Last reviewed:** 2026-12-31 · **Open GitHub issues:** none · **Baseline:** 72 unit tests green (`:app:testDebugUnitTest`, JDK 21)

## Now

(none)

## Next

- [ ] **GitHub Issues/PR inbox** (L) — assigned/review-requested issues and PRs via token-backed API, new Room entity + cached feed + alert channel, behind a settings toggle like CI/Stars.

## Later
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
- [x] Cached GitHub release history on `release_notes`; item detail reads the cache offline. History is refetched only when the cache is empty or the latest tag changes.
- [x] Backup rules exclude the token DataStore; undecryptable restored tokens are cleared so `hasToken` stays false.
- [x] Unused `logging-interceptor`, `google-services`, and `secrets` plugin wiring removed.
- [x] Load more in Discover for GitHub and npm; later pages append under the same cache key.
- [x] Load more in Stars & Lists with GraphQL cursors; background sync still replaces the first page only.
- [x] Share-to-watch from `ACTION_SEND` text, plus launcher shortcuts for Sync all and Discover.
- [x] CI run jobs and failed-step breakdown on the workflow run sheet.
- [x] Test seams: configurable API base URLs, MockWebServer/Room DAO/Compose suites, and exported v4 Room schema (60 unit tests).
- [x] Versioned backup/restore v2 with SAF file picker: watchlist, saved filters, and non-secret prefs; v1 clipboard imports still work; GitHub token is never exported.
- [x] Localization foundation for navigation, Watchlist, Discover, and Settings: English default plus `values-de`, stable `testTag`s. CI, Stars, item detail, and alerts still use hardcoded English.
- [x] Explicit Room migrations 1→2→3→4 in `Migrations.kt` (no destructive fallback); exported schemas 1–4 under `app/schemas` with Robolectric `RoomMigrationTest` coverage, so schema upgrades keep local data.
- [x] Signed release pipeline in `release.yml`: decode `ANDROID_KEYSTORE_BASE64`, run `:app:assembleRelease`, verify with `apksigner`, publish `RepoPulse-<tag>.apk`; debug APK fallback with a warning when the `ANDROID_*` secrets are absent, and opt-in Gradle signing so local/CI builds without secrets keep working.
- [x] MIT `LICENSE` and a README download/install entry (GitHub Releases, one-time backup-and-reinstall when existing debug testers switch to a signed release).
- [x] R8 minified release build: `isMinifyEnabled` and `isShrinkResources` with keep rules for Retrofit/Moshi/Glance/WorkManager. CI assembles unsigned `:app:assembleRelease` and uploads `mapping.txt`. GitHub Releases still publish the debug-fallback APK until the `ANDROID_*` signing secrets are set; signed minified APKs ship automatically once those secrets exist. Device smoke of a minified APK uses the committed debug keystore.
