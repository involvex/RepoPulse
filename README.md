# RepoPulse

Watchlist-first discovery, GitHub Actions CI monitoring, offline caching, and quick-glance widgets for GitHub repos, topics, and npm packages.

## Download and installation

1. Open the [latest GitHub Release](https://github.com/involvex/RepoPulse/releases/latest) (or browse [all releases](https://github.com/involvex/RepoPulse/releases)).
2. Download the APK asset for the version you want: `RepoPulse-<version>.apk` for a signed release build. Older fallback assets end in `-debug.apk`.
3. Open the downloaded APK on your Android device. If Android blocks the install, allow installs from your browser or file manager (Android Settings → Apps → Special app access → Install unknown apps) and try again.
4. Tap **Install**, then open RepoPulse. No account is required; optionally save a GitHub token or username in Settings for private repos, higher rate limits, Stars lists, and workflow re-runs.

### Upgrading from a debug build to a signed release

Debug APKs and signed release APKs use different signing keys, so Android cannot update a debug install in place with a signed release APK.

1. In the debug build, open **Settings → Backup** and export a backup (file or clipboard). The GitHub token is never included in a backup; re-add it after the switch.
2. Uninstall the debug build.
3. Install the signed release APK from GitHub Releases and restore your backup if you exported one.

Later signed releases use the same signing key and update in place as normal upgrades. Local database upgrades also keep your data: Room now migrates the on-device database in place instead of recreating it.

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
.\gradlew.bat :app:assembleRelease
```

Release builds minify and shrink resources with R8. Without release signing secrets, `assembleRelease` produces an unsigned APK. To smoke-test a minified build on device, sign it with the committed debug keystore:

```
$env:KEYSTORE_PATH = "debug.keystore"
$env:STORE_PASSWORD = "android"
$env:KEY_PASSWORD = "android"
$env:KEY_ALIAS = "androiddebugkey"
.\gradlew.bat :app:assembleRelease
```

That debug-signed minified APK updates an existing debug install in place. It does not match the future upload-key signed release.

## CI

Pushes to `main` and pull requests run [`.github/workflows/ci.yml`](.github/workflows/ci.yml): unit tests, a debug APK, and an unsigned minified release APK. CI also uploads the R8 `mapping.txt` so release stack traces can be deobfuscated.

## Releases

Cut a release from a clean `main` checkout with [`release.ps1`](release.ps1). The script writes the target `versionName` / `versionCode` fallbacks in [`app/build.gradle.kts`](app/build.gradle.kts) (CI still overrides them from the tag), adds a [`CHANGELOG.md`](CHANGELOG.md) section from Conventional Commits since the previous tag, commits, creates an annotated `v`-prefixed tag that matches that version, and pushes `main` plus the tag.

```
.\release.ps1 -DryRun
.\release.ps1 -Bump Minor
.\release.ps1 -Version 1.2.0
```

`-DryRun` prints the planned version, gradle diff, and changelog without writing, committing, tagging, or pushing. Tests run unless you pass `-SkipTests`.

[`.github/workflows/release.yml`](.github/workflows/release.yml) publishes a GitHub Release when a tag is pushed, or when the workflow is dispatched. The GitHub Release body is the matching `CHANGELOG.md` section when present.

When the release signing secrets are configured (see below), the workflow builds `:app:assembleRelease`, verifies the APK with `apksigner`, and publishes `RepoPulse-<tag>.apk`. Without those secrets it falls back to the debug APK signed with the committed `debug.keystore` and warns in the run log, so releases keep working before the secrets exist. Local and CI builds without secrets are unaffected: release signing in [`app/build.gradle.kts`](app/build.gradle.kts) stays unsigned unless a keystore path and both passwords are provided (`KEYSTORE_PATH` / `STORE_PASSWORD` / `KEY_PASSWORD` / `KEY_ALIAS`, or the `ANDROID_*` aliases).

Dispatch from **Actions → Release → Run workflow**. Enter a tag such as `v1.0.0` when running from a branch.

The tag (`v1.2.3` or `1.2.3`) becomes the APK `versionName`; `versionCode` is derived from major/minor/patch.

### Maintainers: release signing secrets

Create these repository secrets in GitHub (**Settings → Secrets and variables → Actions**) to publish signed release APKs:

- `ANDROID_KEYSTORE_BASE64` — base64-encoded upload keystore (`.jks`)
- `ANDROID_KEYSTORE_PASSWORD` — keystore password
- `ANDROID_KEY_ALIAS` — key alias inside the keystore (the build falls back to `upload`)
- `ANDROID_KEY_PASSWORD` — password for that key

Encode the keystore without line breaks, for example with `base64 -w 0 upload-key.jks` on Linux/macOS. Keep the keystore file and passwords safe: losing them means future signed releases can no longer update existing installs. Existing debug installs must switch once via the backup-and-reinstall steps under [Download and installation](#upgrading-from-a-debug-build-to-a-signed-release).

## License

MIT — see [`LICENSE`](LICENSE).
