# ADR 0008 — Indoor stops without GPS and transport from the cleaned route

- Status: accepted
- Date: 2026-12-30
- Relates to: R8.1, R8.2, R8.3

## Context

A real 51-minute walk to a barbershop exposed three defects:

1. A 27-minute indoor stay had almost no GPS fixes. `StopDetector` reset its candidate on
   every gap longer than 30 s, so the saved route had no stops even though accelerometer
   samples showed rest for the whole stay and the fixes before and after stayed within the
   stop radius.
2. During GPS reacquisition after leaving the building, the raw route contained fixes with
   reported accuracy 25–49 m and apparent speeds up to 103 km/h. `finish()` classified
   transport from that raw track, stored `routeTransport = CAR`, and the workout showed
   "Vehicle" although the cleaned route's maximum speed was 11.6 km/h and the workout had
   2 777 walking steps.
3. `vehicleSuspected` also had an independent `cleanedMaxSpeed >= 45` fallback, so one fast
   segment could show the car icon even when the classifier said walking.
4. Motion labels contained `%1$s` placeholders but were passed to `InfoRow` without format
   arguments, showing the raw placeholder next to the value.

## Decision

1. `StopDetector` ignores fixes worse than `RouteCorrectionConfig.maxAccuracyMeters` (20 m).
   A gap longer than `maxFixGapMs` may bridge a stop candidate only when motion samples cover
   at least half of the gap and their weighted mean motion is at or below
   `quietGapMotionMps2` (0.35 m/s²). Missing motion samples or active motion (GPS jamming
   while walking) still reset the candidate.
2. `TransportClassifier.featuresOf` corrects the route before deriving GPS length, average
   speed and maximum speed. A car verdict by maximum speed now requires a sustained run at
   or above 45 km/h: at least 10 s and 100 m. Brisk average speed still requires low cadence.
3. A stored `CAR` verdict from an older build is revalidated against the cleaned route on
   display; `vehicleSuspected` follows the classifier only.
4. Motion labels and units are separate string resources (`workout_unit_mps2`), so `InfoRow`
   shows the label and the formatted value without a raw placeholder.

## Consequences

- Existing sessions with a quiet long indoor gap gain a stop in details and on the map through
  the existing fallback detection; new sessions store it in the database and exports.
- GPS jamming during real movement does not become a stop, and inaccurate fixes no longer
  affect the transport type.
- Walking routes with a single GPS spike stay walking; real car trips with sustained road
  speed are still classified as `CAR`.
- Stop and transport thresholds remain pure-model constants covered by unit tests.
