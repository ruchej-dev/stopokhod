package com.stopokhod.app.core.data.local

import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.RouteStop
import com.stopokhod.app.core.model.RouteTransport
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutLap
import com.stopokhod.app.core.model.WorkoutSample
import com.stopokhod.app.core.model.WorkoutSession

/** Maps a stored session with its laps, samples, route and stops to the domain model. */
internal fun WorkoutSessionWithDetails.toDomain(): WorkoutSession =
    WorkoutSession(
        id = session.id,
        name = session.name,
        startedAtEpochMs = session.startedAtMs,
        endedAtEpochMs = session.endedAtMs,
        activeDurationMs = session.activeDurationMs,
        steps = session.steps,
        distanceMeters = session.distanceMeters,
        averageSpeedKmh = session.averageSpeedKmh,
        maxSpeedKmh = session.maxSpeedKmh,
        stepLengthCm = session.stepLengthCm,
        source = parseSource(session.sensorSource),
        kind = parseKind(session.kind),
        lapLengthMeters = session.lapLengthMeters,
        goalLaps = session.goalLaps,
        usesGpsDistance = session.usesGpsDistance == true,
        route = trackPoints.sortedBy { it.pointIndex }.map { it.toDomain() },
        laps = laps.sortedBy { it.lapIndex }.map { it.toDomain() },
        samples = samples.sortedBy { it.elapsedMs }.map { it.toDomain() },
        stops = stops.sortedBy { it.stopIndex }.map { it.toDomain() },
        routeTransport = parseTransport(session.routeTransport),
        routeTransportConfidence = session.routeTransportConfidence,
        motionValidated = session.motionValidated,
        motionConfirmedDistanceMeters = session.motionConfirmedDistanceMeters,
        motionUnconfirmedDistanceMeters = session.motionUnconfirmedDistanceMeters,
        motionGapConfirmedMs = session.motionGapConfirmedMs,
        motionGapUnconfirmedMs = session.motionGapUnconfirmedMs,
        deletedAtEpochMs = session.deletedAtMs,
    )

internal fun WorkoutSession.toEntity(): WorkoutSessionEntity =
    WorkoutSessionEntity(
        id = id,
        name = name,
        startedAtMs = startedAtEpochMs,
        endedAtMs = endedAtEpochMs,
        activeDurationMs = activeDurationMs,
        steps = steps,
        distanceMeters = distanceMeters,
        averageSpeedKmh = averageSpeedKmh,
        maxSpeedKmh = maxSpeedKmh,
        stepLengthCm = stepLengthCm,
        sensorSource = source?.name,
        kind = kind.name,
        lapLengthMeters = lapLengthMeters,
        goalLaps = goalLaps,
        usesGpsDistance = usesGpsDistance,
        routeTransport = routeTransport.name,
        routeTransportConfidence = routeTransportConfidence,
        motionValidated = motionValidated,
        motionConfirmedDistanceMeters = motionConfirmedDistanceMeters,
        motionUnconfirmedDistanceMeters = motionUnconfirmedDistanceMeters,
        motionGapConfirmedMs = motionGapConfirmedMs,
        motionGapUnconfirmedMs = motionGapUnconfirmedMs,
        deletedAtMs = deletedAtEpochMs,
    )

internal fun WorkoutLap.toEntity(sessionId: Long): WorkoutLapEntity =
    WorkoutLapEntity(
        sessionId = sessionId,
        lapIndex = index,
        durationMs = durationMs,
        steps = steps,
        distanceMeters = distanceMeters,
        averageSpeedKmh = averageSpeedKmh,
    )

internal fun WorkoutSample.toEntity(sessionId: Long): WorkoutSampleEntity =
    WorkoutSampleEntity(
        sessionId = sessionId,
        elapsedMs = elapsedMs,
        distanceMeters = distanceMeters,
        speedKmh = speedKmh,
        steps = steps,
        motionMps2 = motionMps2,
        peakMotionMps2 = peakMotionMps2,
        motionPeakCount = motionPeakCount,
        lateralPeakMps2 = lateralPeakMps2,
        motionSampleCount = motionSampleCount,
    )

internal fun RouteStop.toEntity(
    sessionId: Long,
    index: Int,
): WorkoutStopEntity =
    WorkoutStopEntity(
        sessionId = sessionId,
        stopIndex = index,
        startElapsedMs = startElapsedMs,
        endElapsedMs = endElapsedMs,
        durationMs = durationMs,
        steps = steps,
        distanceMeters = distanceMeters,
        latitude = latitude,
        longitude = longitude,
        radiusMeters = radiusMeters,
    )

private fun WorkoutLapEntity.toDomain(): WorkoutLap =
    WorkoutLap(
        index = lapIndex,
        durationMs = durationMs,
        steps = steps,
        distanceMeters = distanceMeters,
        averageSpeedKmh = averageSpeedKmh,
    )

internal fun RoutePoint.toEntity(
    sessionId: Long,
    index: Int,
): WorkoutTrackPointEntity =
    WorkoutTrackPointEntity(
        sessionId = sessionId,
        pointIndex = index,
        latitude = latitude,
        longitude = longitude,
        elapsedMs = elapsedMs,
        accuracyMeters = accuracyMeters,
        motionConfirmed = motionConfirmed,
        motionConfidence = motionConfidence,
    )

private fun WorkoutTrackPointEntity.toDomain(): RoutePoint =
    RoutePoint(
        latitude = latitude,
        longitude = longitude,
        elapsedMs = elapsedMs,
        accuracyMeters = accuracyMeters,
        motionConfirmed = motionConfirmed,
        motionConfidence = motionConfidence,
    )

internal fun WorkoutStopEntity.toDomain(): RouteStop =
    RouteStop(
        startElapsedMs = startElapsedMs,
        endElapsedMs = endElapsedMs,
        durationMs = durationMs,
        steps = steps,
        distanceMeters = distanceMeters,
        latitude = latitude,
        longitude = longitude,
        radiusMeters = radiusMeters,
    )

private fun WorkoutSampleEntity.toDomain(): WorkoutSample =
    WorkoutSample(
        elapsedMs = elapsedMs,
        distanceMeters = distanceMeters,
        speedKmh = speedKmh,
        steps = steps,
        motionMps2 = motionMps2,
        peakMotionMps2 = peakMotionMps2,
        motionPeakCount = motionPeakCount,
        lateralPeakMps2 = lateralPeakMps2,
        motionSampleCount = motionSampleCount,
    )

private fun parseSource(raw: String?): StepSourceType? =
    raw?.let { name -> StepSourceType.entries.firstOrNull { it.name == name } }

private fun parseKind(raw: String?): WorkoutKind =
    WorkoutKind.entries.firstOrNull { it.name == raw } ?: WorkoutKind.FREE

private fun parseTransport(raw: String?): RouteTransport =
    RouteTransport.entries.firstOrNull { it.name == raw } ?: RouteTransport.UNKNOWN
