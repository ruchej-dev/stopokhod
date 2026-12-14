package com.stopokhod.app.core.data.diagnostics

import android.util.Log
import com.stopokhod.app.core.data.settings.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Coarse, anonymous product events; none of them carries steps, dates or identifiers. */
enum class AnalyticsEvent {
    APP_OPENED,
    REPORT_OPENED,
    TRACKING_STARTED,
    TRACKING_STOPPED,
}

/** Analytics sink. Events are only recorded after the user explicitly opts in. */
interface AnalyticsTracker {
    fun track(event: AnalyticsEvent)
}

/**
 * Local analytics implementation: there is no backend, so events are only logged when the user
 * opted in, and the last event is kept in memory for tests and diagnostics
 * (docs/AUDIT.md B21, docs/REFACTOR_PLAN.md R4.5).
 */
@Singleton
class LocalAnalyticsTracker
    @Inject
    constructor(
        private val settings: SettingsRepository,
    ) : AnalyticsTracker {
        private val _lastEvent = MutableStateFlow<AnalyticsEvent?>(null)
        val lastEvent: StateFlow<AnalyticsEvent?> = _lastEvent.asStateFlow()

        override fun track(event: AnalyticsEvent) {
            if (!settings.settings.value.analyticsOptIn) return
            Log.i(TAG, "Analytics event: ${event.name}")
            _lastEvent.value = event
        }

        private companion object {
            const val TAG = "Analytics"
        }
    }
