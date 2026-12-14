---
name: android-compose-ui
description: Jetpack Compose UI rules for this repo — state hoisting, stability and recomposition, LazyColumn keys, Material 3 theming (light/dark/dynamic/splash), edge-to-edge insets, accessibility, previews, and MMKV-free image/asset handling. Use when creating or reviewing any Composable, screen layout, theme, chart, or animation.
---

# Jetpack Compose UI (Stopokhod)

Current issues: `docs/AUDIT.md` §6 (O7–O11), §7 (B7–B13).

## 1. Screen contract

```kotlin
@Composable
fun TodayRoute(
    vm: TodayViewModel = hiltViewModel(),
    onOpenSettings: () -> Unit,
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    TodayScreen(state = state, onOpenSettings = onOpenSettings, onAction = vm::onAction)
}

@Composable
fun TodayScreen(state: TodayUiState, onOpenSettings: () -> Unit, onAction: (TodayAction) -> Unit) // stateless
```

- Route composable = state + view model. Screen composable = pure, no ViewModel, no `Context`.
- Screens never compute domain values (`TodayScreen` currently computes `distanceKm`, `calories`,
  `progress`, A4). Those arrive in `UiState`.
- Exactly one `collectAsStateWithLifecycle()` per screen (never `collectAsState`).
- Pass callbacks up, state down. No `remember { mutableStateOf(...) }` for data that belongs to
  the ViewModel; Compose state is only for transient UI (expanded, scroll target, focus).
- Use `derivedStateOf` for values derived from frequently-changing Compose state (scroll
  position → "show FAB"), and `remember(key)` for expensive pure computation.

## 2. Stability and recomposition

```kotlin
@Immutable
data class ReportBar(val date: LocalDate, val steps: Int, val isToday: Boolean, val fraction: Float)

@Immutable
data class ReportUiState(
    val week: ImmutableList<ReportBar>,
    val month: ImmutableList<ReportBar>,
    val weekTotal: Int,
)
```

- Annotate immutable UI models with `@Immutable`; annotate stable-but-not-equal classes with
  `@Stable`. `LocalDate`, `List`, `Map` are unstable to the compiler by default.
- Prefer `kotlinx.collections.immutable` (`ImmutableList`, `persistentListOf`) for collections in
  `UiState` — a plain `List` makes the whole state unstable.
- Don't pass lambdas that capture unstable values deep into lists; hoist and `remember` them.
- `key`/`contentType` on every `LazyColumn` item: `items(days, key = { it.date })`.
- Avoid allocating in composition: formatters, `NumberFormat`, `DateTimeFormatter` (`Format.kt`
  currently keeps a shared mutable `NumberFormat`, O5 — make it stateless/per-call or a
  `remember`ed immutable formatter).
- Measure before optimizing: `Modifier.recomposeHighlighter()`, Layout Inspector, Compose
  compiler metrics (`-P plugin:androidx.compose.compiler:reportsDestination=...`).

## 3. Lists and scrolling

- Any potentially long collection (`ReportScreen` 30/90/365 day rows) uses `LazyColumn` with
  keys and `contentPadding`, not `Column` + `verticalScroll` (O8).
- Short static screens may use `Column` + `verticalScroll`; never nest a scrollable in the same
  direction.
- Provide stable `key` for identity, `contentType` for heterogeneous rows.
- Long text: `maxLines` + `overflow = TextOverflow.Ellipsis`; avoid `Modifier.height()` with
  fixed values around text (breaks font scale).

## 4. Theming (Material 3)

```kotlin
@Composable
fun StopokhodTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(LocalContext.current) else dynamicLightColorScheme(LocalContext.current)
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colorScheme, typography = StopokhodTypography, shapes = StopokhodShapes, content = content)
}
```

- All colors from `MaterialTheme.colorScheme`; all text styles from `MaterialTheme.typography`.
  No `fontSize = 48.sp` inline (`TodayScreen`), no `Color(0xFF...)` in screens.
- Define `Typography` and `Shapes` in `:core:designsystem`; app-specific display styles
  (`displayStepCount`) go there.
- Provide light and dark schemes; check contrast ≥ 4.5:1 for body text, 3:1 for large text.
- Dynamic color is opt-in via a user setting; brand palette remains the default.
- `<style name="Theme.Stopokhod">` must be `DayNight`-aware and use a splash theme
  (`androidx.core:core-splashscreen`) so dark mode does not flash white (B8).

## 5. Edge-to-edge and insets

- `enableEdgeToEdge()` in the Activity; screens consume insets via `Scaffold` `innerPadding`
  or explicit `WindowInsets` padding.
- Never hardcode status/navigation bar heights. Bottom-most content in a scrolling screen adds
  `contentPadding = WindowInsets.navigationBars.asPaddingValues()`.
- Bottom navigation bar: `NavigationBar` handles its own inset; do not add extra bottom padding
  on top of it.
- `Scaffold` `innerPadding` must be applied to the content root exactly once.

## 6. Accessibility

- Every interactive element has a label: `contentDescription` for icon-only buttons, `Text`
  for labelled ones. Decorative images: `contentDescription = null`.
- Charts and canvas graphics (`ProgressRing`, `WeeklyChart`, `DayRow`) expose a
  `semantics { contentDescription = ... }` summary built from resources
  (`steps_chart_a11y`), not from concatenated Russian text.
- Touch targets ≥ 48dp; check with Accessibility Scanner.
- Support font scale up to 200 %: no fixed `height` around text, `maxLines` where needed.
- Support RTL: use `start/end` padding, `SpaceBetween` rows, `Icons.AutoMirrored.*` (already
  used correctly for the back arrow). No absolute `left/right` anchors.
- Add `Modifier.testTag("today_steps")` on state-bearing nodes for UI tests.
- Don't remove `contentDescription` to silence lint; give it a resource.

## 7. Previews

Every screen and non-trivial component ships previews. `ui-tooling-preview` is already a
dependency but zero `@Preview` exist (B11).

```kotlin
@Preview(name = "Today · light", showBackground = true)
@Preview(name = "Today · dark", showBackground = true, uiMode = UI_MODE_NIGHT_YES)
@Preview(name = "Today · font 200%", fontScale = 2f, showBackground = true)
@Preview(name = "Today · ru", locale = "ru", showBackground = true)
@Composable private fun TodayScreenPreview() = StopokhodTheme { TodayScreen(sampleState, {}, {}) }
```

- Provide `sampleUiState()` fixtures in `:core:designsystem` or per-feature `*Samples.kt`.
- Previews must use `@PreviewParameter` for edge states (0 steps, goal exceeded, no sensor,
  permission required, long numbers).
- Add screenshot tests (Roborazzi) in the same module once the testing task lands.

## 8. Performance rules that matter here

| Rule | Why |
|---|---|
| Don't rebuild `PendingIntent`/notifications from Compose state | notification updates go through the service, not recomposition |
| `animateFloatAsState` only for user-visible transitions, `label` required | debugging animations |
| `Canvas`/`drawArc` work per frame — avoid allocations inside `draw` lambdas | 60/120 fps budget |
| Avoid `Modifier.weight` inside non-lazy `Row` in a list item | extra measure pass |
| `remember`ed formatters instead of `String.format` per recomposition | O5 |
| Stable keys in charts so bars animate instead of re-creating | O10 |
| No `LaunchedEffect(Unit)` for data loading | use ViewModel + `stateIn` |

## 9. Review checklist

- [ ] Screen is stateless; all data in one `UiState`; no math/formatting in composition.
- [ ] Collections in state are `ImmutableList`; models are `@Immutable`.
- [ ] Lists use `LazyColumn` + `key` + `contentType`.
- [ ] Colors/styles from theme; no inline `Color(...)`, no inline `fontSize`.
- [ ] Works in dark mode, 200 % font, RTL, and with TalkBack.
- [ ] `@Preview` for default/dark/long-text/no-data states.
- [ ] Insets consumed once; nothing hidden behind system bars.
- [ ] No `Context`/repository access from a Composable.
