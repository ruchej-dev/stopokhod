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
    private var editedSteps: Int? = null
    private var crashOptOut: Boolean? = null
    private var analyticsOptIn: Boolean? = null
    private var clearedCrashes = 0
    private var exports = 0
    private var deletes = 0
    private var selectedLanguage: AppLanguage? = null
    private var selectedMapProvider: MapProvider? = null
    private var savedCartoKey: String? = null
    private var savedGoogleKey: String? = null
    private var imports = 0
    private var confirmedImports = 0
    private var cancelledImports = 0
    private var openedHealthConnect = 0

    private fun setState(state: SettingsUiState) {
        rule.setContent {
            StopokhodTheme {
                SettingsScreen(
                    state = state,
                    onBack = {},
                    onAppIconSelect = { selectedIcon = it },
                    onSetTodaySteps = { editedSteps = it },
                    onLanguageSelect = { selectedLanguage = it },
                    onMapProviderSelect = { selectedMapProvider = it },
                    onCrashReportsOptOutChange = { crashOptOut = it },
                    onAnalyticsOptInChange = { analyticsOptIn = it },
                    onClearCrashReport = { clearedCrashes++ },
                    onExportCsv = { exports++ },
                    onDeleteAllData = { deletes++ },
                    onImportCsv = { imports++ },
                    onConfirmImport = { confirmedImports++ },
                    onCancelImport = { cancelledImports++ },
                    onOpenHealthConnect = { openedHealthConnect++ },
                    onCartoApiKeyChange = { savedCartoKey = it },
                    onGoogleApiKeyChange = { savedGoogleKey = it },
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
        rule.onNodeWithTag("settings_data").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_today_steps").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_diagnostics").performScrollTo().assertIsDisplayed()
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

        rule.onNodeWithTag("settings_map_api_key_missing").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_map_api_key_input").performScrollTo().performTextReplacement("my-key")
        rule.onNodeWithTag("settings_map_api_key_save").performScrollTo().performClick()
        assertEquals("my-key", savedCartoKey)
    }

    @Test
    fun `google provider shows its own key field and link`() {
        setState(SettingsUiState(mapProvider = MapProvider.GOOGLE_MAPS))

        rule.onNodeWithTag("settings_map_dropdown").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_map_api_key_help").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("settings_map_api_key_link").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `the map dropdown lists providers and reports the choice`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_map_dropdown").performScrollTo().performClick()
        rule.onNodeWithTag("settings_map_GOOGLE_MAPS").assertIsDisplayed().performClick()

        assertEquals(MapProvider.GOOGLE_MAPS, selectedMapProvider)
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

        rule.onNodeWithText(context.getString(R.string.settings_save_error)).assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.settings_icon_error)).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `selecting an icon reaches its callback`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_icon_${AppIcon.CHIBI.name}").performScrollTo().performClick()
        assertEquals(AppIcon.CHIBI, selectedIcon)
    }

    @Test
    fun `editing today's steps validates the input and sends the new count`() {
        setState(SettingsUiState(todaySteps = 500))

        rule.onNodeWithTag("settings_edit_today").performScrollTo().performClick()
        rule.onNodeWithTag("settings_today_steps_input").assertIsDisplayed()

        rule.onNodeWithTag("settings_today_steps_input").performTextReplacement("")
        rule.onNodeWithTag("settings_today_steps_input").performScrollTo()
        rule.onNodeWithTag("settings_today_steps_error", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("settings_today_steps_save").performScrollTo().assertIsNotEnabled()
        assertEquals(null, editedSteps)

        rule.onNodeWithTag("settings_today_steps_input").performTextReplacement("1234")
        rule.onNodeWithTag("settings_today_steps_save").performScrollTo().performClick()

        assertEquals(1_234, editedSteps)
        rule.onNodeWithTag("settings_today_steps_input").assertDoesNotExist()
    }

    @Test
    fun `cancelling the step edit sends nothing`() {
        setState(SettingsUiState(todaySteps = 500))

        rule.onNodeWithTag("settings_edit_today").performScrollTo().performClick()
        rule.onNodeWithTag("settings_today_steps_input").performTextReplacement("900")
        rule.onNodeWithTag("settings_today_steps_cancel").performScrollTo().performClick()

        assertEquals(null, editedSteps)
        rule.onNodeWithTag("settings_today_steps_input").assertDoesNotExist()
        rule.onNodeWithTag("settings_today_steps_value").assertIsDisplayed()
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
    fun `the import button opens the picker`() {
        setState(SettingsUiState())

        rule.onNodeWithTag("settings_import_csv").performScrollTo().performClick()

        assertEquals(1, imports)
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
