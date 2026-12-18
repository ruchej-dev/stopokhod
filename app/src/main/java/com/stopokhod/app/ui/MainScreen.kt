package com.stopokhod.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.stopokhod.app.core.designsystem.theme.Dimensions
import com.stopokhod.app.feature.info.DebugRoute
import com.stopokhod.app.feature.info.InfoRoute
import com.stopokhod.app.feature.profile.CalibrationRoute
import com.stopokhod.app.feature.profile.ProfileRoute
import com.stopokhod.app.feature.report.ReportRoute
import com.stopokhod.app.feature.settings.DataDeletionRoute
import com.stopokhod.app.feature.settings.HealthConnectRoute
import com.stopokhod.app.feature.settings.SettingsRoute
import com.stopokhod.app.feature.today.TodayRoute
import com.stopokhod.app.feature.workout.LiveRouteMapRoute
import com.stopokhod.app.feature.workout.RouteMapRoute
import com.stopokhod.app.feature.workout.WorkoutRoute
import com.stopokhod.app.ui.components.PermissionCard
import com.stopokhod.app.ui.onboarding.OnboardingScreen
import com.stopokhod.app.ui.onboarding.OnboardingState
import kotlinx.serialization.Serializable
import com.stopokhod.app.core.workout.R as WorkoutCoreR
import com.stopokhod.app.feature.profile.R as ProfileR
import com.stopokhod.app.feature.report.R as ReportR
import com.stopokhod.app.feature.today.R as TodayR
import com.stopokhod.app.feature.workout.R as WorkoutR

/** Type-safe destinations; no string routes remain (docs/AUDIT.md A7). */
@Serializable
data object TodayDestination

@Serializable
data object ReportDestination

@Serializable
data object WorkoutDestination

@Serializable
data object CalibrationDestination

@Serializable
data class RouteMapDestination(
    val sessionId: Long,
)

@Serializable
data object LiveRouteMapDestination

@Serializable
data object ProfileDestination

@Serializable
data object SettingsDestination

@Serializable
data object DataDeletionDestination

@Serializable
data object HealthConnectDestination

@Serializable
data object InfoDestination

@Serializable
data object DebugDestination

private data class TabItem(
    val route: Any,
    @StringRes val labelRes: Int,
    val icon: TabIcon,
)

/** Bottom-bar icons: Material vectors for standard tabs, a resource for the custom turtle. */
private sealed interface TabIcon {
    data class Vector(
        val image: ImageVector,
    ) : TabIcon

    data class Resource(
        val id: Int,
    ) : TabIcon
}

/** Free, no-ads project support link from README (CloudTips). */
private const val SUPPORT_URL = "https://pay.cloudtips.ru/p/3f1bbf53"
private const val ISSUES_URL = "https://github.com/ruchej-dev/stopokhod/issues"

private val fullScreenDestinations =
    listOf(
        SettingsDestination::class,
        DataDeletionDestination::class,
        HealthConnectDestination::class,
        InfoDestination::class,
        DebugDestination::class,
        CalibrationDestination::class,
        RouteMapDestination::class,
        LiveRouteMapDestination::class,
    )

private val tabs =
    listOf(
        TabItem(TodayDestination, TodayR.string.nav_today, TabIcon.Vector(Icons.Filled.Home)),
        TabItem(ReportDestination, ReportR.string.nav_report, TabIcon.Resource(ReportR.drawable.ic_tab_report)),
        TabItem(
            WorkoutDestination,
            WorkoutR.string.nav_workout,
            TabIcon.Resource(WorkoutCoreR.drawable.ic_workout_run),
        ),
        TabItem(ProfileDestination, ProfileR.string.nav_profile, TabIcon.Vector(Icons.Filled.Person)),
    )

@Composable
fun MainScreen(
    permissionState: PermissionUiState = PermissionUiState(activityRecognitionGranted = true),
    onboardingState: OnboardingState = OnboardingState.Hidden,
    onOnboardingAllow: () -> Unit = {},
    onOnboardingSkip: () -> Unit = {},
    onGrantPermission: () -> Unit = {},
    onOpenBatterySettings: () -> Unit = {},
    onOpenAppSettings: () -> Unit = {},
    onRequestLocation: () -> Unit = {},
    openToday: Boolean = false,
    onOpenTodayHandled: () -> Unit = {},
    openWorkout: Boolean = false,
    onOpenWorkoutHandled: () -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
) {
    if (onboardingState == OnboardingState.Loading) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
        return
    }
    if (onboardingState == OnboardingState.Visible) {
        OnboardingScreen(
            permissionsAlreadyGranted = permissionState.activityRecognitionGranted,
            onAllow = onOnboardingAllow,
            onSkip = onOnboardingSkip,
        )
        return
    }
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar =
        fullScreenDestinations.none { route -> currentDestination?.hasRoute(route) == true }

    NotificationDeepLinks(
        navController = navController,
        openToday = openToday,
        onOpenTodayHandled = onOpenTodayHandled,
        openWorkout = openWorkout,
        onOpenWorkoutHandled = onOpenWorkoutHandled,
    )

    MainScaffoldContent(
        navController = navController,
        permissionState = permissionState,
        showBottomBar = showBottomBar,
        currentDestination = currentDestination,
        onGrantPermission = onGrantPermission,
        onOpenAppSettings = onOpenAppSettings,
        onOpenBatterySettings = onOpenBatterySettings,
        onRequestLocation = onRequestLocation,
        onOpenUrl = onOpenUrl,
    )
}

@Composable
private fun MainScaffoldContent(
    navController: NavHostController,
    permissionState: PermissionUiState,
    showBottomBar: Boolean,
    currentDestination: androidx.navigation.NavDestination?,
    onGrantPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRequestLocation: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                BottomBar(navController = navController, currentDestination = currentDestination)
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding)) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier =
                        Modifier
                            .widthIn(max = Dimensions.contentMaxWidth)
                            .fillMaxWidth()
                            .fillMaxHeight(),
                ) {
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
                        locationGranted = permissionState.locationGranted,
                        onRequestLocation = onRequestLocation,
                        onOpenLocationSettings = onOpenAppSettings,
                        onOpenBatterySettings = onOpenBatterySettings,
                        onOpenUrl = onOpenUrl,
                    )
                }
            }
        }
    }
}

/** Notification taps deep-link to Today and the Workout tab (docs/REFACTOR_PLAN.md R3.5). */
@Composable
private fun NotificationDeepLinks(
    navController: NavHostController,
    openToday: Boolean,
    onOpenTodayHandled: () -> Unit,
    openWorkout: Boolean,
    onOpenWorkoutHandled: () -> Unit,
) {
    LaunchedEffect(openToday) {
        if (!openToday) return@LaunchedEffect
        navController.navigate(TodayDestination) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
        onOpenTodayHandled()
    }
    LaunchedEffect(openWorkout) {
        if (!openWorkout) return@LaunchedEffect
        navController.navigate(WorkoutDestination) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
        onOpenWorkoutHandled()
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
                icon = { Icon(painter = tabIconPainter(tab.icon), contentDescription = null) },
                label = { Text(stringResource(tab.labelRes)) },
            )
        }
    }
}

@Composable
private fun tabIconPainter(icon: TabIcon): Painter =
    when (icon) {
        is TabIcon.Vector -> rememberVectorPainter(icon.image)
        is TabIcon.Resource -> painterResource(icon.id)
    }

/** Full-screen destinations that are not tabs: Settings, Health Connect, Info and Debug. */
private fun NavGraphBuilder.secondaryRoutes(
    navController: NavHostController,
    onOpenBatterySettings: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    composable<SettingsDestination> {
        SettingsRoute(
            onBack = { navController.popBackStack() },
            onOpenHealthConnect = {
                navController.navigate(HealthConnectDestination) { launchSingleTop = true }
            },
            onOpenDataDeletion = {
                navController.navigate(DataDeletionDestination) { launchSingleTop = true }
            },
            onOpenIssues = { onOpenUrl(ISSUES_URL) },
        )
    }
    composable<DataDeletionDestination> {
        DataDeletionRoute(onBack = { navController.popBackStack() })
    }
    composable<HealthConnectDestination> {
        HealthConnectRoute(onBack = { navController.popBackStack() })
    }
    composable<InfoDestination> {
        InfoRoute(
            onBack = { navController.popBackStack() },
            onOpenBatterySettings = onOpenBatterySettings,
            onOpenSupport = { onOpenUrl(SUPPORT_URL) },
        )
    }
    composable<DebugDestination> {
        DebugRoute(onBack = { navController.popBackStack() })
    }
}

@Composable
private fun AppNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
    locationGranted: Boolean = true,
    onRequestLocation: () -> Unit = {},
    onOpenLocationSettings: () -> Unit = {},
    onOpenBatterySettings: () -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
) {
    fun openSettings() = navController.navigate(SettingsDestination) { launchSingleTop = true }

    fun openInfo() = navController.navigate(InfoDestination) { launchSingleTop = true }

    fun openDebug() = navController.navigate(DebugDestination) { launchSingleTop = true }

    fun openCalibration() = navController.navigate(CalibrationDestination) { launchSingleTop = true }

    fun openRouteMap(sessionId: Long) =
        navController.navigate(RouteMapDestination(sessionId)) { launchSingleTop = true }

    fun openLiveRouteMap() = navController.navigate(LiveRouteMapDestination) { launchSingleTop = true }

    NavHost(
        navController = navController,
        startDestination = TodayDestination,
        modifier = modifier,
    ) {
        todayDestination(navController, ::openSettings, ::openInfo, ::openDebug, onOpenUrl)
        reportDestination(navController)
        workoutDestination(
            navController,
            locationGranted,
            onRequestLocation,
            onOpenLocationSettings,
            ::openRouteMap,
            ::openLiveRouteMap,
        )
        calibrationDestination(navController)
        routeMapDestination(navController, ::openSettings)
        liveRouteMapDestination(navController, ::openSettings)
        profileDestination(navController, ::openInfo, ::openSettings, ::openCalibration)
        secondaryRoutes(
            navController = navController,
            onOpenBatterySettings = onOpenBatterySettings,
            onOpenUrl = onOpenUrl,
        )
    }
}

private fun NavGraphBuilder.todayDestination(
    navController: NavHostController,
    openSettings: () -> Unit,
    openInfo: () -> Unit,
    openDebug: () -> Unit,
    onOpenUrl: (String) -> Unit,
) {
    composable<TodayDestination> {
        TodayRoute(
            onOpenInfo = openInfo,
            onOpenSettings = openSettings,
            onOpenDebug = openDebug,
            onOpenProfile = { navController.navigateToTab(ProfileDestination) },
            onOpenSupport = { onOpenUrl(SUPPORT_URL) },
        )
    }
}

private fun NavGraphBuilder.reportDestination(navController: NavHostController) {
    composable<ReportDestination> {
        ReportRoute(onOpenToday = { navController.navigateToTab(TodayDestination) })
    }
}

@Suppress("LongParameterList")
private fun NavGraphBuilder.workoutDestination(
    navController: NavHostController,
    locationGranted: Boolean,
    onRequestLocation: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    openRouteMap: (Long) -> Unit,
    openLiveRouteMap: () -> Unit,
) {
    composable<WorkoutDestination> {
        WorkoutRoute(
            locationGranted = locationGranted,
            onRequestLocation = onRequestLocation,
            onOpenLocationSettings = onOpenLocationSettings,
            onOpenRoute = openRouteMap,
            onOpenLiveRoute = openLiveRouteMap,
        )
    }
}

private fun NavGraphBuilder.calibrationDestination(navController: NavHostController) {
    composable<CalibrationDestination> { CalibrationRoute(onBack = { navController.popBackStack() }) }
}

private fun NavGraphBuilder.profileDestination(
    navController: NavHostController,
    openInfo: () -> Unit,
    openSettings: () -> Unit,
    openCalibration: () -> Unit,
) {
    composable<ProfileDestination> {
        ProfileRoute(
            onOpenInfo = openInfo,
            onOpenSettings = openSettings,
            onOpenCalibration = openCalibration,
        )
    }
}

private fun NavGraphBuilder.liveRouteMapDestination(
    navController: NavHostController,
    openSettings: () -> Unit,
) {
    composable<LiveRouteMapDestination> {
        LiveRouteMapRoute(
            onBack = { navController.popBackStack() },
            onOpenSettings = openSettings,
        )
    }
}

private fun NavGraphBuilder.routeMapDestination(
    navController: NavHostController,
    openSettings: () -> Unit,
) {
    composable<RouteMapDestination> { entry ->
        val destination = entry.toRoute<RouteMapDestination>()
        RouteMapRoute(
            sessionId = destination.sessionId,
            onBack = { navController.popBackStack() },
            onOpenSettings = openSettings,
        )
    }
}

private fun NavHostController.navigateToTab(route: Any) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
