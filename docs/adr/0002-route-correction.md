# ADR 0002 — GPS route correction

## Context

Real recordings from the developer's phone contain GPS jamming/spoofing spikes: points with
reported accuracy 20–78 m jump 40–300 m between normal 2–5 m fixes, producing max speeds up to
76 000 km/h and inflating GPS distances several times. Manual review on satellite imagery also
showed a systematic 2–10 m bias towards the roadside; such bias can only be removed by map
matching, which needs vector road data and is not available offline in the app.

## Decision

1. **Gate first**: drop non-finite coordinates, fixes worse than 20 m accuracy and points whose
   implied speed exceeds 6.5 m/s (fast running; short intervals use a 1 s window).
2. **Kalman/RTS smoothing**: a constant-velocity 4-state Kalman filter in a local metric frame,
   measurement noise from reported accuracy (floor 2.5 m), white-acceleration process noise
   (1.2 m/s²), Mahalanobis innovation gate (χ²₂ = 16) and a Rauch–Tung–Striebel backward
   smoother. The same online gate runs while recording so glitches never reach GPS distance or
   speed; the finished route is smoothed before storage.
3. **One toggle**: Settings → Map and route → "Correct GPS errors", enabled by default and
   persisted as inverted proto field `route_correction_disabled` (proto3 default false = on).
   Historical routes are corrected on display/export when the toggle is on, and old GPS
   distance/speed/chart values are recomputed from the cleaned route for consistency.
4. **Raw data is kept**: the database stores the recorded points; JSON export includes both
   `route` and `correctedRoute` plus rejection counters so future algorithms can be evaluated.

## Consequences

- Offline, deterministic, no new network/permission cost; spikes and impossible speeds are gone.
- Manual road-centre snapping is out of scope; if needed later, add optional OSM map matching as
  a separate stage behind the same setting and compare against `route_edits.json`.
