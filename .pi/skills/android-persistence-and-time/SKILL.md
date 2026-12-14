---
name: android-persistence-and-time
description: Persistence and time handling for this app — Room schema and migrations, Proto DataStore for settings, single source of truth, injected Clock, LocalDate day keys and time zones, buffered writes, backups and data export. Use when storing steps/history/settings, changing data formats, fixing day rollover, or adding export/reset features.
---

# Persistence and time (Stopokhod)

Current state: `SharedPreferences` with a packed history string, 90-day cap, no schema
versioning, event-driven day rollover. Findings: `docs/AUDIT.md` P0-3, O2, O4, A9, B14–B18.

## 1. Storage decision matrix

| Data | Store | Why |
|---|---|---|
| Steps per day (history) | **Room** `steps_day(date TEXT PK, steps INT, updated_at INT)` | queryable ranges, migrations, one row per day |
| Today's in-progress steps | Room row for today, buffered in memory | survives process death, no per-step disk write |
| User settings (goal, weight, step length, sensitivity, icon, language) | **Proto DataStore** | typed, async, transactional, versionable, no `apply()` races |
| Ephemeral tracking state (active source) | in-memory `StateFlow` | it is derived at runtime, not user data |
| One-shot flags | DataStore prefs or Room | never a separate `SharedPreferences` file |

Do **not** add new keys to the existing `SharedPreferences` files. Migrate:
`SharedPreferences → DataStore` with a one-time import guarded by a `schema_version` marker,
keep the old files untouched for one release as a fallback, then delete.

## 2. Room schema

```kotlin
@Entity(tableName = "steps_day")
data class StepDayEntity(
    @PrimaryKey val date: String,   // ISO-8601 LocalDate, device zone at write time
    val steps: Int,
    val updatedAtEpochMs: Long,
)

@Dao
interface StepDayDao {
    @Query("SELECT * FROM steps_day WHERE date = :date")
    fun observeDay(date: String): Flow<StepDayEntity?>

    @Query("SELECT * FROM steps_day WHERE date BETWEEN :from AND :to ORDER BY date")
    fun observeRange(from: String, to: String): Flow<List<StepDayEntity>>

    @Upsert suspend fun upsert(entity: StepDayEntity)

    @Query("DELETE FROM steps_day WHERE date < :olderThan")
    suspend fun trim(olderThan: String): Int
}
```

- Store the date as ISO `yyyy-MM-dd` string (sortable, timezone-free key) — not epoch millis.
- One row per day, `@Upsert`; never rewrite the whole history.
- Keep a 365-day retention by default (configurable), trim in a `WorkManager` job.
- Explicit `Migration` objects + `exportSchema = true`; tests with `MigrationTestHelper`.
  No `fallbackToDestructiveMigration()` in release (silent user data loss).
- DB access only through repository, `suspend` functions, `Dispatchers.IO`.
- Missing days are written explicitly (steps = 0) when a range is queried, so charts and
  averages are stable (B15). Do not invent steps for gaps.

## 3. Settings: Proto DataStore

```kotlin
message Settings {
  int32 schema_version = 1;
  int32 daily_goal = 2;        // 1000..50000
  float weight_kg = 3;         // 30..200
  float step_length_cm = 4;    // 40..120
  int32 sensitivity = 5;       // 1..100
  string launcher_icon = 6;    // enum name
  string language = 7;         // "system" | "en" | "ru"
}

val Context.settingsDataStore by dataStore("settings.pb", SettingsSerializer)
```

- One `Flow<Settings>` → `SettingsRepository` exposes typed flows; UI never reads DataStore.
- Naming fields snake_case, `schema_version` always present; bump on any breaking change and
  write a migration function from the previous version.
- Validate/coerce at the boundary **once** (`SettingsSpec`), not in every setter and slider.
- Writes are `suspend`, `updateData { }` for atomic read-modify-write.
- No `SharedPreferences.edit().apply()` on the sensor path (O2).

## 4. Single source of truth

```
Room/DataStore ──Flow──► Repository ──Flow──► UseCase ──Flow──► ViewModel ──StateFlow──► UI
```

- Never mirror the same value into a `MutableStateFlow` **and** a disk store with hand-written
  sync. `StepRepository` used to keep three copies (`_todaySteps`, `KEY_TODAY`,
  `StepCounter.State`); since R2.6 the only live copy is `today: StateFlow<StepDay>` and the
  counter derives its next state from it.
- The in-memory buffer is allowed only as a write optimization: buffer → flush → store; reads
  come from the store + buffer merged in the repository (single place).
- A write must be idempotent so a retry after process death cannot double-count.

## 5. Time

```kotlin
interface Clock { fun today(): LocalDate; fun now(): Instant }
class SystemClock(private val zone: ZoneId = ZoneId.systemDefault()) : Clock { ... }
```

- Inject `Clock`; never call `LocalDate.now()` in domain/repository code (A9). Tests use a fake
  clock.
- "Day" is defined by the device time zone at the moment of the event. Document it. On zone
  change, do not rewrite history; start the new day in the new zone.
- Day rollover is **scheduled**, not event-driven (P0-3):
  1. `WorkManager` periodic job at least once per hour + an exact-ish job shortly after local
     midnight (compute delay from `Clock`, reschedule on `TIME_SET`/`TIMEZONE_CHANGED`).
  2. On app start and before any read, the repository finalizes the previous day if
     `storedDay != clock.today()`.
  3. `resetToday()` must not corrupt history when the day already changed (B17).
- Backdating: a sensor event arriving after midnight belongs to the *previous* day only if it is
  within a small grace window; otherwise attribute to the current day. Document the choice.
- Notification/history timestamps use `SystemClock.elapsedRealtime()` for intervals,
  `Clock.now()` for wall-clock data.

## 6. Buffering and write amplification

- Buffer steps in memory (`AtomicLong`/`Mutex`-guarded) and flush every 5–10 s, on day change,
  and in `Service.onDestroy` via `runBlocking`-free path (`goAsync`/`suspend` + scope with
  `NonCancellable` around the final write).
- Merge flushes: one transaction per flush, not one per step.
- Cap per-event deltas (`Sensitivity.maxDelta`) before writing; reject negative deltas.
- Test: 1 000 synthetic steps → exactly N rows, no lost increments, survives kill between flushes.

## 7. Backup, export, deletion

- Explicit backup rules (B12/B18): `android:dataExtractionRules` (API 31+) +
  `android:fullBackupContent` for older versions. Decide per file: user data (steps,
  settings) = included, ephemeral/debug = excluded.
- Provide export (CSV/Health Connect) and "delete all data" in Settings; both are expected for a
  health-adjacent app and required for Play Data Safety accuracy.
- Never log user data (steps, weight) at info level.

## 8. Review checklist

- [ ] No new `SharedPreferences` usage; existing files migrated or untouched.
- [ ] Room: explicit migrations, `exportSchema`, no destructive fallback in release.
- [ ] Dates stored as ISO `LocalDate` strings; no epoch-day mixing.
- [ ] `Clock` injected; no implicit `now()` in logic.
- [ ] Day rollover happens without sensor events, and is tested.
- [ ] Writes buffered and idempotent; no per-step disk IO.
- [ ] Backup rules and delete/export paths updated when the schema changes.
- [ ] Repository is the only place that maps storage ↔ domain.
