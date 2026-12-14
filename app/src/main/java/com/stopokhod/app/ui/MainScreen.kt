package com.stopokhod.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.stopokhod.app.feature.info.InfoRoute
import com.stopokhod.app.feature.profile.ProfileRoute
import com.stopokhod.app.feature.report.ReportRoute
import com.stopokhod.app.feature.settings.SettingsRoute
import com.stopokhod.app.feature.today.TodayRoute
import com.stopokhod.app.ui.components.PermissionCard
import kotlinx.serialization.Serializable
import com.stopokhod.app.feature.profile.R as ProfileR
import com.stopokhod.app.feature.report.R as ReportR
import com.stopokhod.app.feature.today.R as TodayR

/** Type-safe destinations; no string routes remain (docs/AUDIT.md A7). */
@Serializable
data object TodayDestination

@Serializable
data object ReportDestination

@Serializable
data object ProfileDestination

@Serializable
data object SettingsDestination

@Serializable
data object InfoDestination

private data class TabItem(
    val route: Any,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
)

private val tabs =
    listOf(
        TabItem(TodayDestination, TodayR.string.nav_today, Icons.Filled.Home),
        TabItem(ReportDestination, ReportR.string.nav_report, Icons.Filled.DateRange),
        TabItem(ProfileDestination, ProfileR.string.nav_profile, Icons.Filled.Person),
    )

@Composable
fun MainScreen(
    permissionState: PermissionUiState = PermissionUiState(activityRecognitionGranted = true),
    onGrantPermission: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    openToday: Boolean = false,
    onOpenTodayHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val onSettings = currentDestination?.hasRoute(SettingsDestination::class) == true
    val onInfo = currentDestination?.hasRoute(InfoDestination::class) == true

    // Notification tap deep-links to Today even when another tab is open (docs/REFACTOR_PLAN.md R3.5).
    LaunchedEffect(openToday) {
        if (!openToday) return@LaunchedEffect
        navController.navigate(TodayDestination) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
        onOpenTodayHandled()
    }

    Scaffold(
        bottomBar = {
            if (!onSettings && !onInfo) {
                BottomBar(navController = navController, currentDestination = currentDestination)
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            if (!permissionState.activityRecognitionGranted) {
                PermissionCard(
                    canRequest = permissionState.canRequestActivityRecognition,
                    onGrant = onGrantPermission,
                    onOpenSettings = onOpenAppSettings,
                )
            }
            AppNavHost(
                navController = navController,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BottomBar(
    navController: NavHostController,
    currentDestination: androidx.navigation.NavDestination?,
) {
    NavigationBar {
        tabs.forEach { tab ->
            val selected = currentDestination?.hasRoute(tab.route::class) == true
            NavigationBarItem(
                selected = selected,
                onClick = {
                    navController.navigate(tab.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                icon = { Icon(tab.icon, contentDescription = null) },
                label = { Text(stringResource(tab.labelRes)) },
            )
        }
    }
}

@Composable
private fun AppNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    fun openSettings() = navController.navigate(SettingsDestination) { launchSingleTop = true }

    fun openInfo() = navController.navigate(InfoDestination) { launchSingleTop = true }

    NavHost(
        navController = navController,
        startDestination = TodayDestination,
        modifier = modifier,
    ) {
        composable<TodayDestination> {
            TodayRoute(onOpenInfo = ::openInfo, onOpenSettings = ::openSettings)
        }
        composable<ReportDestination> {
            ReportRoute(onOpenInfo = ::openInfo, onOpenSettings = ::openSettings)
        }
        composable<ProfileDestination> {
            ProfileRoute(onOpenInfo = ::openInfo, onOpenSettings = ::openSettings)
        }
        composable<SettingsDestination> {
            SettingsRoute(onBack = { navController.popBackStack() })
        }
        composable<InfoDestination> {
            InfoRoute(onBack = { navController.popBackStack() })
        }
    }
}
