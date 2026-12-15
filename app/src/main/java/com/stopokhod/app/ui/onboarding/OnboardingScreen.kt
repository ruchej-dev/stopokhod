package com.stopokhod.app.ui.onboarding

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.stopokhod.app.R
import com.stopokhod.app.core.designsystem.components.SectionCard
import com.stopokhod.app.core.designsystem.components.SectionDescription
import com.stopokhod.app.core.designsystem.theme.Dimensions
import com.stopokhod.app.core.designsystem.theme.Spacing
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
                .background(MaterialTheme.colorScheme.background)
                .testTag("onboarding_screen")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Dimensions.screenHorizontal)
                .padding(top = Spacing.xxl, bottom = Spacing.xxl),
    ) {
        Text(
            text = stringResource(R.string.onboarding_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(Spacing.sm))
        SectionDescription(
            text = stringResource(R.string.onboarding_intro),
            modifier = Modifier.testTag("onboarding_intro"),
        )
        Spacer(Modifier.height(Spacing.lg))
        OnboardingReasons()
        Spacer(Modifier.height(Spacing.lg))
        SectionDescription(
            text = stringResource(R.string.onboarding_footer),
            modifier = Modifier.testTag("onboarding_footer"),
        )
        Spacer(Modifier.height(Spacing.lg))
        Button(
            onClick = onAllow,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimensions.touchTarget)
                    .testTag("onboarding_allow"),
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
        Spacer(Modifier.height(Spacing.xs))
        TextButton(
            onClick = onSkip,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = Dimensions.touchTarget)
                    .testTag("onboarding_skip"),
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
        iconRes = R.drawable.ic_onboarding_activity,
        testTag = "onboarding_activity",
    )
    Spacer(Modifier.height(Spacing.md))
    OnboardingCard(
        title = stringResource(R.string.onboarding_notifications_title),
        body = stringResource(R.string.onboarding_notifications_body),
        iconRes = R.drawable.ic_onboarding_notifications,
        testTag = "onboarding_notifications",
    )
    Spacer(Modifier.height(Spacing.md))
    OnboardingCard(
        title = stringResource(R.string.onboarding_battery_title),
        body = stringResource(R.string.onboarding_battery_body),
        iconRes = R.drawable.ic_onboarding_battery,
        testTag = "onboarding_battery",
    )
}

@Composable
private fun OnboardingCard(
    title: String,
    body: String,
    iconRes: Int,
    testTag: String,
) {
    SectionCard(modifier = Modifier.testTag(testTag)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier =
                    Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(Dimensions.iconSize),
                )
            }
            Spacer(Modifier.width(Spacing.md))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(Spacing.sm))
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
