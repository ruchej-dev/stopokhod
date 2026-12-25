# ADR 0006 — Kinematic GPS filtering and missing-GPS gaps

- Status: accepted
- Date: 2026-12-25
- Supersedes part of: ADR 0002 (kinematic gate and spike handling)

## Context

ADR 0002 set the kinematic gate to `6.5 m/s` (fast running) because the app is a step tracker
and routes used to be pedestrian only. In practice routes are also recorded while driving. A
45-minute car workout produced hundreds of raw GPS fixes, but every consecutive pair was faster
than 23.4 km/h: the online gate rejected all fixes after the first one (so GPS distance and
speed stayed at zero), and `RouteCorrection.correct` dropped them again on display, leaving
`hasRoute = false` and no route or map on the saved session.

The raw points of that trip also showed classic GPS jamming: the first 24 minutes contained
points with reported accuracy 20–7700 m and impossible coordinates. After filtering them by
accuracy, only a single point remained before the recovery point 16 km away, so the map drew a
straight chord across a 24-minute gap and counted that chord as route length.

## Decision

1. **No pedestrian speed cap.** `RouteCorrectionConfig` now rejects outliers by kinematics:
   - the change of velocity between two adjacent segments must not exceed
     `maxAccelerationMps2 = 9 m/s²`;
   - the perpendicular (lateral) share of that change must not exceed
     `maxLateralAccelerationMps2 = 6 m/s²` (catches a sharp sideways jump or turn at speed);
   - the first segment, where no previous velocity exists, is normalised by a 6-second window and
     the same acceleration bound, so starting a recording while already driving is accepted;
   - accuracy gate (20 m) stays as before.
   The config is shared by the live gate, final route correction and lap measurement.
2. **Drop innovation-rejected fixes.** Fixes rejected by the Mahalanobis innovation gate are
   removed from the corrected track instead of being kept at the predicted position; this keeps
   single spikes out without a hard speed limit.
3. **Missing-GPS gaps are breaks, not lines.** `RouteGeometry` treats a pair of consecutive
   accepted points separated by more than 30 s and 100 m as a gap: route length excludes the
   chord, map/preview polylines start a new segment, GPX writes a new `<trkseg>` and KML writes a
   `MultiGeometry`. The map shows how long GPS was unavailable so an incomplete route is not
   silently presented as complete.
4. **Raw data is still kept** and historical routes are corrected on display/export, so
   already-saved car routes become visible and gap-aware without a database migration.
5. **Vehicle suspicion is derived from the cleaned route.** If the cleaned max speed reaches
   45 km/h, the session summary shows a car icon (`vehicleSuspected` in `WorkoutSummaryUi`).
   This works retroactively for saved routes and needs no schema change.

## Consequences

- Walking, cycling and driving routes up to normal road speeds pass the same filter; spikes are
  rejected by acceleration/lateral acceleration and innovation gates rather than by speed.
- A long GPS blackout no longer inflates distance or draws a fake straight line; the route is
  explicitly marked incomplete with the lost duration.
- Accelerometer dead reckoning is intentionally not used: phone accelerometer bias and unknown
  orientation make double integration drift by hundreds of metres within seconds, so it cannot
  reconstruct a 24-minute vehicle gap. Motion-energy recording for later validation is covered
  by ADR 0007.
- `RouteCorrectionResult.rejectedSpeed` keeps its protocol field name for compatibility; it now
  counts kinematic-gate rejections.
