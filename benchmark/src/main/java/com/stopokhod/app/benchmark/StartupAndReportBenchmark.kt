package com.stopokhod.app.benchmark

import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Performance budgets for cold start and Report scrolling (docs/REFACTOR_PLAN.md R4.4).
 *
 * The measured values are written to the benchmark JSON and checked against
 * `benchmark/budgets.json` by `tools/check_benchmark_budget.py`.
 */
@RunWith(AndroidJUnit4::class)
class StartupAndReportBenchmark {
    @get:Rule
    val benchmarkRule = MacrobenchmarkRule()

    @Test
    fun coldStartup() =
        benchmarkRule.measureRepeated(
            packageName = PACKAGE,
            metrics = listOf(StartupTimingMetric()),
            compilationMode = CompilationMode.Partial(),
            startupMode = StartupMode.COLD,
            iterations = ITERATIONS,
            setupBlock = {
                pressHome()
                grantPermissions()
            },
        ) {
            startActivityAndWait()
        }

    @Test
    fun reportScroll() =
        benchmarkRule.measureRepeated(
            packageName = PACKAGE,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.Partial(),
            startupMode = StartupMode.WARM,
            iterations = ITERATIONS,
            setupBlock = {
                pressHome()
                grantPermissions()
                startActivityAndWait()
                device.waitForIdle()
                openReport(device)
            },
        ) {
            repeat(SCROLLS_PER_ITERATION) {
                device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 0.8f)
                    ?: device.swipe(
                        device.displayWidth / 2,
                        (device.displayHeight * 0.75f).toInt(),
                        device.displayWidth / 2,
                        (device.displayHeight * 0.25f).toInt(),
                        SWIPE_STEPS,
                    )
            }
            device.waitForIdle()
        }

    private fun MacrobenchmarkScope.grantPermissions() {
        device.executeShellCommand("pm grant $PACKAGE android.permission.ACTIVITY_RECOGNITION")
        device.executeShellCommand("pm grant $PACKAGE android.permission.POST_NOTIFICATIONS")
    }

    private fun openReport(device: UiDevice) {
        val tab = device.findObject(By.text("Report")) ?: device.findObject(By.text("Отчёт"))
        tab?.click()
        device.waitForIdle()
    }

    private companion object {
        const val PACKAGE = "com.stopokhod.app"
        const val ITERATIONS = 5
        const val SCROLLS_PER_ITERATION = 3
        const val SWIPE_STEPS = 20
    }
}
