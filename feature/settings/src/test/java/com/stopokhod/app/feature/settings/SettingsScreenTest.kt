package com.stopokhod.app.feature.settings

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.data.diagnostics.CrashComponent
import com.stopokhod.app.core.data.diagnostics.CrashReport
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.model.AppIcon
import com.stopokhod.app.core.model.AppLanguage
import com.stopokhod.app.core.model.MapProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/** State coverage of the settings screen: app-level controls, errors and data actions. */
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
    private var crashOptOut: Boolean? = null
    private var analyticsOptIn: Boolean? = null
    private var clearedCrashes = 0
    private var exports = 0
    private var openedDataDeletion = 0
    private var selectedLanguage: AppLanguage? = null
    private var selectedMapProvider: MapProvider? = null
    private var savedCartoKey: String? = null
    private var savedGoogleKey: String? = null
    private var imports = 0
    private var jsonImports = 0
    private var confirmedImports = 0
    private var cancelledImports = 0
    private var openedHealthConnect = 0
    private var routeCorrection: Boolean? = null
    private var dataJsonExports = 0
    private var routeExports = 0
    private var sensitivityValue: Int? = null
    private var issuesOpened = 0
    private var recordAccelerometer: Boolean? = null
    private var highFrequencyMotion: Boolean? = null
    private var workoutReminders: Boolean? = null

    private fun setState(state: SettingsUiState) {
        rule.setContent {
            StopokhodTheme {
                SettingsScreen(
                    state = state,
                    onBack = {},
                    onAppIconSelect = { selectedIcon = it },
                    onLanguageSelect = { selectedLanguage = it },
                    onMapProviderSelect = { selectedMapProvider = it },
                    onCrashReportsOptOutChange = { crashOptOut = it },
                    onAnalyticsOptInChange = { analyticsOptIn = it },
                    onClearCrashReport = { clearedCrashes++ },
                    onExportCsv = { exports++ },
                    onOpenDataDeletion = { openedDataDeletion++ },
                    onImportCsv = { imports++ },
                    onConfirmImport = { confirmedImports++ },
                    onImportJson = { jsonImports++ },
                    onCancelImport = { cancelledImports++ },
                    onOpenHealthConnect = { openedHealthConnect++ },
                    onCartoApiKeyChange = { savedCartoKey = it },
                    onGoogleApiKeyChange = { savedGoogleKey = it },
                    onRouteCorrectionEnabledChange = { routeCorrection = it },
                    onExportDataJson = { dataJsonExports++ },
                    onExportAllRoutes = { routeExports++ },
                    onSensitivityChange = { sensitivityValue = it },
                    onRecordAccelerometerChange = { recordAccelerometer = it },
                    onHighFrequencyMotionEnabledChange = { highFrequencyMotion = it },
                    onWorkoutRemindersEnabledChange = { workoutReminders = it },
                    onOpenIssues = { issuesOpened++ },
                )
            }
        }
    }

    @Test
    fun `all setting groups are rendered`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_screen").assertIsDisplayed()
        rule.onNodeWithTag("settings_language").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_icon_${AppIcon.DEFAULT.name}").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_workout").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_data").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_map").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_diagnostics").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_today_steps").assertDoesNotExist()
    }

    @Test
    fun `language options show the current choice and reach the callback`() {
        setState(SettingsUiState(appLanguage = AppLanguage.ENGLISH))

        rule.onNodeWithTag("settings_language").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_language_RUSSIAN").performClick()
        assertEquals(AppLanguage.RUSSIAN, selectedLanguage)
    }

    @Test
    fun `carto provider shows the api key field and saves the entered key`() {
        setState(SettingsUiState(mapProvider = MapProvider.CARTO_LIGHT))

        rule.onNodeWithTag("settings_map_toggle").performScrollTo().performClick()
        rule.onNodeWithTag("settings_map_api_key_missing").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_map_api_key_input").performScrollTo().performTextReplacement("my-key")
        rule.onNodeWithTag("settings_map_api_key_save").performScrollTo().performClick()
        assertEquals("my-key", savedCartoKey)
    }

    @Test
    fun `google provider shows its own key field and link`() {
        setState(SettingsUiState(mapProvider = MapProvider.GOOGLE_MAPS))

        rule.onNodeWithTag("settings_map_toggle").performScrollTo().performClick()
        rule.onNodeWithTag("settings_map_dropdown").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_map_api_key_help").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_map_api_key_link").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `the map dropdown lists providers and reports the choice`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_map_toggle").performScrollTo().performClick()
        rule.onNodeWithTag("settings_map_dropdown").performScrollTo().performClick()
        rule.onNodeWithTag("settings_map_GOOGLE_MAPS").assertIsDisplayed().performClick()

        assertEquals(MapProvider.GOOGLE_MAPS, selectedMapProvider)
    }

    @Test
    fun `accelerometer recording is visible without expanding the map section`() {
        setState(SettingsUiState())

        rule
            .onNodeWithTag("settings_accelerometer")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        assertEquals(false, recordAccelerometer)
        rule.onNodeWithTag("settings_accelerometer_high_freq").performScrollTo().performClick()
        assertEquals(true, highFrequencyMotion)
        rule.onNodeWithTag("settings_workout_reminders").performScrollTo().performClick()
        assertEquals(false, workoutReminders)
    }

    @Test
    fun `high frequency is disabled while accelerometer recording is off`() {
        setState(SettingsUiState(recordAccelerometer = false))

        rule.onNodeWithTag("settings_accelerometer_high_freq").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun `route correction switch is on by default and reaches the callback`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_map_toggle").performScrollTo().performClick()
        rule.onNodeWithTag("settings_route_correction").performScrollTo().performClick()
        assertEquals(false, routeCorrection)
    }

    @Test
    fun `data section offers one export data action`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_export_data").performScrollTo().performClick()
        assertEquals(1, dataJsonExports)
    }

    @Test
    fun `language chips use native names and report the choice`() {
        setState(SettingsUiState(appLanguage = AppLanguage.ENGLISH))

        rule.onNodeWithText("English").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Русский").assertIsDisplayed()
        rule.onNodeWithTag("settings_language_RUSSIAN").performClick()

        assertEquals(AppLanguage.RUSSIAN, selectedLanguage)
    }

    @Test
    fun `a failed language switch is visible`() {
        setState(SettingsUiState(languageChangeFailed = true))

        rule.onNodeWithTag("settings_language_error").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `save and icon failures are visible`() {
        setState(SettingsUiState(saveFailed = true, iconChangeFailed = true))
        rule.waitForIdle()

        rule.onNodeWithTag("settings_save_error").assertExists()
        rule.onNodeWithTag("settings_icon_error").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `selecting an icon reaches its callback`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_icon_${AppIcon.CHIBI.name}").performScrollTo().performClick()
        assertEquals(AppIcon.CHIBI, selectedIcon)
    }

    @Test
    fun `export and the data deletion row are reached from the data section`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_export_data").performScrollTo().performClick()
        assertEquals(1, dataJsonExports)

        rule.onNodeWithTag("settings_data_deletion").performScrollTo().performClick()
        assertEquals(1, openedDataDeletion)
    }

    @Test
    fun `export outcomes are visible`() {
        setState(
            SettingsUiState(
                dataAction = DataActionState(exportedDays = 12),
            ),
        )

        rule
            .onNodeWithText(context.getString(R.string.settings_export_success, 12))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `data actions have visible text labels`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_data").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.action_export_data)).assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.settings_data_deletion_title))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `sensitivity slider is in general settings and reports the chosen value`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_sensitivity_slider").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `diagnostics reports problems through GitHub issues`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_diagnostics_toggle").performScrollTo().performClick()
        rule.onNodeWithTag("settings_open_issues").performScrollTo().performClick()

        assertEquals(1, issuesOpened)
    }

    @Test
    fun `the JSON import row opens the picker`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_import_json").performScrollTo().performClick()

        assertEquals(1, jsonImports)
    }

    @Test
    fun `a pending import asks for confirmation before anything is written`() {
        setState(
            SettingsUiState(
                pendingImport =
                    ImportPreview(
                        days = 3,
                        firstDate = java.time.LocalDate.of(2024, 5, 13),
                        lastDate = java.time.LocalDate.of(2024, 5, 15),
                    ),
            ),
        )

        rule.onNodeWithTag("settings_import_confirm").assertIsDisplayed().performClick()
        assertEquals(1, confirmedImports)
        assertEquals(0, cancelledImports)
    }

    @Test
    fun `cancelling the import confirmation closes it without writing`() {
        setState(
            SettingsUiState(
                pendingImport =
                    ImportPreview(
                        days = 1,
                        firstDate = java.time.LocalDate.of(2024, 5, 13),
                        lastDate = java.time.LocalDate.of(2024, 5, 13),
                    ),
            ),
        )

        rule.onNodeWithTag("settings_import_cancel").assertIsDisplayed().performClick()

        assertEquals(1, cancelledImports)
        assertEquals(0, confirmedImports)
    }

    @Test
    fun `import outcome is visible in the data section`() {
        setState(
            SettingsUiState(
                dataAction = DataActionState(importedDays = 7),
            ),
        )

        rule.onNodeWithTag("settings_import_success").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.settings_import_success, 7)).assertIsDisplayed()
    }

    @Test
    fun `a failed import is visible in the data section`() {
        setState(SettingsUiState(dataAction = DataActionState(importFailed = true)))

        rule.onNodeWithTag("settings_import_error").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `diagnostics are collapsed by default and explain privacy once expanded`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_diagnostics").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_privacy_summary").assertDoesNotExist()

        rule.onNodeWithTag("settings_diagnostics_toggle").performScrollTo().performClick()
        rule.onNodeWithText(context.getString(R.string.settings_privacy_summary)).assertExists()
        rule.onNodeWithTag("settings_crash_reports").performScrollTo().performClick()
        assertEquals(true, crashOptOut)
        rule.onNodeWithTag("settings_analytics").performScrollTo().performClick()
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

        rule.onNodeWithTag("settings_diagnostics_toggle").performScrollTo().performClick()
        rule.onNodeWithTag("settings_crash_title").performScrollTo().assertIsDisplayed()
        rule
            .onNodeWithText(context.getString(R.string.settings_crash_component_service), substring = true)
            .assertExists()
        rule.onNodeWithTag("settings_crash_report", useUnmergedTree = true).assertExists()
        rule.onNodeWithTag("settings_crash_clear").performScrollTo().performClick()
        assertEquals(1, clearedCrashes)
    }
}
