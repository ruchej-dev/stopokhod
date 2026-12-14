# ADR 0001 — User settings live in a Proto DataStore file

- Status: accepted
- Date: 2026-12-12
- Task: `docs/REFACTOR_PLAN.md` R2.2
- Findings: `docs/AUDIT.md` B14 (settings had no schema, no validation, no migration)

## Context

Settings (daily goal, weight, step length, sensitivity, launcher icon) were a flat
`SharedPreferences` file named `settings`. Five keys were read in the constructor of
`SettingsRepository`, cached in `MutableStateFlow`s, and written with `apply()` from whatever
thread called the setter. Problems:

- no schema: renaming a key or changing a type silently resets the value to a default;
- no validation shared with the UI — the repository clamped to different ranges than the
  sliders offered;
- the value in memory and the value on disk could diverge (write failures were invisible);
- the launcher icon was applied with `PackageManager` from `Application.onCreate`, i.e. on the
  main thread.

## Decision

Store settings in **Proto DataStore** (`androidx.datastore:datastore` + a protobuf-lite
message), and keep the protobuf types inside the data layer:

1. `app/src/main/proto/settings.proto` defines `Settings` with an explicit `schema_version`
   field and an `AppIconVariant` enum whose numbers are part of the on-disk contract.
2. `UserSettings` is the domain type above the data layer; `SettingsMappers.kt` maps between
   the two and applies product defaults, so proto3 zero values mean "not set".
3. Reads are flows (`SettingsRepository.settings` and per-field `StateFlow`s derived from it);
   writes are `suspend fun … : Result<Unit>` built on `DataStore.updateData`, i.e. atomic and
   off the main thread. A failed write is logged and reported to the screen.
4. The one-time migration from `SharedPreferences` runs in `SettingsRepository.initialize()`:
   it imports only while the stored `schema_version` is 0, then deletes the legacy file. If the
   app dies between write and delete, the next start sees `schema_version = 1` and only repeats
   the cleanup, so the import is idempotent and can never overwrite newer values.
5. `AppIconGateway` isolates `PackageManager`/`activity-alias` switching; the repository calls
   it on `Dispatchers.IO`, and persists the choice only after the platform accepted it.
6. A corrupted file is replaced through `ReplaceFileCorruptionHandler` (logged loudly) instead
   of crashing the app on every start.

## Alternatives considered

- **Keep `SharedPreferences`, add a schema key.** Cheapest, but keeps blocking reads on the main
  thread, no atomic multi-key update, no typed schema and no validation story.
- **Preferences DataStore.** Good atomicity and a built-in `SharedPreferencesMigration`, but the
  schema then lives in string keys and `Preferences.Key<T>` constants, i.e. the same class of
  problem B14 describes. Proto gives a versioned, testable schema and a single generated
  contract.
- **kotlinx.serialization JSON in DataStore.** No protoc step, but larger files, hand-written
  defaults for missing fields, and no schema evolution contract.

## Consequences

- Build gains the protobuf Gradle plugin, a pinned `protoc` (4.37.0) and `protobuf-javalite`
  (~0.2 MB in the release APK, no reflection, R8-safe). The plugin 0.10.1 works with AGP 9.
- `schema_version` must be bumped together with any breaking proto change; field numbers are
  never reused.
- Proto3 scalar fields have no presence, so `0` is always "unset" and readers apply defaults.
  Every valid user value is non-zero by construction (ranges start above zero).
- Settings writes now go through a coroutine: the ViewModel launches them in
  `viewModelScope`, which is also where R2.5 will build the screen `UiState`.
- The legacy `settings` preferences file is deleted on the first start after the update; a
  downgrade to a pre-R2.2 build would start from defaults, which is acceptable (no downgrade
  path is supported).
