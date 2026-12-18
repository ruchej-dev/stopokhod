package com.stopokhod.app.feature.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.stopokhod.app.core.data.DataSelection
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExportDataDialogTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun `confirm returns the selected sections and all-time range`() {
        var result: DataSelection? = null
        rule.setContent {
            StopokhodTheme {
                ExportDataDialog(onDismiss = {}, onConfirm = { result = it })
            }
        }

        rule.onNodeWithTag("export_option_steps").performClick()
        rule.onNodeWithTag("export_confirm").performClick()

        assertNotNull(result)
        assertEquals(false, result?.includeSteps)
        assertEquals(true, result?.includeSettings)
        assertEquals(true, result?.includeWorkouts)
        assertEquals(true, result?.includeRoutes)
        assertNull(result?.dateRange)
    }

    @Test
    fun `custom range requires both dates`() {
        var result: DataSelection? = null
        rule.setContent {
            StopokhodTheme {
                ExportDataDialog(onDismiss = {}, onConfirm = { result = it })
            }
        }

        rule.onNodeWithTag("export_period_range").performClick()
        rule.onNodeWithTag("export_confirm").performClick()

        assertNull(result)
    }
}
