# ADR 0005: Workout storage retention and period cleanup

## Context

Workout sessions store laps, 5-second chart samples and GPS track points. Most of the database
volume is in `workout_sample` and `workout_track_point`: a 45-minute session with a route is
tens of kilobytes, so several years of regular training can grow to tens or hundreds of
megabytes. `steps_day` is tiny (one row per day) and can be kept indefinitely. The app had no
way to see how much space history uses or to remove old years/months without deleting everything.

## Decision

1. **No silent auto-deletion of health/activity history.** Only the trash keeps an automatic
   retention window (1–7 days, `TrashSpec`). This matches the existing promise that user data
   is never lost without an explicit action.
2. **Recommendation thresholds, not hard limits.** `StorageSpec` defines a recommended detailed
   workout window of 3 years, a workout-count threshold (500) and a database-size threshold
   (100 MB). When crossed, the deletion screen suggests exporting an archive and cleaning old
   periods. Steps history is never suggested for archiving.
3. **Explicit period cleanup.** `DataManagement` exposes range preview and deletion by
   `DateRange` (year, month, "older than N years"). Cleanup removes step rows and workout
   sessions (active and trashed) whose dates fall in the selected range, and reports the count.
4. **Archive before delete.** The cleanup screen offers the existing full JSON export
   (protocol v1) before destructive actions. Deleting a period is confirmed with counts of
   affected workouts and step days.
5. **Storage summary.** The screen shows the SQLite database size, number of workouts, number
   of step days and the oldest dates, computed in `core:data`, never in composables.

## Consequences

- Users with multi-year history get a visible, measurable cleanup flow instead of a full wipe.
- History queries must stay lightweight: the workout screen loads only recent sessions and
  dates, and details on demand; the benchmark test guards the volume/timing behavior.
- Protocol v1 remains additive: `name` on workouts and `distanceUnit` in settings are optional
  fields for older readers.
