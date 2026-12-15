package com.stopokhod.app.feature.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.stopokhod.app.core.data.health.HealthConnectStatus
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Reference screenshots of the Health Connect screen (docs/REFACTOR_PLAN.md R4.3, R6.6). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "en-w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HealthConnectScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val enabledState =
        HealthConnectUiState(
            loaded = true,
            status = HealthConnectStatus.AVAILABLE,
            enabled = true,
            permissionsGranted = true,
            message = HealthConnectMessage.Imported(days = 3, steps = 12_500),
        )

    private fun capture(
        name: String,
        state: HealthConnectUiState = enabledState,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        rule.setContent {
            HealthConnectThemed(dark = dark, fontScale = fontScale) {
                HealthConnectScreen(state = state, onBack = {})
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$name.png")
    }

    @Test
    fun `health connect en light`() = capture("health_connect_en_light")

    @Test
    fun `health connect en dark`() = capture("health_connect_en_dark", dark = true)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `health connect ru light`() = capture("health_connect_ru_light")

    @Test
    fun `health connect opt-in en light`() =
        capture(
            "health_connect_opt_in_en_light",
            state =
                HealthConnectUiState(
                    loaded = true,
                    status = HealthConnectStatus.AVAILABLE,
                    enabled = false,
                    permissionsGranted = false,
                ),
        )
}

@Composable
private fun HealthConnectThemed(
    dark: Boolean,
    fontScale: Float,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    CompositionLocalProvider(LocalDensity provides Density(density, fontScale)) {
        StopokhodTheme(darkTheme = dark) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                content()
            }
        }
    }
}
