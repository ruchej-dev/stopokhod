package com.stopokhod.app.ui

import androidx.annotation.StringRes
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.stopokhod.app.R
import com.stopokhod.app.ui.screens.ProfileScreen
import com.stopokhod.app.ui.screens.ReportScreen
import com.stopokhod.app.ui.screens.SettingsScreen
import com.stopokhod.app.ui.screens.TodayScreen

object Routes {
    const val TODAY = "today"
    const val REPORT = "report"
    const val PROFILE = "profile"
    const val SETTINGS = "settings"
}

private data class TabItem(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
)

private val tabs =
    listOf(
        TabItem(Routes.TODAY, R.string.nav_today, Icons.Filled.Home),
        TabItem(Routes.REPORT, R.string.nav_report, Icons.Filled.DateRange),
        TabItem(Routes.PROFILE, R.string.nav_profile, Icons.Filled.Person),
    )

@Composable
fun MainScreen() {
    // A single ViewModel for the whole app: all screens read the same repositories.
    val viewModel: StepsViewModel = viewModel()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    fun openSettings() = navController.navigate(Routes.SETTINGS) { launchSingleTop = true }

    Scaffold(
        bottomBar = {
            if (currentRoute != Routes.SETTINGS) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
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
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.TODAY,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.TODAY) {
                TodayScreen(viewModel = viewModel, onOpenSettings = ::openSettings)
            }
            composable(Routes.REPORT) {
                ReportScreen(viewModel = viewModel, onOpenSettings = ::openSettings)
            }
            composable(Routes.PROFILE) {
                ProfileScreen(viewModel = viewModel, onOpenSettings = ::openSettings)
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
            }
        }
    }
}
