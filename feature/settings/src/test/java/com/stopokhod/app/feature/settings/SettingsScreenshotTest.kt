package com.stopokhod.app.feature.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.github.takahirom.roborazzi.captureRoboImage
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

/** Reference screenshots: en/ru × light/dark × font scale 100/200% (docs/REFACTOR_PLAN.md R4.3). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "en-w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var previousTimeZone: TimeZone

    @Before
    fun setUp() {
        // The crash report timestamp is formatted in the system zone; pin it so goldens are
        // identical on developer machines and CI runners.
        previousTimeZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(previousTimeZone)
    }

    private fun capture(
        name: String,
        dark: Boolean = false,
        fontScale: Float = 1f,
    ) {
        rule.setContent {
            SettingsThemed(dark = dark, fontScale = fontScale) {
                SettingsScreen(
                    state = SettingsUiState(),
                    onBack = {},
                    onAppIconSelect = {},
                )
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$name.png")
    }

    @Test
    fun `settings map api key section`() {
        rule.setContent {
            SettingsThemed(dark = false, fontScale = 1f) {
                SettingsScreen(
                    state = SettingsUiState(mapProvider = com.stopokhod.app.core.model.MapProvider.CARTO_LIGHT),
                    onBack = {},
                    onAppIconSelect = {},
                )
            }
        }
        rule.onNodeWithTag("settings_map_toggle").performScrollTo().performClick()
        rule.onNodeWithTag("settings_map_api_key_input").performScrollTo()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("settings_en_light_map_key.png")
    }

    @Test
    fun `settings diagnostics with a crash report`() {
        rule.setContent {
            SettingsThemed(dark = false, fontScale = 1f) {
                SettingsScreen(
                    state = SettingsUiState(analyticsOptIn = true, lastCrash = SAMPLE_CRASH),
                    onBack = {},
                    onAppIconSelect = {},
                    onCrashReportsOptOutChange = {},
                    onAnalyticsOptInChange = {},
                    onClearCrashReport = {},
                )
            }
        }
        rule.onNodeWithTag("settings_diagnostics").performScrollTo()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("settings_en_light_diagnostics.png")
    }

    @Test
    @Config(qualifiers = "ru-w411dp-h731dp-420dpi")
    fun `rustore settings ru`() = capture("rustore_settings_ru")

    @Test
    fun `settings en light font 100`() = capture("settings_en_light_100")

    @Test
    fun `settings en light font 200`() = capture("settings_en_light_200", fontScale = 2f)

    @Test
    fun `settings en dark font 100`() = capture("settings_en_dark_100", dark = true)

    @Test
    fun `settings en dark font 200`() = capture("settings_en_dark_200", dark = true, fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `settings ru light font 100`() = capture("settings_ru_light_100")

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `settings ru light font 200`() = capture("settings_ru_light_200", fontScale = 2f)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `settings ru dark font 100`() = capture("settings_ru_dark_100", dark = true)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `settings ru dark font 200`() = capture("settings_ru_dark_200", dark = true, fontScale = 2f)
}

@Composable
private fun SettingsThemed(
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
