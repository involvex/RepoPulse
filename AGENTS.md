# AGENTS.md

## Commands
- Unit tests: `.\gradlew.bat :app:testDebugUnitTest` (Java 21 required for Robolectric SDK 36)
- Debug APK: `.\gradlew.bat :app:assembleDebug`
- Combined: `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug`
- GitHub CI: `.github/workflows/ci.yml` (PRs, `main`, dispatch)
- GitHub Release: `.github/workflows/release.yml` (tag push or dispatch; publishes a debug APK)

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
- GitHub REST in `GitHubApiService`; star lists use GraphQL (`GitHubGraphQlClient`)

## Gotchas
- Room uses destructive fallback; schema version is 4 after stars cache fields
- Star lists have no REST API; GraphQL `viewer.lists` / `user.lists` is required
- Hiding the CI tab swaps the third destination to Stars; CI alerts and widgets stay enabled
- `org.json` unit tests need Robolectric; JVM stubs are not mocked
- Default `JAVA_HOME` on this machine may be Java 17; Robolectric SDK 36 needs Java 21
- `debug.keystore` is committed so CI and GitHub debug releases share one signature
- Release signing uses `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`, optional `KEY_ALIAS` (default `upload`)
- GitHub Releases currently publish `assembleDebug` APKs and do not need upload-key secrets
- CI injects `VERSION_NAME` / `VERSION_CODE` from the release tag
- Dependabot Maven alerts on `settings.gradle.kts` are AGP/UTP/Robolectric build transitives; patched versions are forced in `gradle/dependabot-overrides.gradle.kts`

## Current work
- See `ROADMAP.md` for the next items under `## Now`.
- v1.0.1 leftovers are merged on `main` (cached release notes, Stars GraphQL variables, background Stars refresh, topic-aware widgets, README); GitHub CI and tag/dispatch release workflows are in place. Publish v1.0.1 from the Release workflow.

## Learned preferences
- Do not run adb install/start from agent sessions; the user installs on device

## Learned workspace facts
- Package `dev.involvex`, applicationId `dev.involvex.repopulse`
- GitHub PAT stored encrypted in DataStore; public stars can use a saved username
- GitHub release notes cache in Room `release_notes` for watched repos; item detail reads that cache offline
- Background sync refreshes Stars when a token or GitHub username is saved
- GitHub dependency submission (`gradle/actions/setup-gradle`) graphs plugin, UTP, and unit-test classpaths, which is why those transitives appear as Dependabot alerts
