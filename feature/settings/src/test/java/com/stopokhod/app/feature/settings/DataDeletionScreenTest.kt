package com.stopokhod.app.feature.settings

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** State and dialog coverage of the dedicated data deletion screen. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DataDeletionScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var retention: Int? = null
    private var moveAllCalls = 0
    private var restoreId: Long? = null
    private var emptyTrashCalls = 0
    private var deleteAllCalls = 0
    private var cleanupMode: CleanupMode? = null
    private var cleanupShift: Long? = null
    private var olderYears: Int? = null
    private var cleanupDeleteCalls = 0
    private var exportCalls = 0

    private fun setContent(state: DataDeletionUiState) {
        rule.setContent {
            StopokhodTheme {
                DataDeletionScreen(
                    state = state,
                    onBack = {},
                    onRetentionDaysChange = { retention = it },
                    onMoveAllToTrash = { moveAllCalls++ },
                    onRestore = { restoreId = it },
                    onEmptyTrash = { emptyTrashCalls++ },
                    onDeleteAllData = { deleteAllCalls++ },
                    onCleanupModeChange = { cleanupMode = it },
                    onCleanupShift = { cleanupShift = it },
                    onCleanupOlderYearsChange = { olderYears = it },
                    onDeleteCleanupPeriod = { cleanupDeleteCalls++ },
                    onExportData = { exportCalls++ },
                )
            }
        }
    }

    private fun trashItem(id: Long = 5L) =
        TrashWorkoutUi(
            id = id,
            startedAtEpochMs = 1_714_000_000_000L,
            deletedAtEpochMs = 1_714_086_400_000L,
            distanceMeters = 1_300f,
            steps = 1_628,
            hasRoute = true,
            remainingDays = 5,
        )

    @Test
    fun `the screen shows retention choices and reports the selected days`() {
        setContent(DataDeletionUiState(activeWorkouts = 2, retentionDays = 7))

        rule.onNodeWithTag("data_deletion_screen").assertIsDisplayed()
        rule.onNodeWithTag("data_deletion_trash_empty").assertIsDisplayed()
        rule.onNodeWithTag("data_deletion_retention_1").assertIsDisplayed()
        rule.onNodeWithTag("data_deletion_retention_7").assertIsDisplayed()
        rule.onNodeWithTag("data_deletion_retention_3").performClick()

        assertEquals(3, retention)
    }

    @Test
    fun `moving all workouts asks for confirmation before moving`() {
        setContent(DataDeletionUiState(activeWorkouts = 2))

        rule.onNodeWithTag("data_deletion_screen").performScrollToNode(hasTestTag("data_deletion_move_all"))
        rule.onNodeWithTag("data_deletion_move_all").performClick()
        assertEquals(0, moveAllCalls)
        rule.onNodeWithTag("data_deletion_move_all_cancel").performClick()
        assertEquals(0, moveAllCalls)

        rule.onNodeWithTag("data_deletion_move_all").performClick()
        rule.onNodeWithTag("data_deletion_move_all_confirm").performClick()
        assertEquals(1, moveAllCalls)
    }

    @Test
    fun `move all is disabled when there are no active workouts`() {
        setContent(DataDeletionUiState(activeWorkouts = 0))

        rule.onNodeWithTag("data_deletion_screen").performScrollToNode(hasTestTag("data_deletion_move_all"))
        rule.onNodeWithTag("data_deletion_move_all").assertIsNotEnabled()
    }

    @Test
    fun `a trash item shows its lifetime and can be restored`() {
        setContent(DataDeletionUiState(activeWorkouts = 1, trash = persistentListOf(trashItem())))

        rule.onNodeWithTag("data_deletion_screen").performScrollToNode(hasTestTag("data_deletion_trash_5"))
        rule.onNodeWithTag("data_deletion_trash_5").assertIsDisplayed()
        rule.onNodeWithText(context.getString(R.string.data_deletion_restore)).assertIsDisplayed()
        rule.onNodeWithTag("data_deletion_restore_5").performClick()

        assertEquals(5L, restoreId)
    }

    @Test
    fun `emptying the trash asks for confirmation`() {
        setContent(DataDeletionUiState(trash = persistentListOf(trashItem())))

        rule.onNodeWithTag("data_deletion_screen").performScrollToNode(hasTestTag("data_deletion_empty_trash"))
        rule.onNodeWithTag("data_deletion_empty_trash").performClick()
        assertEquals(0, emptyTrashCalls)
        rule.onNodeWithTag("data_deletion_empty_trash_confirm").performClick()
        assertEquals(1, emptyTrashCalls)
    }

    @Test
    fun `deleting all app data requires confirmation`() {
        setContent(DataDeletionUiState())

        rule.onNodeWithTag("data_deletion_screen").performScrollToNode(hasTestTag("data_deletion_delete_all"))
        rule.onNodeWithTag("data_deletion_delete_all").performClick()
        assertEquals(0, deleteAllCalls)
        rule.onNodeWithTag("data_deletion_delete_all_cancel").performClick()
        assertEquals(0, deleteAllCalls)

        rule.onNodeWithTag("data_deletion_delete_all").performClick()
        rule.onNodeWithTag("data_deletion_delete_all_confirm").performClick()
        assertEquals(1, deleteAllCalls)
    }

    @Test
    fun `action outcomes and failures are visible`() {
        setContent(DataDeletionUiState(action = DeletionActionState(movedToTrash = true)))

        rule.onNodeWithTag("data_deletion_screen").performScrollToNode(hasTestTag("data_deletion_message"))
        rule
            .onNodeWithText(context.getString(R.string.data_deletion_moved_message))
            .assertIsDisplayed()
    }

    @Test
    fun `a failed action shows an error message`() {
        setContent(DataDeletionUiState(action = DeletionActionState(failed = true)))

        rule.onNodeWithTag("data_deletion_screen").performScrollToNode(hasTestTag("data_deletion_message"))
        rule.onNodeWithText(context.getString(R.string.settings_delete_error)).assertIsDisplayed()
    }
}
