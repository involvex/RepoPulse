# AGENTS.md

## Commands
- Unit tests: `.\gradlew.bat :app:testDebugUnitTest` (Java 21 required for Robolectric SDK 36)
- Debug APK: `.\gradlew.bat :app:assembleDebug`
- Combined: `.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug`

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

## Current work
- Topics on the watchlist, optional CI tab, and Stars/Lists news tab

## Learned preferences
- Do not run adb install/start from agent sessions; the user installs on device

## Learned workspace facts
- Package `dev.involvex`, applicationId `dev.involvex.repopulse`
- GitHub PAT stored encrypted in DataStore; public stars can use a saved username
