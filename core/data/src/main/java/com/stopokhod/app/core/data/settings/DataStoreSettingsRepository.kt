package com.stopokhod.app.core.data.settings

import android.util.Log
import androidx.datastore.core.DataStore
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.Goal
import com.stopokhod.app.core.model.Sensitivity
import com.stopokhod.app.core.model.StepLength
import com.stopokhod.app.core.model.UserSettings
import com.stopokhod.app.core.model.Weight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Single owner of user settings: goal, weight, step length, sensitivity and the launcher icon
 * (docs/REFACTOR_PLAN.md R2.2).
 *
 * Reads are flows backed by [DataStore]; writes are suspending `updateData` transactions, so the
 * main thread never touches the disk and a reader never sees a half-written state. The legacy
 * `SharedPreferences` file is imported exactly once by [initialize].
 */
class DataStoreSettingsRepository
    internal constructor(
        private val store: DataStore<Settings>,
        private val legacy: LegacySettings,
        private val appIcons: AppIconGateway,
        private val scope: CoroutineScope,
        private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    ) : SettingsRepository {
        /** Current settings; product defaults until the first read from disk completes. */
        override val settings: StateFlow<UserSettings> =
            store.data
                .catch { e ->
                    Log.e(TAG, "Cannot read settings; using defaults", e)
                    emit(Settings.getDefaultInstance())
                }.map { it.toUserSettings() }
                .stateIn(scope, SharingStarted.Eagerly, UserSettings())

        override val goal: StateFlow<Goal> = derived { it.goal }

        override val weight: StateFlow<Weight> = derived { it.weight }

        override val stepLength: StateFlow<StepLength> = derived { it.stepLength }

        override val sensitivity: StateFlow<Sensitivity> = derived { it.sensitivity }

        override val appIcon: StateFlow<AppIcon> = derived { it.appIcon }

        override val trackingPaused: StateFlow<Boolean> = derived { it.trackingPaused }

        override val crashReportsOptOut: StateFlow<Boolean> = derived { it.crashReportsOptOut }

        override val analyticsOptIn: StateFlow<Boolean> = derived { it.analyticsOptIn }

        /**
         * Imports the legacy `SharedPreferences` values and restores the stored launcher icon.
         *
         * Call once per process on an I/O scope. Safe to call again: the migration is skipped once the
         * stored file carries [SettingsRepository.SCHEMA_VERSION], and the icon is only touched when it differs.
         */
        override suspend fun initialize() {
            migrateLegacySettings()

            // Activity aliases can be reset to the manifest state after an app update, so the
            // stored icon is reconciled on every cold start, off the main thread (AUDIT.md O3).
            val icon = readSettings().appIcon
            withContext(ioDispatcher) {
                // Exactly one alias must be visible. Comparing a single "current" alias misses the
                // state after an app update, when the system resets aliases to the manifest and two
                // of them can be enabled at once (docs/AUDIT.md A11).
                if (appIcons.enabled() == listOf(icon)) return@withContext
                appIcons.apply(icon).onFailure {
                    Log.w(TAG, "Cannot restore the launcher icon ${icon.name}", it)
                }
            }
        }

        /** Values persisted right now, including ones the flows have not emitted yet. */
        override suspend fun current(): UserSettings = readSettings()

        override suspend fun setGoal(steps: Int): Result<Unit> = update { it.copy(goal = Goal.of(steps)) }

        override suspend fun setWeight(kilograms: Float): Result<Unit> =
            update { it.copy(weight = Weight.of(kilograms)) }

        override suspend fun setStepLength(centimeters: Float): Result<Unit> =
            update { it.copy(stepLength = StepLength.of(centimeters)) }

        override suspend fun setSensitivity(points: Int): Result<Unit> =
            update {
                it.copy(sensitivity = Sensitivity.of(points))
            }

        override suspend fun setTrackingPaused(paused: Boolean): Result<Unit> =
            update { it.copy(trackingPaused = paused) }

        override suspend fun setCrashReportsOptOut(optOut: Boolean): Result<Unit> =
            update { it.copy(crashReportsOptOut = optOut) }

        override suspend fun setAnalyticsOptIn(optIn: Boolean): Result<Unit> =
            update { it.copy(analyticsOptIn = optIn) }

        /**
         * Switches the launcher icon and remembers the choice.
         *
         * The platform is changed first: when that fails the stored value stays untouched, so the UI
         * keeps showing the icon the launcher actually uses.
         */
        override suspend fun setAppIcon(icon: AppIcon): Result<Unit> {
            val applied = withContext(ioDispatcher) { appIcons.apply(icon) }
            if (applied.isFailure) {
                Log.w(TAG, "Cannot switch the launcher icon to ${icon.name}", applied.exceptionOrNull())
                return applied
            }
            return update { it.copy(appIcon = icon) }
        }

        /**
         * Resets every setting to the product default and switches the launcher icon back.
         *
         * The icon is applied first, like [setAppIcon]: if the platform refuses the change the
         * stored settings stay untouched so the UI keeps matching the launcher.
         */
        override suspend fun resetToDefaults(): Result<Unit> {
            val applied =
                withContext(ioDispatcher) {
                    if (appIcons.enabled() == listOf(AppIcon.DEFAULT)) {
                        Result.success(Unit)
                    } else {
                        appIcons.apply(AppIcon.DEFAULT)
                    }
                }
            if (applied.isFailure) {
                Log.w(TAG, "Cannot restore the default launcher icon", applied.exceptionOrNull())
                return applied
            }
            return update { UserSettings() }
        }

        private suspend fun migrateLegacySettings() {
            try {
                if (store.data.first().schemaVersion >= SettingsRepository.SCHEMA_VERSION) {
                    // Already imported; drop leftovers so an old file cannot be re-read after a
                    // downgrade or a partial previous run.
                    legacy.clear()
                    return
                }

                val legacyValues = legacy.read()
                store.updateData { current ->
                    if (current.schemaVersion >= SettingsRepository.SCHEMA_VERSION) {
                        current
                    } else {
                        (legacyValues ?: current.toUserSettings()).toProto()
                    }
                }
                legacy.clear()
                if (legacyValues != null) Log.i(TAG, "Imported the legacy settings into DataStore")
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                Log.e(TAG, "Cannot migrate the legacy settings; the next start retries", e)
            }
        }

        private suspend fun readSettings(): UserSettings =
            try {
                store.data.first().toUserSettings()
            } catch (e: IOException) {
                Log.e(TAG, "Cannot read settings", e)
                UserSettings()
            }

        private suspend fun update(transform: (UserSettings) -> UserSettings): Result<Unit> =
            try {
                store.updateData { current -> transform(current.toUserSettings()).toProto() }
                Result.success(Unit)
            } catch (e: IOException) {
                Log.e(TAG, "Cannot save the user settings", e)
                Result.failure(e)
            }

        private fun <T> derived(selector: (UserSettings) -> T): StateFlow<T> =
            settings.map(selector).stateIn(scope, SharingStarted.Eagerly, selector(UserSettings()))

        private companion object {
            const val TAG = "SettingsRepository"
        }
    }
