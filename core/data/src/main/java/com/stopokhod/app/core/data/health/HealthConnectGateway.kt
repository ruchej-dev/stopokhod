package com.stopokhod.app.core.data.health

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.metadata.Device
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.StepDay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId

/** Availability of the Health Connect provider on this device. */
enum class HealthConnectStatus {
    /** Health Connect is installed and usable. */
    AVAILABLE,

    /** The Health Connect app is installed but has to be updated. */
    UPDATE_REQUIRED,

    /** No usable Health Connect provider on this device (Android version or missing app). */
    NOT_SUPPORTED,
}

/**
 * Adapter around the Health Connect client so the sync logic is unit-tested with a fake
 * (docs/REFACTOR_PLAN.md R6.6).
 *
 * Health Connect is strictly opt-in: the gateway is only called after the user granted the
 * step read/write permissions from the dedicated screen, and the opt-in flag is stored in the
 * settings proto.
 */
interface HealthConnectGateway {
    suspend fun status(): HealthConnectStatus

    /** True when both the read and write step permissions are granted. */
    suspend fun hasPermissions(): Boolean

    /** Daily step totals of the last [days] days ending today, one row per calendar day. */
    suspend fun readDailySteps(days: Int): Result<List<StepDay>>

    /** Writes one aggregate step record per day with a positive count; returns written records. */
    suspend fun writeDailySteps(days: List<StepDay>): Result<Int>
}

/** Health Connect permission names shared by the gateway and the permission request UI. */
object HealthConnectPermissions {
    val READ_STEPS: String = HealthPermission.getReadPermission(StepsRecord::class)

    val WRITE_STEPS: String = HealthPermission.getWritePermission(StepsRecord::class)

    /** Needed to import steps and to write the app's own steps back. */
    val REQUIRED: Set<String> = setOf(READ_STEPS, WRITE_STEPS)
}

/** Production gateway: thin wrapper around [HealthConnectClient], all calls off the main thread. */
@Suppress("TooGenericExceptionCaught")
internal class AndroidHealthConnectGateway(
    context: Context,
    private val clock: Clock,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : HealthConnectGateway {
    private val appContext = context.applicationContext

    override suspend fun status(): HealthConnectStatus =
        withContext(ioDispatcher) {
            try {
                when (HealthConnectClient.getSdkStatus(appContext)) {
                    HealthConnectClient.SDK_AVAILABLE -> {
                        HealthConnectStatus.AVAILABLE
                    }

                    HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> {
                        HealthConnectStatus.UPDATE_REQUIRED
                    }

                    else -> {
                        HealthConnectStatus.NOT_SUPPORTED
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Cannot query the Health Connect SDK status", e)
                HealthConnectStatus.NOT_SUPPORTED
            }
        }

    override suspend fun hasPermissions(): Boolean =
        withContext(ioDispatcher) {
            try {
                val granted =
                    HealthConnectClient
                        .getOrCreate(appContext)
                        .permissionController
                        .getGrantedPermissions()
                granted.containsAll(HealthConnectPermissions.REQUIRED)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Cannot read the granted Health Connect permissions", e)
                false
            }
        }

    override suspend fun readDailySteps(days: Int): Result<List<StepDay>> =
        try {
            val rows =
                withContext(ioDispatcher) {
                    val client = HealthConnectClient.getOrCreate(appContext)
                    val today = clock.today()
                    (days - 1 downTo 0).map { offset ->
                        val date = today.minusDays(offset.toLong())
                        val response =
                            client.aggregate(
                                AggregateRequest(
                                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                                    timeRangeFilter =
                                        TimeRangeFilter.between(
                                            date.atStartOfDay(zone).toInstant(),
                                            date.plusDays(1).atStartOfDay(zone).toInstant(),
                                        ),
                                ),
                            )
                        val steps = (response[StepsRecord.COUNT_TOTAL] ?: 0L).toInt()
                        StepDay(date, steps.coerceIn(0, StepDay.MAX_STEPS_PER_DAY))
                    }
                }
            Result.success(rows)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot read steps from Health Connect", e)
            Result.failure(e)
        }

    override suspend fun writeDailySteps(days: List<StepDay>): Result<Int> =
        try {
            val written =
                withContext(ioDispatcher) {
                    val records: List<Record> =
                        days.filter { it.steps > 0 }.map { day ->
                            StepsRecord(
                                startTime = day.date.atStartOfDay(zone).toInstant(),
                                startZoneOffset = zone.rules.getOffset(day.date.atStartOfDay()),
                                endTime =
                                    day.date
                                        .plusDays(1)
                                        .atStartOfDay(zone)
                                        .toInstant(),
                                endZoneOffset = zone.rules.getOffset(day.date.atStartOfDay()),
                                count = day.steps.toLong(),
                                metadata = Metadata.manualEntry(device = Device(type = Device.TYPE_PHONE)),
                            )
                        }
                    if (records.isNotEmpty()) {
                        HealthConnectClient.getOrCreate(appContext).insertRecords(records)
                    }
                    records.size
                }
            Result.success(written)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cannot write steps to Health Connect", e)
            Result.failure(e)
        }

    private companion object {
        const val TAG = "HealthConnectGateway"
    }
}
