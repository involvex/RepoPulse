# RepoPulse

Watchlist-first discovery, GitHub Actions CI monitoring, offline caching, and quick-glance widgets for GitHub repos, topics, and npm packages.

## Features

- **Watchlist** for GitHub repositories (`gh:owner/repo`), npm packages (`npm:package`), and GitHub topics (`topic:slug`)
- **Share-to-watch** from the Android share sheet, plus launcher shortcuts for Sync all and Discover
- **Discover** trending GitHub repos and npm packages, with filters, Load more paging, and offline search against the local cache
- **Item detail** with CI runs, npm download trends, topic feeds, and cached GitHub release notes
- **CI dashboard** for watched GitHub repositories, including workflow re-runs when a token is saved and a jobs/failed-step breakdown on each run
- **Stars** news for starred repositories and GitHub star lists when the CI tab is hidden, with Load more for later pages
- **Alerts** and notifications for CI failures, recoveries, new releases, and topic feed updates
- **Home-screen widgets** for CI health, the watchlist, trending npm packages, and recent updates
- **Backup and restore** of the watchlist, saved filters, and non-secret settings as versioned JSON, via clipboard or a file you pick. The GitHub token is never included in a backup
- **German UI** for navigation, Watchlist, Discover, and Settings when the device language is German. CI, Stars, item detail, and alerts still use English copy

## GitHub identity

Public GitHub and npm APIs work without credentials, at GitHub's unauthenticated rate limit.

- Save a GitHub personal access token in Settings for private repos, a higher rate limit, and workflow re-runs. The token is stored encrypted on device and is excluded from Android backup because the Keystore key cannot be restored.
- Save a GitHub username to load public starred repositories without a token.
- Star lists require GraphQL (`viewer.lists` / `user.lists`) and a token for the signed-in user.

When the CI tab is hidden in Settings, the third destination becomes Stars. CI alerts and widgets stay enabled.

## Build

Java 21 is required for Robolectric SDK 36 unit tests.

```
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
```

## CI

Pushes to `main` and pull requests run [`.github/workflows/ci.yml`](.github/workflows/ci.yml): unit tests and a debug APK.

## Releases

Cut a release from a clean `main` checkout with [`release.ps1`](release.ps1). The script writes the target `versionName` / `versionCode` fallbacks in [`app/build.gradle.kts`](app/build.gradle.kts) (CI still overrides them from the tag), adds a [`CHANGELOG.md`](CHANGELOG.md) section from Conventional Commits since the previous tag, commits, creates an annotated `v`-prefixed tag that matches that version, and pushes `main` plus the tag.

```
.\release.ps1 -DryRun
.\release.ps1 -Bump Minor
.\release.ps1 -Version 1.2.0
```

`-DryRun` prints the planned version, gradle diff, and changelog without writing, committing, tagging, or pushing. Tests run unless you pass `-SkipTests`.

[`.github/workflows/release.yml`](.github/workflows/release.yml) builds a debug APK and publishes a GitHub Release when a tag is pushed, or when the workflow is dispatched. The GitHub Release body is the matching `CHANGELOG.md` section when present. No upload-key secrets are required.

Dispatch from **Actions → Release → Run workflow**. Enter a tag such as `v1.0.0` when running from a branch.

The APK is signed with the committed `debug.keystore`, so later GitHub debug builds can update an existing install. The tag (`v1.2.3` or `1.2.3`) becomes the APK `versionName`; `versionCode` is derived from major/minor/patch.
