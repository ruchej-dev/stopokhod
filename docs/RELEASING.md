# Releasing Stopokhod

The single source of the app version is [`version.properties`](../version.properties)
(`versionCode` is monotonic and never reused, `versionName` is `MAJOR.MINOR.PATCH`).
Every release must have a matching `## [<versionName>] - YYYY-MM-DD` section in
[`CHANGELOG.md`](../CHANGELOG.md); the release notes are extracted from it.

## Local release pipeline

Prerequisites: JDK 17 toolchain, Android SDK, and a local `keystore.properties` +
`release.keystore` (both git-ignored).

1. Add the `## [X.Y.Z] - YYYY-MM-DD` section to `CHANGELOG.md` (English).
2. Optionally update `docs/play/release-notes-ru.md` and the Play materials in `docs/play/`.
3. Run the release script:

   ```bash
   tools/make_release.sh X.Y.Z
   ```

   The script:
   - increments `versionCode` and sets `versionName` in `version.properties`
     (restores the file if anything fails);
   - runs the full quality gate (`testDebugUnitTest`, `:core:model:test`, `lintDebug`,
     `detekt`, `spotlessCheck`, `verifyRoborazziDebug`, the Kover thresholds);
   - builds the signed release APK and AAB (`assembleRelease`, `bundleRelease`);
   - stages `dist/stopokhod-X.Y.Z-release.apk`, `dist/stopokhod-X.Y.Z-release.aab`,
     `dist/stopokhod-X.Y.Z-mapping.txt` and `dist/stopokhod-X.Y.Z-release-notes.md`.
4. Commit `version.properties`, `CHANGELOG.md` and the release notes.
5. Tag and push:

   ```bash
   git tag vX.Y.Z
   git push origin vX.Y.Z
   ```

The tag triggers the **Release** GitHub Actions workflow (`.github/workflows/release.yml`),
which verifies that the tag matches `versionName`, runs the same quality gates, rebuilds the
signed artifacts from the repository secrets, and publishes a GitHub Release with the APK, AAB,
R8 mapping and the changelog section as release notes.

## GitHub Actions signing secrets

Configure these repository secrets (Settings → Secrets and variables → Actions):

| Secret | Value |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | `base64 -w0 release.keystore` |
| `RELEASE_STORE_PASSWORD` | `storePassword` from `keystore.properties` |
| `RELEASE_KEY_ALIAS` | `keyAlias` from `keystore.properties` |
| `RELEASE_KEY_PASSWORD` | `keyPassword` from `keystore.properties` |

The workflow writes `release.keystore` and `keystore.properties` only inside the runner; secrets
are never committed. Forks and pull requests do not run the release workflow.

## Google Play

The GitHub Release is the public distribution channel for now. Play Console uploads stay
manual: upload `dist/stopokhod-X.Y.Z-release.aab` to the internal track and follow
[`docs/play/release-checklist.md`](play/release-checklist.md).

## In-app update check

Settings → About shows the installed version (`versionName (versionCode)`) and has a
**Check for updates** button. It performs one HTTPS `GET` to
`https://api.github.com/repos/ruchej-dev/stopokhod/releases/latest`, compares the release
`tag_name` with the installed `versionName` and offers to open the release page when a newer
semantic version exists.

- The check runs only on explicit tap; there is no background polling and no automatic
  network traffic.
- No step data, settings or identifiers are sent; the request only carries a
  `User-Agent: Stopokhod/<version>` header as GitHub requires.
- The repository must be public and have GitHub Releases for the check to succeed; a 404 or
  network error is shown as a visible error message, never silently ignored.
- Future Play builds can switch the same `UpdateChecker` interface to Play In-App Updates
  without touching the settings screen.
