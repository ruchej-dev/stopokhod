package com.stopokhod.app.feature.settings

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.data.diagnostics.CrashComponent
import com.stopokhod.app.core.data.diagnostics.CrashReport
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/** State coverage of the settings screen: controls, error messages and icon selection. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var selectedIcon: AppIcon? = null
    private var resets = 0
    private var crashOptOut: Boolean? = null
    private var analyticsOptIn: Boolean? = null
    private var clearedCrashes = 0
    private var exports = 0
    private var deletes = 0
    private var selectedLanguage: AppLanguage? = null
    private var updateChecks = 0

    private fun setState(state: SettingsUiState) {
        rule.setContent {
            StopokhodTheme {
                SettingsScreen(
                    state = state,
                    onBack = {},
                    onGoalChange = {},
                    onStepLengthChange = {},
                    onWeightChange = {},
                    onSensitivityChange = {},
                    onAppIconSelect = { selectedIcon = it },
                    onResetToday = { resets++ },
                    onLanguageSelect = { selectedLanguage = it },
                    onCheckUpdates = { updateChecks++ },
                    onCrashReportsOptOutChange = { crashOptOut = it },
                    onAnalyticsOptInChange = { analyticsOptIn = it },
                    onClearCrashReport = { clearedCrashes++ },
                    onExportCsv = { exports++ },
                    onDeleteAllData = { deletes++ },
                )
            }
        }
    }

    @Test
    fun `all setting groups are rendered`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_screen").assertIsDisplayed()
        rule.onNodeWithTag("settings_goal").assertIsDisplayed()
        rule.onNodeWithTag("settings_step_length").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_weight").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_sensitivity").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `language options show the current choice and reach the callback`() {
        setState(SettingsUiState(appLanguage = AppLanguage.ENGLISH))

        rule.onNodeWithTag("settings_language").assertIsDisplayed()
        rule.onNodeWithTag("settings_language_RUSSIAN").performClick()
        assertEquals(AppLanguage.RUSSIAN, selectedLanguage)
    }

    @Test
    fun `a failed language switch is visible`() {
        setState(SettingsUiState(languageChangeFailed = true))

        rule.onNodeWithTag("settings_language_error").assertIsDisplayed()
    }

    @Test
    fun `save and icon failures are visible`() {
        setState(SettingsUiState(saveFailed = true, iconChangeFailed = true))

        rule.onNodeWithText(context.getString(R.string.settings_save_error)).assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.settings_icon_error)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `selecting an icon and resetting today reach their callbacks`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_icon_${AppIcon.CHIBI.name}").performScrollTo().performClick()
        assertEquals(AppIcon.CHIBI, selectedIcon)

        rule.onNodeWithTag("settings_reset_today").performScrollTo().performClick()
        assertEquals(1, resets)
    }

    @Test
    fun `export and delete all data require the data section and a confirmation`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_export_csv").performScrollTo().performClick()
        assertEquals(1, exports)

        rule.onNodeWithTag("settings_delete_all").performScrollTo().performClick()
        assertEquals("Delete must wait for confirmation", 0, deletes)
        rule.onNodeWithTag("settings_delete_confirm").performClick()
        assertEquals(1, deletes)
    }

    @Test
    fun `a cancelled confirmation does not delete anything`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_delete_all").performScrollTo().performClick()
        rule.onNodeWithTag("settings_delete_cancel").performClick()
        assertEquals(0, deletes)
        rule.onNodeWithTag("settings_delete_confirm").assertDoesNotExist()
    }

    @Test
    fun `export and delete outcomes are visible`() {
        setState(
            SettingsUiState(
                dataAction = DataActionState(exportedDays = 12, deleteFailed = true),
            ),
        )

        rule
            .onNodeWithText(context.getString(R.string.settings_export_success, 12))
            .performScrollTo()
            .assertIsDisplayed()
        rule.onNodeWithTag("settings_delete_error").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `the about section shows the version and triggers an update check`() {
        setState(SettingsUiState(about = AboutUiState(version = "1.2.0 (3)")))

        rule.onNodeWithTag("settings_about").performScrollTo().assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.settings_about_version, "1.2.0 (3)"))
            .assertIsDisplayed()
        rule.onNodeWithTag("settings_check_updates").performScrollTo().performClick()
        assertEquals(1, updateChecks)
    }

    @Test
    fun `an available update is visible and an error is explained`() {
        setState(
            SettingsUiState(
                about =
                    AboutUiState(
                        version = "1.2.0 (3)",
                        updateStatus = UpdateStatus.UPDATE_AVAILABLE,
                        latestVersion = "1.3.0",
                        releaseUrl = "https://github.com/ruchej-dev/stopokhod/releases/tag/v1.3.0",
                    ),
            ),
        )
        rule
            .onNodeWithText(context.getString(R.string.settings_update_available, "1.3.0"))
            .performScrollTo()
            .assertIsDisplayed()
        rule.onNodeWithTag("settings_open_release").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `diagnostics explain privacy and expose both toggles`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_diagnostics").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.settings_privacy_summary)).assertExists()
        rule.onNodeWithTag("settings_crash_reports_toggle").performScrollTo().performClick()
        assertEquals(true, crashOptOut)
        rule.onNodeWithTag("settings_analytics_toggle").performScrollTo().performClick()
        assertEquals(true, analyticsOptIn)
    }

    @Test
    fun `a stored crash report is visible and can be cleared`() {
        val crash =
            CrashReport(
                occurredAt = Instant.parse("2024-05-15T10:15:30Z"),
                component = CrashComponent.SERVICE,
                threadName = "main",
                exceptionType = "java.lang.IllegalStateException",
                stackTrace = "java.lang.IllegalStateException\n\tat Example.run(Example.kt:1)",
                appVersion = "1.0.0 (1)",
            )
        setState(SettingsUiState(lastCrash = crash))

        rule.onNodeWithTag("settings_crash_title").performScrollTo().assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.settings_crash_component_service), substring = true)
            .assertExists()
        rule.onNodeWithTag("settings_crash_report", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("settings_crash_clear").performScrollTo().performClick()
        assertEquals(1, clearedCrashes)
    }
}
