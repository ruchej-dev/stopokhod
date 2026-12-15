package com.stopokhod.app.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.stopokhod.app.R
import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.diagnostics.AnalyticsEvent
import com.stopokhod.app.core.data.diagnostics.CrashComponent
import com.stopokhod.app.core.data.diagnostics.CrashContext
import com.stopokhod.app.core.data.tracking.TrackingController
import com.stopokhod.app.core.designsystem.theme.StopokhodTheme
import com.stopokhod.app.core.tracking.TrackingIntents
import com.stopokhod.app.core.tracking.TrackingPermissions
import com.stopokhod.app.core.workout.WorkoutIntents
import com.stopokhod.app.core.workout.WorkoutPermissions
import com.stopokhod.app.di.AppEntryPoint
import com.stopokhod.app.ui.onboarding.OnboardingState
import com.stopokhod.app.ui.onboarding.OnboardingViewModel
import dagger.hilt.EntryPoints
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val entryPoint: AppEntryPoint by lazy {
        EntryPoints.get(applicationContext, AppEntryPoint::class.java)
    }
    private val stepRepository: StepRepository get() = entryPoint.stepRepository()
    private val trackingController: TrackingController get() = entryPoint.trackingController()
    private val analytics get() = entryPoint.analyticsTracker()
    private val widgetUpdater get() = entryPoint.widgetUpdater()
    private val onboardingViewModel: OnboardingViewModel by viewModels()

    private var permissionState by mutableStateOf(PermissionUiState())
    private var openToday by mutableStateOf(false)
    private var openWorkout by mutableStateOf(false)
    private var requestedAutomatically = false
    private var activityPermissionRequested = false
    private val permissionPrefs by lazy { getSharedPreferences(PERMISSION_PREFS, MODE_PRIVATE) }

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refreshPermissionState()
            startTrackingIfAllowed()
        }
    private val locationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refreshPermissionState()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition {
            onboardingViewModel.state.value == OnboardingState.Loading
        }
        super.onCreate(savedInstanceState)
        activityPermissionRequested = permissionPrefs.getBoolean(KEY_ACTIVITY_REQUESTED, false)
        CrashContext.mark(CrashComponent.APP)
        analytics.track(AnalyticsEvent.APP_OPENED)
        if (intent?.action == ACTION_SHOW_PERMISSIONS_RATIONALE) {
            // Health Connect asks the app for its privacy rationale (docs/REFACTOR_PLAN.md R6.6).
            openUrl(PRIVACY_POLICY_URL)
            finish()
            return
        }
        enableEdgeToEdge()
        refreshPermissionState()
        openToday = consumeOpenToday(intent)
        openWorkout = consumeOpenWorkout(intent)
        setContent {
            val onboardingState by onboardingViewModel.state.collectAsStateWithLifecycle()
            // Ask once per process launch, after the first-run explanation. Repeated automatic
            // requests on every resume are indistinguishable from a broken app (docs/AUDIT.md B1).
            LaunchedEffect(onboardingState, permissionState.activityRecognitionGranted) {
                if (
                    onboardingState == OnboardingState.Hidden &&
                    !permissionState.activityRecognitionGranted &&
                    !requestedAutomatically
                ) {
                    requestedAutomatically = true
                    requestMissingPermissions()
                }
            }
            StopokhodTheme {
                MainScreen(
                    permissionState = permissionState,
                    onboardingState = onboardingState,
                    onOnboardingAllow = {
                        requestedAutomatically = true
                        requestMissingPermissions()
                        onboardingViewModel.finish()
                    },
                    onOnboardingSkip = {
                        requestedAutomatically = true
                        onboardingViewModel.finish()
                    },
                    onGrantPermission = ::requestMissingPermissions,
                    onOpenAppSettings = ::openAppSettings,
                    onOpenBatterySettings = ::openBatterySettings,
                    onRequestLocation = ::requestLocationPermissions,
                    openToday = openToday,
                    onOpenTodayHandled = { openToday = false },
                    openWorkout = openWorkout,
                    onOpenWorkoutHandled = { openWorkout = false },
                    onShareText = ::shareText,
                    onCopyText = ::copyText,
                    onOpenUrl = ::openUrl,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (consumeOpenToday(intent)) openToday = true
        if (consumeOpenWorkout(intent)) openWorkout = true
    }

    override fun onResume() {
        super.onResume()
        // The screen may stay open across midnight: close the previous day before rendering.
        stepRepository.syncDay()
        refreshPermissionState()
        startTrackingIfAllowed()
        lifecycleScope.launch { widgetUpdater.updateWidgets() }
    }

    private fun consumeOpenToday(intent: Intent?): Boolean {
        val open = intent?.getBooleanExtra(TrackingIntents.EXTRA_OPEN_TODAY, false) == true
        if (open) intent?.removeExtra(TrackingIntents.EXTRA_OPEN_TODAY)
        return open
    }

    private fun consumeOpenWorkout(intent: Intent?): Boolean {
        val open = intent?.getBooleanExtra(WorkoutIntents.EXTRA_OPEN_WORKOUT, false) == true
        if (open) intent?.removeExtra(WorkoutIntents.EXTRA_OPEN_WORKOUT)
        return open
    }

    private fun refreshPermissionState() {
        val canShowRationale =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                shouldShowRequestPermissionRationale(Manifest.permission.ACTIVITY_RECOGNITION)
        permissionState =
            PermissionUiState.of(
                activityRecognitionGranted = TrackingPermissions.hasActivityRecognition(this),
                canShowRationale = canShowRationale,
                requestedBefore = activityPermissionRequested,
                locationGranted = WorkoutPermissions.hasLocation(this),
            )
    }

    private fun requestMissingPermissions() {
        val missing = TrackingPermissions.missing(this)
        if (missing.isNotEmpty()) {
            markActivityPermissionRequested()
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    /** Remembers that the system dialog was shown; a tiny flag, written off the main thread. */
    private fun markActivityPermissionRequested() {
        if (activityPermissionRequested) return
        activityPermissionRequested = true
        lifecycleScope.launch(Dispatchers.IO) {
            permissionPrefs.edit().putBoolean(KEY_ACTIVITY_REQUESTED, true).apply()
        }
    }

    private fun requestLocationPermissions() {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            ),
        )
    }

    private fun openAppSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            ),
        )
    }

    /**
     * Opens the system battery-optimisation list; no `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`
     * permission and no direct whitelist request (Play policy, android-sensors-and-background
     * §3). Falls back to the app details page on devices without that screen.
     */
    private fun openBatterySettings() {
        val fallback =
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            )
        try {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No battery optimization settings screen; opening app settings", e)
            startActivity(fallback)
        } catch (e: SecurityException) {
            Log.w(TAG, "Battery optimization settings are not accessible; opening app settings", e)
            startActivity(fallback)
        }
    }

    private fun startTrackingIfAllowed() {
        lifecycleScope.launch { trackingController.startIfAllowed() }
    }

    private fun shareText(text: String) {
        val send =
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
        startActivity(Intent.createChooser(send, getString(R.string.route_share_chooser)))
    }

    private fun copyText(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.route_clip_label), text))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(this, R.string.route_copied, Toast.LENGTH_SHORT).show()
        }
    }

    private fun openUrl(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No activity can open the route link", e)
            Toast.makeText(this, R.string.route_open_error, Toast.LENGTH_SHORT).show()
        }
    }

    private companion object {
        const val TAG = "MainActivity"
        const val ACTION_SHOW_PERMISSIONS_RATIONALE = "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE"
        const val PRIVACY_POLICY_URL = "https://github.com/ruchej-dev/stopokhod/blob/main/docs/PRIVACY.md"
        const val PERMISSION_PREFS = "permission_state"
        const val KEY_ACTIVITY_REQUESTED = "activity_recognition_requested"
    }
}
