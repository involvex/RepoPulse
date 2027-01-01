# AGENTS.md

## Commands
- Unit tests: `.\gradlew.bat :app:testDebugUnitTest` (Java 21 required for Robolectric SDK 36)
- Debug APK: `.\gradlew.bat :app:assembleDebug`
- Combined: `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug`
- Minified release APK: `.\gradlew.bat :app:assembleRelease`
- GitHub CI: `.github/workflows/ci.yml` (PRs, `main`, dispatch)
- GitHub Release: `.github/workflows/release.yml` (tag push or dispatch; publishes a signed release APK when the `ANDROID_*` signing secrets are set, otherwise a debug APK fallback)
- Release cut: `.\release.ps1 -Bump Minor` or `.\release.ps1 -Version 1.2.0` (`-DryRun` / `-SkipTests`; tags match `app/build.gradle.kts` versionName)

## Layout
- Single Android module in `app/`
- UI: `app/src/main/java/dev/involvex/ui/`
- Data/Room/network: `app/src/main/java/dev/involvex/data/`
- Background sync: `app/src/main/java/dev/involvex/work/`
- Widgets: `app/src/main/java/dev/involvex/widget/`

## Conventions
- Manual DI in `RepoPulseApp`; one `RepoPulseViewModel`
- Watchlist ids: `gh:owner/repo`, `npm:package`, `topic:slug`
- Discover/star feeds cache in Room `discover_cache` by `cacheKey`
- Discover and Stars load-more append later pages under the same cache key; pull-to-refresh and `SyncWorker` still replace page 1
- GitHub REST in `GitHubApiService`; star lists use GraphQL (`GitHubGraphQlClient`)
- `ApiClientFactory` REST base URLs and the GraphQL endpoint default to production hosts and can be overridden in tests
- Share, shortcut, and notification launches all go through `LaunchIntentParser` on `MainActivity`
- Backup JSON is version 2 (`items`, `savedFilters`, allowlisted non-secret `preferences`); v1 payloads with only `items` still import

## Gotchas
- Room schema version is 4 with explicit migrations in `Migrations.kt` (1→2 pending-watch queue, 2→3 release notes, 3→4 discover-cache stars fields); there is no destructive fallback, so upgrades keep local data. Exported schemas 1–4 live in `app/schemas`; debug unit tests copy them into generated debug assets because Robolectric reads `mergeDebugAssets`. Migration coverage is `RoomMigrationTest`
- Star lists have no REST API; GraphQL `viewer.lists` / `user.lists` is required
- Hiding the CI tab swaps the third destination to Stars; CI alerts and widgets stay enabled
- `org.json` unit tests need Robolectric; JVM stubs are not mocked
- Robolectric does not provide `AndroidKeyStore`; token encrypt/decrypt round-trips need a device, while restore tests can seed undecryptable ciphertext
- Default `JAVA_HOME` on this machine may be Java 17; Robolectric SDK 36 needs Java 21
- `debug.keystore` is committed so CI and GitHub debug releases share one signature
- Release signing uses `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`, optional `KEY_ALIAS` (default `upload`), with `ANDROID_KEYSTORE_PATH` / `ANDROID_KEYSTORE_PASSWORD` / `ANDROID_KEY_PASSWORD` / `ANDROID_KEY_ALIAS` accepted as aliases; without a keystore file plus both passwords the release build type stays unsigned so local/CI builds do not break
- GitHub Releases publish a signed `:app:assembleRelease` APK (verified with `apksigner`) when `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD` secrets are set, and fall back to the debug APK with a warning otherwise. Debug installs cannot update in place to a signed release (different signature); testers must export a backup and reinstall once
- CI injects `VERSION_NAME` / `VERSION_CODE` from the release tag
- Dependabot Maven alerts on `settings.gradle.kts` are AGP/UTP/Robolectric build transitives; patched versions are forced in `gradle/dependabot-overrides.gradle.kts`
- Unmatched share text is ignored; `MainActivity` is `singleTop`, so shares and shortcuts also arrive in `onNewIntent`
- CI jobs load when the run sheet opens and are not cached in Room; rate-limit and network errors stay on the sheet
- Backup export never writes token cipher, IV, or username; Robolectric restore tests seed undecryptable ciphertext and assert those values are absent from the JSON
- Release builds minify with R8 (`isMinifyEnabled` + `isShrinkResources`). CI runs unsigned `:app:assembleRelease` and uploads `mapping.txt`. A debug-signed minified APK for device smoke uses `KEYSTORE_PATH=debug.keystore`, `STORE_PASSWORD=android`, `KEY_PASSWORD=android`, `KEY_ALIAS=androiddebugkey`. GitHub Releases stay on the debug fallback until the `ANDROID_*` secrets are set

## Current work
- See `ROADMAP.md` for the next items under `## Now`.
- R8 minified release build is on `cursor/r8-minified-release-77f3`.

## Learned preferences
- Do not run adb install/start from agent sessions; the user installs on device

## Learned workspace facts
- Package `dev.involvex`, applicationId `dev.involvex.repopulse`
- GitHub PAT stored encrypted in DataStore; public stars can use a saved username
- Token DataStore `repopulse_prefs` is excluded from backup; undecryptable restored tokens are cleared on read
- GitHub release notes cache in Room `release_notes` for watched repos; item detail reads that cache offline
- Release history is fetched only when the cache is empty or `getLatestRelease` reports a new tag
- Background sync refreshes Stars when a token or GitHub username is saved
- GitHub dependency submission (`gradle/actions/setup-gradle`) graphs plugin, UTP, and unit-test classpaths, which is why those transitives appear as Dependabot alerts
- v2 backups restore saved filters by content match and apply only allowlisted preference keys; `version > 2` is rejected before any database write
- Settings file backup uses SAF `CreateDocument`/`OpenDocument` beside the existing clipboard export/import dialogs
- Watchlist, Discover, Settings, shared chrome, and leftover `MainActivity` titles read `strings.xml`; German lives in `values-de`. CI, Stars, item detail, and alerts still hardcode English. Keep `testTag`s and default English copy stable when extracting more screens
