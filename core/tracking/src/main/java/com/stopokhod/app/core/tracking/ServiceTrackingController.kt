package com.stopokhod.app.core.tracking

import android.content.Context
import android.util.Log
import com.stopokhod.app.core.data.diagnostics.AnalyticsEvent
import com.stopokhod.app.core.data.diagnostics.AnalyticsTracker
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.data.tracking.TrackingController
import com.stopokhod.app.core.data.tracking.TrackingStateStore
import com.stopokhod.app.core.model.TrackingFailure
import com.stopokhod.app.core.model.TrackingState
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Tracking controller backed by the foreground service and the persisted pause flag.
 *
 * Start failures are translated into [TrackingState.Failed] and logged in English instead of
 * crashing the caller (docs/AUDIT.md L2).
 */
internal class ServiceTrackingController
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val settings: SettingsRepository,
        private val stateStore: TrackingStateStore,
        private val analytics: AnalyticsTracker,
    ) : TrackingController {
        override suspend fun startIfAllowed() {
            if (settings.current().trackingPaused) {
                stateStore.set(
                    if (TrackingPermissions.hasActivityRecognition(context)) {
                        TrackingState.Stopped
                    } else {
                        TrackingState.PermissionRequired
                    },
                )
                return
            }
            if (!TrackingPermissions.hasActivityRecognition(context)) {
                stateStore.set(TrackingState.PermissionRequired)
                return
            }
            startService()
        }

        override suspend fun start() {
            settings.setTrackingPaused(false)
            if (!TrackingPermissions.hasActivityRecognition(context)) {
                stateStore.set(TrackingState.PermissionRequired)
                return
            }
            startService()
            analytics.track(AnalyticsEvent.TRACKING_STARTED)
        }

        override suspend fun stop() {
            settings.setTrackingPaused(true)
            stateStore.set(TrackingState.Stopped)
            StepCounterService.stop(context)
            analytics.track(AnalyticsEvent.TRACKING_STOPPED)
        }

        private fun startService() {
            try {
                StepCounterService.start(context)
            } catch (e: SecurityException) {
                Log.w(TAG, "Missing permission to start step tracking", e)
                stateStore.set(TrackingState.Failed(TrackingFailure.MISSING_PERMISSION))
            } catch (e: IllegalStateException) {
                Log.w(TAG, "The system rejected the step tracking start", e)
                stateStore.set(TrackingState.Failed(TrackingFailure.START_REJECTED))
            }
        }

        private companion object {
            const val TAG = "TrackingController"
        }
    }
