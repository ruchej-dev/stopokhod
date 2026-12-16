---
name: android-release-quality
description: Build, release and quality gates for this Android app — Gradle/version catalog, JDK toolchain, compileSdk/targetSdk policy, R8 and resource shrinking, AAB, signing hygiene, CI pipelines, lint/detekt/ktlint, baseline profiles, Play Console requirements, crash reporting and release checklists. Use when editing gradle files, preparing a release, adding CI, or fixing build reproducibility.
---

# Release and quality gates

Current state: `targetSdk 34` (below Play policy), R8/shrinking disabled, `versionCode` manual,
APK distributed manually, no CI, no lint/detekt config, empty ProGuard rules, build fails on
JDK 27. Findings: P0-1, P0-2, P0-9, O12–O15, B19, B21–B24.

## 1. SDK and toolchain policy

| Setting | Rule |
|---|---|
| `compileSdk` | latest stable SDK installed (36 for Android 16) |
| `targetSdk` | the API level Play requires for new apps/updates (annually, 31 Aug). As of Dec 2026 that is **36** — verify in Play Console before every release |
| `minSdk` | 26 (keep; `java.time` without desugaring) |
| JDK | 17, enforced by `kotlin { jvmToolchain(17) }` + `java { toolchain { languageVersion = JavaLanguageVersion.of(17) } }` |
| Gradle | wrapper only, `distributionSha256Sum` pinned |
| AGP/Kotlin | current stable that supports `compileSdk` (AGP ≥ 8.9 for API 36) |

```kotlin
android {
    namespace = "com.stopokhod.app"
    compileSdk = 36
    defaultConfig { targetSdk = 36; minSdk = 26 }
    buildFeatures { compose = true; buildConfig = true }
    lint {
        abortOnError = true
        warningsAsErrors = true
        checkDependencies = true
        disable += setOf("GradleDependency")   // version updates tracked by a plugin instead
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
}
kotlin { jvmToolchain(17) }
```

- `targetSdk` bump = read the behavior-changes doc first (edge-to-edge enforcement, FGS types,
  predictive back, photo pickers, foreground service timeouts, 16 KB pages). Add a test.
- `packaging { resources.excludes += ... }` only for real duplicates; keep it minimal.

## 2. Versioning

- Single source: `version.properties` (`versionCode`, `versionName`) read in Gradle, or the
  `-PversionCode`/`-PversionName` Gradle properties from CI.
- `versionCode` monotonic, never reused; `versionName` = `MAJOR.MINOR.PATCH`.
- `dist/` and `*.apk/*.aab` are build artifacts — git-ignored, published by CI only.
- Keep the upload keystore out of the repo; Play App Signing is strongly preferred.

## 3. Signing

```kotlin
val keystorePropsFile = rootProject.file("keystore.properties")
android {
    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("release") {
                val props = Properties().apply { keystorePropsFile.inputStream().use(::load) }
                storeFile = rootProject.file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }
}
```
- Fail with a clear message when a release build is requested without signing config
  (instead of a `null` password NPE at packaging time, B23).
- Never print or commit secrets; `keystore.properties` and `*.jks` stay git-ignored.
- CI reads secrets from environment/secret store, not from the repo.

## 4. R8 and shrinking

- `minifyEnabled = true` + `shrinkResources = true` for release; verify the APK/AAB shrinks
  (current 7 MB, mostly 40 density PNGs — consider WebP/vector + `resConfigs`).
- Keep rules only where reflection is used (serialization, Room, Hilt). Start from
  `proguard-android-optimize.txt`, add `-keepattributes` for kotlinx.serialization.
- Test the **minified** build on a device: crash-free startup, navigation, service, icon switch.
- Enable `android.enableR8.fullMode=true` (default on newer AGP, verify) and resource name
  obfuscation (`android.enableResourceOptimizations`).

## 5. Bundles and splits

- Ship an **AAB** (`bundleRelease`), not an APK, for Play.
- Splits: `bundle { language, density, abi { enableSplit = true } }` (defaults, verify).
- No native libs today → 16 KB page-size requirement does not apply, but keep the check when a
  dependency adds `.so` files.
- `resConfigs("en", "ru")` in `defaultConfig` to drop unused locale resources.

## 6. Static analysis

| Tool | Config |
|---|---|
| Android Lint | `abortOnError`, `warningsAsErrors`, baseline for legacy only, `HardcodedText`/`MissingTranslation`/`UnusedResources` enforced |
| detekt | `buildUponDefaultConfig = true`, complexity thresholds (`LongMethod` 40, `LargeClass` 300, `CyclomaticComplexMethod` 15), `ForbiddenComment`, `SwallowedException`, `TooGenericExceptionCaught` |
| ktlint (via spotless) | official Kotlin style, `ktlint_standard_function-naming` exception for composables |
| Dependency updates | ben-manes `versions` plugin or Renovate/Dependabot PRs |

All of them fail the build, not warn. Run in CI on every PR and on `main`.

## 7. CI (GitHub Actions example)

```yaml
name: android
on: { pull_request: {}, push: { branches: [main] } }
jobs:
  verify:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with: { distribution: temurin, java-version: '17', cache: gradle }
      - run: ./gradlew --no-daemon lintDebug detekt testDebugUnitTest
      - run: ./gradlew --no-daemon assembleDebug
      - uses: actions/upload-artifact@v4
        if: always()
        with: { name: reports, path: '**/build/reports/**' }
```

- Required checks: lint, detekt, unit tests, debug assemble, (later) screenshot tests,
  instrumented smoke test on an emulator matrix (API 26 and latest), and generator tests for
  release tooling (`python3 tools/telegram/test_render.py`).
- Cache Gradle + configuration cache; `--no-daemon` in CI; timeout ≤ 30 min.
- Release job: sign → `bundleRelease` → upload to Play internal track via a service account.
- Do not run release signing on fork PRs.

### CI failures: network rate limits and external payload limits

- Shared GitHub Actions runners get `HTTP 429 Too Many Requests` from Maven Central when Gradle
  resolves new dependencies. Keep `systemProp.org.gradle.internal.repository.max.tentatives` and
  `systemProp.org.gradle.internal.repository.initial.backoff` in `gradle.properties`, plus a
  Maven Central mirror fallback in `settings.gradle.kts`. Never paper over it with
  `continue-on-error`, a workflow-level retry loop or a blind re-run: red gates stay red until the
  dependency-resolution path is fixed.
- Anything posted or uploaded to a third-party API with a hard size limit (Telegram photo caption
  ≤ 1024 characters, store release notes, etc.) must be rendered, validated and deterministically
  trimmed by its generator script, not by the workflow or by hand. The generator owns the limit,
  fails clearly when the skeleton cannot fit, has unit tests, and CI validates its output before
  publishing. Keep a workflow assertion as a cheap safety net, not as the primary truncation.

## 8. Runtime observability

- Crash reporting (Crashlytics or Sentry) with a `BuildConfig.DEBUG` opt-out; no PII, no step
  data in events (H-1 privacy).
- Startup and service crash-free rate dashboards; alerting on `StepCounterService` failures.
- Analytics: opt-in only, minimal events (`tracking_started`, `permission_denied`, `goal_set`),
  documented in the privacy policy and Play Data Safety form.

## 9. Play requirements checklist (health/activity app)

- [ ] `targetSdk` = required API level; AAB; Play App Signing.
- [ ] Privacy policy URL; Data Safety form accurate (activity data, no sharing, deletable).
- [ ] Permission declarations: `ACTIVITY_RECOGNITION` usage explained in the listing; no
      `QUERY_ALL_PACKAGES`/ignore-battery-optimizations.
- [ ] Health data policy: if Health Connect is added, complete the health apps declaration and
      provide data deletion/export.
- [ ] Store listing localized **en + ru** (title, short/full description, screenshots with both
      languages), content rating, target audience.
- [ ] Accessibility: WCAG 2.2 AA target (contrast, targets, labels), tested with TalkBack and
      200 % font; EU Accessibility Act applies to consumer apps in the EU.
- [ ] Edge-to-edge and predictive back verified on the latest API.
- [ ] No debug/demo UI in release (`+500` buttons must live in `src/debug/`).
- [ ] Crash-free release build (minified) verified on device before rollout.

## 10. Release checklist (copy into the PR)

1. `./gradlew clean lintDebug detekt testDebugUnitTest assembleRelease bundleRelease` green on JDK 17.
2. Version bumped, changelog entry in English, Russian release notes drafted for the store.
3. Minified build installed on a device: cold start, tracking with screen off, notification,
   icon switch, permission revoke/restore, both languages, dark mode, 200 % font.
4. AAB size delta reviewed; baseline profile regenerated if startup paths changed.
5. Data migration verified on an install upgraded from the previous version (not a clean install).
6. Artifact uploaded to the internal track, smoke-tested from Play, then promoted.

## 11. Repo hygiene

- `.gitignore`: `build/`, `dist/`, `.gradle/`, `.kotlin/`, `local.properties`,
  `keystore.properties`, `*.jks`, `*.keystore`, `*.apk`, `*.aab`, `.idea/`.
- `git init` + a real history is a prerequisite for review, CI and rollbacks (currently absent).
- `CHANGELOG.md`, `LICENSE`, `SECURITY.md`, `CONTRIBUTING.md` + `docs/adr/` for architecture
  decisions.
- License check for new dependencies; prefer AndroidX/JetBrains maintained libraries.
