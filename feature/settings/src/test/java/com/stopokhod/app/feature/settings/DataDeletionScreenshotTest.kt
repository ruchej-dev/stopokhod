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
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** Reference screenshots of the data deletion, trash and period cleanup screen. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "en-w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DataDeletionScreenshotTest {
    @get:Rule
    val rule = createComposeRule()

    private val state =
        DataDeletionUiState(
            activeWorkouts = 3,
            trash =
                persistentListOf(
                    TrashWorkoutUi(
                        id = 5,
                        startedAtEpochMs = 1_714_000_000_000L,
                        deletedAtEpochMs = 1_714_086_400_000L,
                        distanceMeters = 1_300f,
                        steps = 1_628,
                        hasRoute = true,
                        remainingDays = 5,
                    ),
                ),
            storage =
                StorageUiState(
                    databaseBytes = 24L * 1024 * 1024,
                    workoutCount = 3,
                    stepDayCount = 365,
                    oldestWorkout = LocalDate.of(2024, 1, 10),
                    oldestStep = LocalDate.of(2024, 1, 1),
                    shouldSuggestArchive = true,
                ),
            cleanupMode = CleanupMode.OLDER_THAN,
            cleanupYear = 2024,
            cleanupOlderThanYears = 3,
            cleanupPreview = CleanupPreviewUiState(workoutCount = 1, stepDayCount = 30),
        )

    private fun capture(
        name: String,
        dark: Boolean = false,
    ) {
        rule.setContent {
            Themed(dark = dark) {
                DataDeletionScreen(state = state, onBack = {})
            }
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("$name.png")
    }

    @Test
    @Config(qualifiers = "ru-w411dp-h731dp-420dpi")
    fun `rustore data ru`() = capture("rustore_data_ru")

    @Test
    fun `data deletion en light font 100`() = capture("data_deletion_en_light_100")

    @Test
    fun `data deletion en dark font 100`() = capture("data_deletion_en_dark_100", dark = true)

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `data deletion ru light font 100`() = capture("data_deletion_ru_light_100")

    @Test
    @Config(qualifiers = "ru-w411dp-h891dp-xhdpi")
    fun `data deletion ru dark font 100`() = capture("data_deletion_ru_dark_100", dark = true)
}

@Composable
private fun Themed(
    dark: Boolean,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current.density
    CompositionLocalProvider(LocalDensity provides Density(density, 1f)) {
        StopokhodTheme(darkTheme = dark) {
            Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
                content()
            }
        }
    }
}
