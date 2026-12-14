package com.stopokhod.app.core.data.diagnostics

import android.util.Log
import java.time.Instant
import java.time.format.DateTimeParseException

/** Which part of the app was active when the crash happened. */
enum class CrashComponent(
    val label: String,
) {
    APP("app"),
    SERVICE("service"),
}

/**
 * Last known component of the process, used to label crash reports without doing any work in the
 * uncaught-exception handler (docs/REFACTOR_PLAN.md R4.5).
 */
object CrashContext {
    @Volatile
    var component: CrashComponent = CrashComponent.APP
        private set

    fun mark(component: CrashComponent) {
        this.component = component
    }
}

/**
 * One local crash report.
 *
 * Privacy: only class names, source positions, thread/component labels, timestamp and the app
 * version are stored — never exception messages, step counts, settings or user identifiers
 * (docs/AUDIT.md B21, docs/REFACTOR_PLAN.md R4.5).
 */
data class CrashReport(
    val occurredAt: Instant,
    val component: CrashComponent,
    val threadName: String,
    val exceptionType: String,
    val stackTrace: String,
    val appVersion: String,
) {
    /** Human-readable form shown in Settings and stored in the report file. */
    fun format(): String =
        buildString {
            appendLine("time=$occurredAt")
            appendLine("component=${component.label}")
            appendLine("thread=$threadName")
            appendLine("exception=$exceptionType")
            appendLine("version=$appVersion")
            appendLine(SEPARATOR_LINE)
            append(stackTrace)
        }.take(MAX_REPORT_CHARS)

    companion object {
        private const val MAX_REPORT_CHARS = 32_000

        fun create(
            occurredAt: Instant,
            component: CrashComponent,
            threadName: String,
            throwable: Throwable,
            appVersion: String,
        ): CrashReport =
            CrashReport(
                occurredAt = occurredAt,
                component = component,
                threadName = threadName.take(MAX_THREAD_NAME_CHARS),
                exceptionType = throwable::class.java.name.take(MAX_EXCEPTION_CHARS),
                stackTrace = throwable.stackTraceText(),
                appVersion = appVersion.take(MAX_VERSION_CHARS),
            )

        /** Parses [format] back; returns null when the file is malformed. */
        fun parse(text: String): CrashReport? {
            val separator = text.indexOf("\n---\n")
            val header = headerMap(text, separator)
            val occurredAt = parseInstant(header["time"])
            val component = CrashComponent.entries.firstOrNull { it.label == header["component"] }
            val thread = header["thread"]
            val exception = header["exception"]
            val version = header["version"]
            if (separator < 0 || occurredAt == null || component == null) return null
            if (thread == null || exception == null || version == null) return null
            return CrashReport(
                occurredAt = occurredAt,
                component = component,
                threadName = thread,
                exceptionType = exception,
                stackTrace = text.substring(separator + SEPARATOR_LENGTH),
                appVersion = version,
            )
        }

        private fun headerMap(
            text: String,
            separator: Int,
        ): Map<String, String> {
            if (separator < 0) return emptyMap()
            return text
                .substring(0, separator)
                .lines()
                .mapNotNull { line ->
                    val index = line.indexOf('=')
                    if (index <= 0) null else line.substring(0, index) to line.substring(index + 1)
                }.toMap()
        }

        private fun parseInstant(raw: String?): Instant? {
            if (raw == null) return null
            return try {
                Instant.parse(raw)
            } catch (e: DateTimeParseException) {
                Log.w(TAG, "Ignoring malformed crash report timestamp", e)
                null
            }
        }

        /** Class names and `at ...` frames only; exception messages are intentionally omitted. */
        private fun Throwable.stackTraceText(): String =
            buildString {
                appendLine(this@stackTraceText::class.java.name)
                this@stackTraceText.stackTrace.forEach { element -> appendLine("\tat $element") }
                var cause = this@stackTraceText.cause
                var depth = 0
                while (cause != null && depth < MAX_CAUSE_DEPTH && cause !== this@stackTraceText) {
                    appendLine("Caused by: ${cause::class.java.name}")
                    cause.stackTrace.forEach { element -> appendLine("\tat $element") }
                    cause = cause.cause
                    depth++
                }
            }.trimEnd()

        private const val TAG = "CrashReport"
        private const val SEPARATOR_LINE = "---"
        private const val SEPARATOR_LENGTH = 5
        private const val MAX_CAUSE_DEPTH = 3
        private const val MAX_THREAD_NAME_CHARS = 64
        private const val MAX_EXCEPTION_CHARS = 200
        private const val MAX_VERSION_CHARS = 64
    }
}
