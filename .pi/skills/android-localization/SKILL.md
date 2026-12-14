---
name: android-localization
description: Bilingual (English + Russian) Android localization — string resources, plurals, locale-aware dates/numbers, resource naming, per-app language, RTL and pseudo-locale testing. Use whenever adding user-visible text, formatting values, or touching strings.xml, values-ru, themes with text, notifications, or accessibility labels.
---

# Localization (English + Russian)

Product requirement: **every** user-visible string exists in English and Russian.
Default `values/` is English; `values-ru/` is the Russian translation.
Current state: 85 hardcoded Russian strings in Kotlin, UI copy inside data-layer enums, no
plurals (P0-8, B7).

## 1. Hard rules

1. No user-visible string literal in Kotlin. Use `stringResource(R.string.x)` /
   `pluralStringResource(R.plurals.x, count, count)`.
2. No user-visible string in `AndroidManifest.xml`, `themes.xml`, notification builders, or
   `StepSourceType`/`AppIcon` enums — use `@StringRes` ids and resolve in the UI layer.
3. Adding a string = adding it to **both** `values/strings.xml` and `values-ru/strings.xml` in
   the same commit. CI (`lint MissingTranslation` as error) enforces parity.
4. Resource names: `snake_case`, `screen_element_role` (`today_steps_label`,
   `settings_goal_title`, `error_no_sensor`), plural names end with the unit
   (`steps_count`). Never name a key after the language (`title_ru`).
5. Programmer-facing text (logs, exceptions, tests, KDoc) stays English and is **not** a resource.
6. Mark non-translatable strings `translatable="false"` (API keys, format tokens, brand).
7. Use `%1$s`, `%1$d` positional args; never concatenate sentences — word order differs.
8. No `String.format` on user-facing text; use `getString(R.string.x, arg)`.

## 2. Plurals (Russian is the hard case)

Russian needs three forms; English two. `plurals` handles this per-locale:

```xml
<!-- values/strings.xml (English) -->
<plurals name="steps_count">
    <item quantity="one">%1$d step</item>
    <item quantity="other">%1$d steps</item>
</plurals>

<!-- values-ru/strings.xml -->
<plurals name="steps_count">
    <item quantity="one">%1$d шаг</item>
    <item quantity="few">%1$d шага</item>
    <item quantity="many">%1$d шагов</item>
    <item quantity="other">%1$d шага</item>
</plurals>
```

```kotlin
Text(pluralStringResource(R.plurals.steps_count, steps, steps))
```

Check every count-bearing string: steps, days, kilometers, calories, percent, "1 of 100".
Units: use `Intl`-style resource strings per unit (`unit_km`, `unit_kcal`, `unit_cm`, `unit_kg`)
and let the translator place the number; do not append `" км"` in code.

## 3. Dates, times, numbers

- Format with the **current app locale**, not a hardcoded `ru`:
  ```kotlin
  val locale = LocalConfiguration.current.locales[0]
  val nf = remember(locale) { NumberFormat.getIntegerInstance(locale) }   // never a shared instance (O5)
  val dateFmt = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
  ```
- Weekday/month names through `DateTimeFormatter`/`getDisplayName(TextStyle.SHORT, locale)`.
- Decimal separator comes from the locale (`0,5` vs `0.5`); never build decimals with `String.format("%.2f")` without a locale.
- 24-hour vs 12-hour: follow `DateFormat.is24HourFormat(context)` if a time is displayed.
- Do not translate numbers into words; use `plurals`.

## 4. App language

- Default: follow the system language (`values/` fallback chain).
- Provide per-app language (Android 13+, `android:localeConfig` +
  `AppCompatDelegate.setApplicationLocales` or `LocaleManager`) with "System / English / Русский"
  in Settings; store the choice in DataStore, apply before `setContent`.
- Persist the choice; do not re-apply on every activity recreation.
- Do not change `Locale.setDefault` globally — that breaks system integration.

## 5. Checklist for a new screen

- [ ] Every `Text(...)` uses `stringResource`.
- [ ] Every count uses `pluralStringResource` with correct ru forms.
- [ ] Every number/date uses a locale-aware formatter keyed on `LocalConfiguration`.
- [ ] `contentDescription`/accessibility summaries are resources.
- [ ] Notification title/text/actions are resources.
- [ ] Error/empty/loading states have their own strings (no generic "Error").
- [ ] `@Preview(locale = "ru")` and `@Preview(locale = "en")` for the screen.
- [ ] Font scale 200 % and RTL preview checked.
- [ ] `values/strings.xml` and `values-ru/strings.xml` both updated; lint green.

## 6. Testing and verification

```bash
./gradlew :app:lintDebug          # MissingTranslation, HardcodedText, Typos must fail the build
```

- Pseudolocale smoke test: `adb shell settings put system system_locales en-XA` (or run with
  `-Pandroid.testInstrumentationRunnerArguments`), verify no truncation and no raw format tokens.
- `@Preview(locale = "ru")` for long words ("чувствительность", "Сожжено") — Russian is ~20 %
  longer than English; avoid fixed widths (current `DayRow` uses `Modifier.width(64.dp)`).
- Manual matrix: en/ru × light/dark × 100 %/200 % font × portrait/landscape.
- No string should depend on device timezone wording; dates are locale-formatted, not concatenated.

## 7. Migration plan for existing hardcoded text

1. Inventory: `grep -rn '"[А-Яа-я]' app/src/main --include=*.kt` (85 hits today).
2. Create resources first (`strings.xml` + `values-ru`), keep meaning identical.
3. Replace usage file by file, starting with `StepSourceType`/`AppIcon` (data → `@StringRes`),
   then screens, then the service/notification.
4. Add lint `HardcodedText` + `MissingTranslation` as errors **after** the inventory is empty for
   the touched files; do not enable a rule that fails on untouched legacy code mid-refactor.
5. Update `resConfigs`/`android:localeConfig` and README language section in the same PR.
