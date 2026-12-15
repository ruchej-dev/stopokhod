# ADR 0003: Workout trash and data deletion placement

## Context

Deleting workouts and routes was available from the workout history cards, the history
header and the workout detail screen. Those controls sat next to navigation targets, which
made accidental taps stressful, and a mis-tap destroyed a route permanently. The product
needs a recoverable deletion flow with a short retention window.

## Decision

- Destructive actions live only in **Settings → Data → Delete data…** and in the workout
  detail overflow menu (`⋮`) for a single session.
- Workout deletion is a **soft delete**: `workout_session.deleted_at_ms` is set, the active
  history query filters `deleted_at_ms IS NULL`, and a separate trash query lists deleted
  sessions with all their laps, samples and route points.
- The trash retention window is stored in Proto DataStore (`trash_retention_days`,
  clamped to 1..7 days, default 7). Expired entries are purged permanently when the app
  starts (`DataInitializer`), when the deletion screen opens, and when the retention window
  is shortened.
- In the trash screen the user can restore a session or empty the trash permanently.
- “Delete all app data” is still irreversible and also wipes the trash, step history,
  settings, diagnostics and cached tiles; this is stated explicitly in the confirmation.
- The data model uses the schema migration 4→5 (`ALTER TABLE workout_session ADD COLUMN
  deleted_at_ms INTEGER`) instead of destructive migration.

## Consequences

- Accidental deletions can be undone during the retention window, and quick-access delete
  controls no longer exist on the history list or detail screen.
- Data exports and `snapshot()` include only active history, not trashed entries.
- Deleting all app data deliberately bypasses the trash so a reset is complete.
