package com.stopokhod.app.ui.onboarding

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** First-run explanation before the system permission dialogs (docs/REFACTOR_PLAN.md R6.4). */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    application = android.app.Application::class,
    qualifiers = "w411dp-h891dp-xhdpi",
)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OnboardingScreenTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var allowed = 0
    private var skipped = 0

    private fun setScreen(permissionsAlreadyGranted: Boolean = false) {
        rule.setContent {
            StopokhodTheme {
                OnboardingScreen(
                    permissionsAlreadyGranted = permissionsAlreadyGranted,
                    onAllow = { allowed++ },
                    onSkip = { skipped++ },
                )
            }
        }
    }

    @Test
    fun `all three permission explanations are shown before the dialogs`() {
        setScreen()

        rule.onNodeWithTag("onboarding_screen").assertIsDisplayed()
        rule.onNodeWithTag("onboarding_activity").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("onboarding_notifications").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("onboarding_battery").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("onboarding_allow").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `allow and skip reach their callbacks`() {
        setScreen()

        rule.onNodeWithTag("onboarding_allow").performScrollTo().performClick()
        rule.onNodeWithTag("onboarding_skip").performScrollTo().performClick()

        assertEquals(1, allowed)
        assertEquals(1, skipped)
    }

    @Test
    fun `an existing grant changes the primary button to continue`() {
        setScreen(permissionsAlreadyGranted = true)

        rule
            .onNodeWithTag("onboarding_allow")
            .performScrollTo()
            .assertTextEquals(context.getString(com.stopokhod.app.R.string.onboarding_continue))
        rule
            .onNodeWithText(context.getString(com.stopokhod.app.R.string.onboarding_skip))
            .assertIsDisplayed()
    }
}
