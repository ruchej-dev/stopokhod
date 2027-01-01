# ADR 0009 — Adaptive GPS accuracy fallback for coarse city routes

- Status: accepted
- Date: 2027-01-01
- Relates to: R6.10, R8.1, R8.2

## Context

A real 45-minute car trip around the city was saved with 98 raw location fixes, but the workout
details showed zero distance, zero speed and transport `WALK`. The fixes came mostly from coarse
network location: the median reported accuracy was 116 m, only one point was within 20 m, and 33
points were worse than 500 m (including repeated cached 600–700 m fixes and multi-kilometre
jumps).

`RouteCorrectionConfig.maxAccuracyMeters = 20 m` was applied as a hard global gate, so 97 of 98
points were discarded and the corrected route contained a single point. Because the workout used
GPS distance, the live engine and the UI recomputation both saw a zero-length route, and the
transport classifier fell back to `WALK` from one stray step. During live recording the same
fixed gate also rejected every coarse fix, leaving the in-workout distance at zero.

## Decision

1. `RouteCorrection.accuracyLimit` keeps the strict 20 m gate when a track has at least
   `minReliablePoints = 3` reliable fixes, so normal GPS walks and car trips are unchanged.
2. Tracks with fewer reliable fixes use a fallback gate derived from the track's median accuracy
   (`median × 1.5`, clamped between 20 m and `maxAdaptiveAccuracyMeters = 150 m`). This keeps
   moderate 20–150 m network fixes while still rejecting extreme 500 m+ outliers; the kinematic
   acceleration/turn gate and Kalman/RTS smoothing continue to filter the surviving sequence.
3. Negative and non-finite reported accuracy values are ignored when computing the limit.
4. The live workout gate accepts fixes up to 150 m so a coarse-GPS session no longer records zero
   live distance; offline correction still applies the adaptive gate when saving/displaying.
5. A stored `WALK` transport verdict is revalidated against the cleaned route when the classifier
   now finds `CAR` (mirroring the existing `CAR → not CAR` revalidation). Other stored verdicts
   such as `BIKE` are preserved. The route map uses the same resolver as workout details.
6. Vehicle detection by vibration no longer requires GPS to be completely stationary; slow GPS
   fixes combined with low cadence and smooth sustained vibration classify as `CAR`.

## Consequences

- Coarse network-only car routes keep a usable multi-point corrected track and non-zero
  distance/speed instead of collapsing to one point; extreme accuracy spikes are still dropped.
- Clean GPS tracks retain exactly the previous 20 m behaviour and existing regression tests.
- Transport details and the route map reclassify legacy `WALK` sessions whose cleaned route shows
  sustained car speed, while preserving valid stored `BIKE` verdicts.
- The corrected distance of a network-only route remains limited by the 30 s/missing-GPS gap rule;
  bridging long coarse gaps is deliberately left out until there is reliable evidence that it
  does not overestimate walking tracks.
