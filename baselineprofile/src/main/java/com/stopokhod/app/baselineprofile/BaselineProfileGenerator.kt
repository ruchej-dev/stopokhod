package com.stopokhod.app.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates the baseline profile bundled with the app: cold start, Today and the Report scroll
 * (docs/REFACTOR_PLAN.md R4.4, docs/AUDIT.md O13).
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() =
        rule.collect(packageName = PACKAGE) {
            device.executeShellCommand("pm grant $PACKAGE android.permission.ACTIVITY_RECOGNITION")
            device.executeShellCommand("pm grant $PACKAGE android.permission.POST_NOTIFICATIONS")

            pressHome()
            startActivityAndWait()
            device.waitForIdle()

            clickTab(device = device, en = "Report", ru = "Отчёт")
            repeat(3) { scrollReport(device) }
            clickTab(device = device, en = "Today", ru = "Сегодня")
            device.waitForIdle()
        }

    @Test
    fun generateStartup() =
        rule.collect(packageName = PACKAGE, includeInStartupProfile = true) {
            device.executeShellCommand("pm grant $PACKAGE android.permission.ACTIVITY_RECOGNITION")
            device.executeShellCommand("pm grant $PACKAGE android.permission.POST_NOTIFICATIONS")

            pressHome()
            startActivityAndWait()
            device.waitForIdle()
        }

    private fun clickTab(
        device: androidx.test.uiautomator.UiDevice,
        en: String,
        ru: String,
    ): Boolean {
        val node = device.findObject(By.text(en)) ?: device.findObject(By.text(ru)) ?: return false
        node.click()
        device.waitForIdle()
        return true
    }

    private fun scrollReport(device: androidx.test.uiautomator.UiDevice) {
        device.findObject(By.scrollable(true))?.let { scrollable ->
            scrollable.scroll(androidx.test.uiautomator.Direction.DOWN, 0.8f)
        } ?: device.swipe(
            device.displayWidth / 2,
            (device.displayHeight * 0.75f).toInt(),
            device.displayWidth / 2,
            (device.displayHeight * 0.25f).toInt(),
            20,
        )
        device.waitForIdle()
    }

    private companion object {
        const val PACKAGE = "com.stopokhod.app"
    }
}
