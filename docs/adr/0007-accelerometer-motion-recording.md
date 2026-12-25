# ADR 0007 — Accelerometer motion recording

- Status: accepted
- Date: 2026-12-25

## Context

GPS can be jammed for long periods (the 25.12 car route had 24 minutes of spoofed fixes with
20–7700 m reported accuracy). A phone accelerometer cannot reconstruct a vehicle trajectory:
double integration drifts quickly and the phone orientation relative to the car is unknown.
It can, however, confirm whether the device was moving, provide a motion level for every
workout sample, and help detect transport type or stationary GPS ghosts.

## Decision

1. Record a lightweight motion signal during active workouts when the new setting is on
   (default on). A dedicated [AccelerometerMonitor] samples `TYPE_ACCELEROMETER` at ~10 Hz on
   the existing sensor `Handler` thread, computes `|a| − g` (orientation-independent magnitude
   deviation) and forwards it to `WorkoutEngine.onMotionSample`.
2. `WorkoutEngine` aggregates the squared dynamic acceleration and writes RMS `motionMps2` into
   every 5-second `WorkoutSample`. Paused/finished sessions stop the sensor; the monitor is
   registered only while a workout runs and never runs for calibration or lap measurement.
3. Persist the value in `workout_sample.motion_mps2` via Room migration 6→7 (existing rows read
   `0`) and export it as the additive optional `WorkoutSamplePayload.motionMps2`. The setting is
   stored inverted in Proto DataStore (`accelerometer_recording_disabled = 27`) so existing
   files read as enabled; it is exposed in Settings → Workout → Motion and reminders → Record accelerometer.
4. Manual laps are counted on every tap even when no steps arrived since the previous lap
   (`WorkoutEngine.addLap` no longer drops a tap with `steps == lapStartSteps`). The penultimate
   car workout had 143 steps split 81+62 across two laps; a third tap with no new steps was
   silently ignored. Existing saved sessions keep their recorded lap count.

## Consequences

- Workout history now carries motion energy per chart sample (and JSON export), enabling future
  GPS-gap validation and transport classification without storing a 10 Hz raw stream.
- The default-on sensor costs ~10 Hz wakeups only during workouts; users can disable it in
  Settings; devices without an accelerometer log a warning and keep storing zero motion.
- Historical sessions have no accelerometer data (`motionMps2 = 0`); motion cannot be
  backfilled for the already-recorded jamming gaps.
