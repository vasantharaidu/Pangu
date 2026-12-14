# Pangu Android versioning

The Android version is maintained in the repository-root `version.properties` file.

- `VERSION_CODE` must increase for every published Android update. Never reuse or decrease it.
- `VERSION_NAME` follows `MAJOR.MINOR.PATCH` and must increase for every public release.
- Keep the GitHub release tag in `Pangu-Downloads` aligned with `VERSION_NAME`, prefixed with `v` (for example, `v1.0.18`).
- Build and test the APK before publishing a release. Do not publish a debug APK as a production release unless it is intentionally signed with the same certificate as the installed app.
- Android only accepts an in-place APK update when the package name and signing certificate match. Otherwise, Android rejects the update; do not ask users to uninstall because that can risk local data.

The Profile > App Updates screen checks Google Play for Play Store installations. For APK installations, it checks the latest release in the separate `Pangu-Downloads` repository and opens that release page when a newer version is available. Android still requires the user to confirm installation of an APK downloaded outside Google Play.
