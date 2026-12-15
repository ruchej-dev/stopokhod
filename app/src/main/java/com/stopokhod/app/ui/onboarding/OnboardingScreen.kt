package com.stopokhod.app.ui.onboarding

import android.content.res.Configuration
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.stopokhod.app.R
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.SectionDescription
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme

/**
 * Short first-run explanation of the permissions and battery settings, shown before any system
 * dialog (docs/REFACTOR_PLAN.md R6.4).
 */
@Composable
fun OnboardingScreen(
    permissionsAlreadyGranted: Boolean = false,
    onAllow: () -> Unit = {},
    onSkip: () -> Unit = {},
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag("onboarding_screen")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 24.dp, bottom = 24.dp),
    ) {
        Text(
            text = stringResource(R.string.onboarding_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        SectionDescription(
            text = stringResource(R.string.onboarding_intro),
            modifier = Modifier.testTag("onboarding_intro"),
        )
        Spacer(Modifier.height(16.dp))
        OnboardingReasons()
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onAllow,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("onboarding_allow"),
        ) {
            Text(
                stringResource(
                    if (permissionsAlreadyGranted) {
                        R.string.onboarding_continue
                    } else {
                        R.string.onboarding_allow
                    },
                ),
            )
        }
        Spacer(Modifier.height(4.dp))
        TextButton(
            onClick = onSkip,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("onboarding_skip"),
        ) {
            Text(stringResource(R.string.onboarding_skip))
        }
    }
}

@Composable
private fun OnboardingReasons() {
    OnboardingCard(
        title = stringResource(R.string.onboarding_activity_title),
        body = stringResource(R.string.onboarding_activity_body),
        testTag = "onboarding_activity",
    )
    Spacer(Modifier.height(12.dp))
    OnboardingCard(
        title = stringResource(R.string.onboarding_notifications_title),
        body = stringResource(R.string.onboarding_notifications_body),
        testTag = "onboarding_notifications",
    )
    Spacer(Modifier.height(12.dp))
    OnboardingCard(
        title = stringResource(R.string.onboarding_battery_title),
        body = stringResource(R.string.onboarding_battery_body),
        testTag = "onboarding_battery",
    )
}

@Composable
private fun OnboardingCard(
    title: String,
    body: String,
    testTag: String,
) {
    SectionCard(
        title = title,
        modifier = Modifier.testTag(testTag),
    ) {
        SectionDescription(text = body)
    }
}

@Preview(name = "Onboarding · light", showBackground = true, widthDp = 360, heightDp = 800)
@Preview(
    name = "Onboarding · dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 800,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Preview(name = "Onboarding · ru", showBackground = true, widthDp = 360, heightDp = 800, locale = "ru")
@Preview(name = "Onboarding · font 200%", showBackground = true, widthDp = 360, heightDp = 800, fontScale = 2f)
@Composable
private fun OnboardingScreenPreview() {
    StopokhodTheme {
        OnboardingScreen()
    }
}
