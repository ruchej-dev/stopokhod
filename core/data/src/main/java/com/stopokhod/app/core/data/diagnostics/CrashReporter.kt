package com.stopokhod.app.core.data.diagnostics

import android.content.Context
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import com.stopokhod.app.core.data.di.ApplicationScope
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.model.Clock
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Crash reporting boundary so screens can be tested without installing a real handler. */
interface CrashReporting {
    /** Last locally saved report, or null when there is none. */
    val lastReport: StateFlow<CrashReport?>

    /** Installs the process-wide uncaught exception handler once. */
    fun install()

    /** Deletes the stored report. */
    fun clear()
}

/**
 * Local-only crash reporting with opt-out (docs/AUDIT.md B21, docs/REFACTOR_PLAN.md R4.5).
 *
 * The handler writes one report to app-private storage and rethrows to the previous handler so
 * Android's crash flow is unchanged. Nothing is sent over the network; step counts and user
 * settings never enter the report. Users can turn collection off in Settings; opting out also
 * deletes the stored report.
 */
@Singleton
class CrashReporter
    @Inject
    internal constructor(
        @ApplicationContext context: Context,
        private val settings: SettingsRepository,
        private val clock: Clock,
        @ApplicationScope private val scope: CoroutineScope,
    ) : CrashReporting {
        private val appContext = context.applicationContext
        private val store = FileCrashReportStore(File(appContext.filesDir, REPORT_PATH))
        private val _lastReport = MutableStateFlow<CrashReport?>(null)
        override val lastReport: StateFlow<CrashReport?> = _lastReport.asStateFlow()

        @Volatile
        private var installed = false

        init {
            scope.launch { _lastReport.value = store.read() }
        }

        /** Installs the process-wide handler once, preserving the platform's previous handler. */
        override fun install() {
            if (installed) return
            installed = true
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                record(thread, throwable)
                previous?.uncaughtException(thread, throwable)
            }
        }

        /** Visible for tests and for the handler; never stores anything when the user opted out. */
        internal fun record(
            thread: Thread,
            throwable: Throwable,
        ) {
            if (settings.settings.value.crashReportsOptOut) return
            val report =
                CrashReport.create(
                    occurredAt = clock.now(),
                    component = CrashContext.component,
                    threadName = thread.name,
                    throwable = throwable,
                    appVersion = appVersion(),
                )
            try {
                store.write(report)
                _lastReport.value = report
            } catch (e: IOException) {
                Log.e(TAG, "Cannot save the crash report", e)
            }
        }

        /** Deletes the stored report off the main thread. */
        override fun clear() {
            scope.launch {
                store.clear()
                _lastReport.value = null
            }
        }

        private fun appVersion(): String =
            try {
                val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
                "${info.versionName ?: "?"} (${PackageInfoCompat.getLongVersionCode(info)})"
            } catch (e: android.content.pm.PackageManager.NameNotFoundException) {
                Log.w(TAG, "Cannot read the app version for the crash report", e)
                "unknown"
            }

        private companion object {
            const val TAG = "CrashReporter"
            const val REPORT_PATH = "crash_reports/last_crash.txt"
        }
    }
