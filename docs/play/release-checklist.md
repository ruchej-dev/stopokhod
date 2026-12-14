# Release checklist — 1.2.0

Based on `android-release-quality` §10 and `docs/REFACTOR_PLAN.md` R5.4.
Items marked **[manual]** need the Play Console / a physical device and cannot be automated from
the repository.

## Automated / local gates

- [x] `tools/make_release.sh 1.2.0` green: version bump, all tests, lint, detekt, spotless,
  Roborazzi and Kover gates, signed release APK/AAB — 287 tests, 0 failures
- [x] `CHANGELOG.md` entry (English), extracted release notes and Russian notes in
  `docs/play/release-notes-ru.md`
- [x] Size: release APK 2.4 MB; AAB 4.9 MB (of which 2.6 MB is `BUNDLE-METADATA/.../proguard.map`
  for Play deobfuscation; the shipped base payload is ~2.3 MB); mapping saved in `dist/`
- [x] Version bumped: `version.properties` → `versionCode 3`, `versionName 1.2.0`
- [x] Release automation: `tools/make_release.sh`, `tools/changelog_section.py`,
  `.github/workflows/release.yml` and `docs/RELEASING.md`
- [x] Debug-only demo panel removed from the release build (source-set split)
- [x] Backup rules checked: only `stopokhod.db` and `datastore/settings.pb` are backed up
- [x] Export CSV and "Delete all data" verified on the emulator (history, settings, icon, crash report)
- [x] Upgrade from the previous build verified without losing history or settings

## Device smoke (minified release build)

- [x] Cold start, tabs, Settings
- [x] Tracking with screen off, notification with current steps, Start/Stop
- [x] Permission revoke/restore flow, rationale card, app settings link
- [x] Launcher icon switch and restore after cold start
- [x] Both languages, dark theme, 200% font
- [x] In-app language switch: first launch detects the system language, unsupported system
  languages fall back to English, and the explicit choice survives `force-stop`
- [x] About section shows `1.2.0 (3)`; **Check for updates** performs the HTTPS GitHub request
  and surfaces a visible error when no public release exists (HTTP 404) without crashing

## Publishing [manual]

1. Commit the bumped `version.properties` and `CHANGELOG.md`, then tag and push
   `v1.2.0`; the **Release** workflow builds with the signing secrets and publishes the GitHub
   Release (APK, AAB, mapping, changelog notes). See [`../RELEASING.md`](../RELEASING.md).
   The in-app update check reads the latest public GitHub Release, so the repository and releases
   must be public for it to find updates.
2. Publish the privacy policy (`docs/PRIVACY.md`) at a public HTTPS URL.
3. Create the app entry in Play Console, upload `dist/stopokhod-1.2.0-release.aab` to the internal
   track, add release notes from `docs/play/release-notes-ru.md`.
3. Fill **App content**:
   - Data Safety per `docs/play/data-safety.md`;
   - Permission declarations per `docs/play/permissions.md` (`ACTIVITY_RECOGNITION` rationale,
     foreground service type `health`);
   - Content rating per `docs/play/content-rating.md`;
   - Target audience 13+, not a families app; no ads declaration.
4. Store listing: use `docs/play/store-listing-en.md` / `store-listing-ru.md`, upload screenshots
   from `feature/*/src/test/screenshots/*_en_light_100.png` and `*_ru_light_100.png`, icon
   `docs/icons/01-warm_512.png`, feature graphic.
5. Review warnings, fix, then promote: internal → closed → production.
6. Install from Play on a device and repeat the smoke items above.

## Verification log (2026-12-14, emulator API 34)

- Upgraded the installed 1.0.0 build to 1.1.0 (`adb install -r`): `steps_day` row `2026-12-14 = 2000`
  and the settings file were preserved; the new "steps before counting starts" note is visible.
- CSV export via Settings → Data: DocumentsUI saved `stopokhod-history-2026-12-14.csv` to Downloads
  with content `date,steps\r\n2026-12-14,2000\r\n`; the screen showed "Exported days: 1".
- Delete all data: confirmation dialog → "All data deleted."; `steps_day` and `meta` have 0 rows,
  settings were reset, `files/crash_reports/` is gone; the Today screen shows 0 steps.
- Minified release APK on a clean install: cold start OK, tracking service and foreground
  notification "0 steps today" run, launcher alias resolves, no `FATAL EXCEPTION` in logcat,
  and no debug strings/resources ("Demo mode") remain in the release APK.
- Manifest check (`aapt2 dump xmltree`): `fullBackupContent` and `dataExtractionRules` present;
  `INTERNET` is present and used only by the explicit update check.
- 1.2.0 release APK on the emulator: Settings → About shows `Version 1.2.0 (3)`; tapping
  **Check for updates** reached the GitHub API, logged HTTP 404 (no public release yet) and
  showed the visible error message; no `FATAL EXCEPTION` in logcat.
- Language: fresh install on `en-US` detected English (`app_language = ENGLISH`,
  `cmd locale get-app-locales` → `[en]`); switching to Русский in Settings recreated the
  activity, showed Russian UI/formats and `[ru]`; the choice survived `force-stop`.
- 287 unit/Robolectric/Compose tests and 34 Roborazzi goldens are green, including the new
  language section and the About/update-check screen in Settings.
