package com.stopokhod.app.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.di.ApplicationScope
import com.stopokhod.app.core.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Refreshes the home-screen widgets while the process is alive (foreground service or UI).
 *
 * Updates are conflated and throttled: the widgets show the latest steps at most once per
 * [UPDATE_THROTTLE_MS], so a walking session does not rebuild RemoteViews on every step.
 */
@Singleton
class StepsWidgetUpdater
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val steps: StepRepository,
        private val settings: SettingsRepository,
        @ApplicationScope private val scope: CoroutineScope,
    ) {
        private val started = AtomicBoolean(false)
        private val updateMutex = Mutex()

        fun start() {
            if (!started.compareAndSet(false, true)) return
            scope.launch {
                combine(steps.today, settings.goal, settings.weight, settings.stepLength) {
                    today,
                    goal,
                    weight,
                    stepLength,
                    ->
                    StepsWidgetData.from(today.steps, goal, weight, stepLength)
                }.distinctUntilChanged()
                    .conflate()
                    .collect {
                        updateWidgets()
                        delay(UPDATE_THROTTLE_MS)
                    }
            }
        }

        /** Pushes the latest data into all placed widgets; a no-op when there are none. */
        suspend fun updateWidgets() {
            updateMutex.withLock {
                val appWidgetManager = AppWidgetManager.getInstance(context)
                val glanceManager = GlanceAppWidgetManager(context)
                widgetTargets.forEach { (widget, receiver) ->
                    val ids =
                        appWidgetManager.getAppWidgetIds(ComponentName(context, receiver))
                    ids.forEach { id -> widget.update(context, glanceManager.getGlanceIdBy(id)) }
                }
            }
        }

        private val widgetTargets =
            listOf(
                StepsWidget() to StepsWidgetReceiver::class.java,
                StepsCompactWidget() to StepsCompactWidgetReceiver::class.java,
            )

        private companion object {
            const val UPDATE_THROTTLE_MS = 10_000L
        }
    }
