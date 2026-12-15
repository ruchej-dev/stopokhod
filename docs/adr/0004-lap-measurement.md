# ADR 0004 — GPS lap measurement and corrected lap length

## Context

Stadium circles and park loops are rarely the nominal 400 m entered in the Laps workout
plan, so step-estimated auto laps and lap speeds drift from reality. The user needs to
measure the real circle once, pause the measurement when necessary without losing it, and
reuse the corrected length in future workouts. The existing workout service already owns
location updates, correction settings and foreground notifications.

## Decision

1. **Separate measurement mode in `WorkoutService`** — `Mode.MEASURE` records GPS only, does
   not require the step sensor, and does not write a session to workout history. It exposes
   `LapMeasureState` (`Idle/Active/Finished/Failed`) through `WorkoutStateStore` and uses the
   `location` foreground service type without `health`.
2. **Pure `LapMeasureEngine` in `:core:model`** — active time, pause/resume, plausibility
   filtering (reusing `RouteCorrection`) and final segment correction are unit-tested without
   Android. Pausing closes the current route segment; later fixes open a new segment, so
   movement during a pause is excluded from distance, time and RTS smoothing. The same
   segment split is used when a normal workout route is paused.
3. **Correction applied to the plan and persisted** — the finished result shows the measured
   length and offers **Correct lap length**, which rounds to whole meters, validates against
   `WorkoutPlanSpec.LapLengthRange`, stores it in Proto DataStore (`lap_length_m`, field 20,
   additive), and pre-fills future Laps workouts. The result route is not stored in Room.

## Consequences

- The user can calibrate any circle offline with the same GPS correction used for workout
  routes; pause is safe and does not create fake distance or a jump.
- Values outside 50–999 m are shown as not applicable instead of silently clamped into a
  misleading result.
- No new permission or database migration is needed; old setting files read field 20 as 0
  and fall back to the 400 m default.
