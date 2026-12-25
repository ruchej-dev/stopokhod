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

## Dependency downloads in CI

Shared GitHub Actions runners sometimes get `HTTP 429 Too Many Requests` from Maven Central
(`repo.maven.apache.org`) when Gradle resolves a newly added dependency. The build is configured
to survive this:

- `gradle.properties` sets `systemProp.org.gradle.internal.repository.max.tentatives=7` and
  `systemProp.org.gradle.internal.repository.initial.backoff=3000`, so Gradle retries remote
  repository requests with exponential backoff;
- `settings.gradle.kts` adds Google's Maven Central mirror
  (`https://maven-central.storage-download.googleapis.com/maven2/`) as a fallback repository for
  both plugins and dependencies.

Do not mask this class of failure with `continue-on-error`, a workflow-level retry loop or a blind
"re-run failed jobs": a red `Quality gates` job with 429 in the log means those settings regressed.
Fix the resolution path and keep the gates strict.

## Self-hosted F-Droid repository

The official F-Droid main repository requires a free-software license; the Stopokhod
Non-Commercial License does not qualify. Instead, the app is published in its own F-Droid
repository hosted on GitHub Pages from the separate
[`ruchej-dev/stopokhod-fdroid`](https://github.com/ruchej-dev/stopokhod-fdroid) repository:

- Repository URL: `https://ruchej-dev.github.io/stopokhod-fdroid/fdroid/repo`
- Repository signing key SHA-256:
  `CBA0D532D307D3354AAD2907AF3883EA16490626FFE453F4EFDF9E3B14C4DA64`
- The APK is the same signed release APK attached to the GitHub Release, served through an
  F-Droid index signed with a separate repository key.
- After publishing a Stopokhod release, update the repository by running the **Update F-Droid
  repo** workflow in `stopokhod-fdroid` with the released version, or locally from a clone of
  that repository with `tools/update-repo.sh X.Y.Z` (see its `README.md`).
- The repository keystore and password live in the `stopokhod-fdroid` repository secrets
  (`FDROID_KEYSTORE_BASE64`, `FDROID_KEYSTORE_PASSWORD`) and in the author's offline backup;
  never commit them. Losing the key means a new repository fingerprint and users must re-add
  the repository.

## RuStore

Publishing to RuStore is automated after a successful GitHub release. One-time setup:

1. Create the app in RuStore Console and publish the first version manually (the API can create
   updates only for an app that already has an active version). Complete the app signing key
   upload (PEPK ZIP + upload certificate PEM) if you plan to upload AAB.
2. Create a RuStore API key: **Company/Developer → API RuStore → Create key**; select the app
   `com.stopokhod.app` and the **Upload and publish apps** methods (create/edit draft, upload
   APK/AAB, icon, screenshots, version status/detail, commit for moderation, publish settings,
   manual publish, delete draft).
3. Add repository secrets `RUSTORE_KEY_ID` and `RUSTORE_PRIVATE_KEY` (the private key is shown
   once when the key is generated).
4. Optional: add a repository variable `RUSTORE_FORMAT` with `aab` if you want to upload
   `stopokhod-X.Y.Z-release.aab` instead of the signed release APK. The default is `apk`; AAB
   requires the RuStore app signing key uploaded through PEPK first.

After that, every successful `release` job runs the `rustore` job in `.github/workflows/release.yml`:

- generates a JWE token from `RUSTORE_PRIVATE_KEY` via `POST /public/auth/` (valid 900 s);
  the API host `public-api-m.rustore.ru` uses a certificate chain from the Russian Trusted Root CA
  (not in the default certifi bundle), so `tools/rustore_publish.py` verifies TLS against a bundle
  built from certifi plus `tools/certs/russian_trusted_root_ca.pem` — never disable verification;
- skips the run when the same `versionCode` is already active or under moderation, or reuses an
  existing `DRAFT` (idempotent on re-runs);
- creates a draft with `whatsNew` from `docs/play/release-notes-ru.md` and `publishType:
  INSTANTLY` (RuStore publishes automatically after moderation);
- uploads the release APK or AAB, icon `docs/icons/01-warm_512.png` and the 9:16 screenshots from
  `docs/play/rustore/ru/`;
- commits the draft to moderation (`priorityUpdate=0`) and prints the `versionId` and status.

The API key needs the upload/publishing methods listed above; runtime tests live in
`python3 tools/test_rustore_publish.py` (run in CI and before publication). The script is
`tools/rustore_publish.py`.

## Google Play

The GitHub Release is the public distribution channel for now. Play Console uploads stay
manual: upload `dist/stopokhod-X.Y.Z-release.aab` to the internal track and follow
[`docs/play/release-checklist.md`](play/release-checklist.md).

## Telegram announcement

After a successful release the `Release` workflow posts one message to the Telegram group
(`announce` job, `needs: release`):

- the post is a photo message with [`docs/social-preview.png`](../docs/social-preview.png) and a
  plain-text caption rendered from `tools/telegram/message.ru.md` by
  `tools/telegram/render.py <version> <owner/repo>`;
- the caption contains the version, the short Russian "what's new" from
  [`docs/play/release-notes-ru.md`](play/release-notes-ru.md) (its `# Что нового — X.Y.Z` section
  must exist for the version), the direct download link to
  `stopokhod-X.Y.Z-release.apk`, the GitHub release link and the releases list;
- the Telegram photo caption limit is 1024 characters. `tools/telegram/render.py` owns the limit:
  when the full "what's new" list does not fit it keeps complete bullets and appends
  `… Полный список изменений: <CHANGELOG link>`; the workflow assertion is only a safety net.
  `python3 tools/telegram/test_render.py` guards the renderer and runs in CI, in `make_release.sh`
  and in the `release` job before anything is published;
- `TELEGRAM_BOT_TOKEN` and `TELEGRAM_CHAT_ID` live in the repository secrets; without them the job
  prints a line and posts nothing, so forks release normally. The bot must be a member/administrator
  of the group; a chat id can be `@groupname` or a numeric `-100…` id;
- one post per release: after a successful send a hidden `<!-- stopokhod-announce: <message id> -->`
  marker is added to the GitHub release body; a re-run or manual run sees it and skips;
- a release is announced only after the APK asset is present on the GitHub release;
- `workflow_dispatch` with `announce = X.Y.Z` (and `tag = vX.Y.Z`) posts an announcement for an
  existing release without rebuilding anything; `dry_run = true` prints the message and stops,
  `edit = true` edits the caption of the already posted message in place (the message id comes from
  the marker) — use these to fix the wording or post an announcement for a release that went out
  before the bot existed.

`docs/social-preview.png` is generated by `python3 tools/make_social_preview.py` from the latest
`screenshots`; regenerate and commit it before a release when the UI changes, then upload it in
GitHub Settings → Social preview once for the repository card.

---

## In-app update check

Info → About shows the installed version (`versionName (versionCode)`) and has a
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
  without touching the Info screen.
