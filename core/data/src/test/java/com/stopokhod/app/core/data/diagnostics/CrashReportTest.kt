package com.stopokhod.app.core.data.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class CrashReportTest {
    private val time = Instant.parse("2024-05-15T10:15:30Z")

    @Test
    fun `a report round trips through its text form`() {
        val report =
            CrashReport.create(
                occurredAt = time,
                component = CrashComponent.SERVICE,
                threadName = "main",
                throwable = IllegalStateException("internal details"),
                appVersion = "1.2.3 (4)",
            )

        val parsed = CrashReport.parse(report.format())

        assertEquals(report, parsed)
        assertEquals(CrashComponent.SERVICE, parsed?.component)
        assertEquals("java.lang.IllegalStateException", parsed?.exceptionType)
    }

    @Test
    fun `exception messages are never stored`() {
        val report =
            CrashReport.create(
                occurredAt = time,
                component = CrashComponent.APP,
                threadName = "main",
                throwable = IllegalStateException("secret user data 12345 steps"),
                appVersion = "1.0.0 (1)",
            )

        assertFalse(report.format().contains("secret"))
        assertFalse(report.format().contains("12345"))
        assertTrue(report.stackTrace.startsWith("java.lang.IllegalStateException"))
    }

    @Test
    fun `cause class names are kept without their messages`() {
        val throwable =
            IllegalStateException("outer secret", IllegalArgumentException("inner secret"))
                .apply { stackTrace = arrayOf(StackTraceElement("Example", "run", "Example.kt", 42)) }

        val report =
            CrashReport.create(
                occurredAt = time,
                component = CrashComponent.APP,
                threadName = "worker",
                throwable = throwable,
                appVersion = "1.0.0 (1)",
            )

        assertTrue(report.stackTrace.contains("Caused by: java.lang.IllegalArgumentException"))
        assertFalse(report.format().contains("secret"))
        assertTrue(report.format().contains("at Example.run(Example.kt:42)"))
    }

    @Test
    fun `malformed text is rejected instead of crashing`() {
        assertNull(CrashReport.parse("random text"))
        assertNull(
            CrashReport.parse(
                """time=not-a-date
component=app
thread=t
exception=e
version=v
---
trace""",
            ),
        )
        assertNull(
            CrashReport.parse(
                """time=2024-05-15T10:15:30Z
component=unknown
thread=t
exception=e
version=v
---
trace""",
            ),
        )
    }
}
