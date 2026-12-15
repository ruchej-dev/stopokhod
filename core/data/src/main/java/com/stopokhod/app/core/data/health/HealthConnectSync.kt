package com.stopokhod.app.core.data.health

import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.Clock
import com.stopokhod.app.core.model.StepDay

/**
 * Opt-in Health Connect import and export (docs/REFACTOR_PLAN.md R6.6).
 *
 * The user opts in explicitly from the Health Connect screen; nothing is read or written while
 * the stored opt-in flag is off. An interface so the Health Connect screen is unit-tested with a
 * fake; the rules live in [DefaultHealthConnectSync].
 */
interface HealthConnectSync {
    /** Result of an import: how many days and steps were recovered. */
    data class ImportOutcome(
        val importedDays: Int,
        val importedSteps: Int,
    )

    /** Imports past days the app did not count when the user opted in. */
    suspend fun importMissingDays(days: Int = DEFAULT_IMPORT_DAYS): Result<ImportOutcome>

    /** Writes the local history and today's live row to Health Connect when opted in. */
    suspend fun exportAll(): Result<Int>

    companion object {
        /** How many past days an import looks at. */
        const val DEFAULT_IMPORT_DAYS = 30
    }
}

/**
 * Actual import/export rules.
 *
 * Import only fills past days the app did not count (local steps are zero while Health Connect
 * knows steps), which recovers days the app was not running without overwriting data the app
 * counted itself. Export writes the local history and today's live row to Health Connect.
 */
internal class DefaultHealthConnectSync(
    private val gateway: HealthConnectGateway,
    private val steps: StepRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
) : HealthConnectSync {
    override suspend fun importMissingDays(days: Int): Result<HealthConnectSync.ImportOutcome> {
        require(days > 0) { "The import window must be positive, was $days" }
        if (!settings.current().healthConnectEnabled) return Result.failure(notEnabled())
        return gateway.readDailySteps(days).fold(
            onSuccess = { remote -> importMissing(remote) },
            onFailure = { Result.failure(it) },
        )
    }

    private suspend fun importMissing(remote: List<StepDay>): Result<HealthConnectSync.ImportOutcome> {
        val today = clock.today()
        val todayRow = steps.today.value
        val local = steps.history.value.associate { it.date to it.steps } + (todayRow.date to todayRow.steps)
        val missing =
            remote
                .filter { it.date.isBefore(today) }
                .filter { it.steps > 0 }
                .filter { (local[it.date] ?: 0) == 0 }
                .map { StepDay(it.date, it.steps.coerceAtMost(StepDay.MAX_STEPS_PER_DAY)) }
        if (missing.isEmpty()) {
            return Result.success(HealthConnectSync.ImportOutcome(importedDays = 0, importedSteps = 0))
        }
        val imported = steps.importDays(missing)
        imported.exceptionOrNull()?.let { return Result.failure(it) }
        return Result.success(
            HealthConnectSync.ImportOutcome(
                importedDays = missing.size,
                importedSteps = missing.sumOf { it.steps },
            ),
        )
    }

    override suspend fun exportAll(): Result<Int> {
        if (!settings.current().healthConnectEnabled) return Result.failure(notEnabled())
        val today = steps.today.value
        val all =
            (steps.history.value.filter { it.date != today.date } + today)
                .filter { it.steps > 0 }
                .sortedBy { it.date.toEpochDay() }
        return gateway.writeDailySteps(all)
    }

    private fun notEnabled(): IllegalStateException =
        IllegalStateException("Health Connect sync is disabled in settings")
}
