package com.stopokhod.app.core.data.local

import com.stopokhod.app.core.model.RoutePoint
import com.stopokhod.app.core.model.StepSourceType
import com.stopokhod.app.core.model.WorkoutKind
import com.stopokhod.app.core.model.WorkoutLap
import com.stopokhod.app.core.model.WorkoutSample
import com.stopokhod.app.core.model.WorkoutSession

/** Maps a stored session with its laps and chart samples to the domain model. */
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
    )

private fun WorkoutTrackPointEntity.toDomain(): RoutePoint =
    RoutePoint(
        latitude = latitude,
        longitude = longitude,
        elapsedMs = elapsedMs,
        accuracyMeters = accuracyMeters,
    )

private fun WorkoutSampleEntity.toDomain(): WorkoutSample =
    WorkoutSample(
        elapsedMs = elapsedMs,
        distanceMeters = distanceMeters,
        speedKmh = speedKmh,
        steps = steps,
    )

private fun parseSource(raw: String?): StepSourceType? =
    raw?.let { name -> StepSourceType.entries.firstOrNull { it.name == name } }

private fun parseKind(raw: String?): WorkoutKind =
    WorkoutKind.entries.firstOrNull { it.name == raw } ?: WorkoutKind.FREE
