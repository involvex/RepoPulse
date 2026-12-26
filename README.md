# RepoPulse

Watchlist-first discovery, GitHub Actions CI monitoring, offline caching, and quick-glance widgets for GitHub repos and npm packages.

## CI

Pushes to `main` and pull requests run [`.github/workflows/ci.yml`](.github/workflows/ci.yml): unit tests and a debug APK.

## Releases

[`.github/workflows/release.yml`](.github/workflows/release.yml) builds a debug APK and publishes a GitHub Release when a tag is pushed, or when the workflow is dispatched. No upload-key secrets are required.

Dispatch from **Actions → Release → Run workflow**. Enter a tag such as `v1.0.0` when running from a branch.

The APK is signed with the committed `debug.keystore`, so later GitHub debug builds can update an existing install. The tag (`v1.2.3` or `1.2.3`) becomes the APK `versionName`; `versionCode` is derived from major/minor/patch.
