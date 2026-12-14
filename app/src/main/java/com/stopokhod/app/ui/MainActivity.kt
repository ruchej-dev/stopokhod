package com.stopokhod.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.stopokhod.app.data.StepRepository
import com.stopokhod.app.data.TrackingPermissions
import com.stopokhod.app.di.AppEntryPoint
import com.stopokhod.app.service.StepCounterService
import com.stopokhod.app.ui.theme.StopokhodTheme
import dagger.hilt.EntryPoints
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val stepRepository: StepRepository by lazy {
        EntryPoints.get(applicationContext, AppEntryPoint::class.java).stepRepository()
    }

    private var permissionState by mutableStateOf(PermissionUiState())
    private var requestedAutomatically = false

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            refreshPermissionState()
            startTrackingIfAllowed()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        refreshPermissionState()
        setContent {
            StopokhodTheme {
                MainScreen(
                    permissionState = permissionState,
                    onGrantPermission = ::requestMissingPermissions,
                    onOpenAppSettings = ::openAppSettings,
                )
            }
        }

        // Ask once per process launch. Repeated automatic requests on every resume are
        // indistinguishable from a broken app (docs/AUDIT.md B1).
        if (!permissionState.activityRecognitionGranted && !requestedAutomatically) {
            requestedAutomatically = true
            requestMissingPermissions()
        }
    }

    override fun onResume() {
        super.onResume()
        // The screen may stay open across midnight: close the previous day before rendering.
        stepRepository.syncDay()
        refreshPermissionState()
        startTrackingIfAllowed()
    }

    private fun refreshPermissionState() {
        permissionState =
            PermissionUiState(
                activityRecognitionGranted = TrackingPermissions.hasActivityRecognition(this),
                canRequestActivityRecognition =
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        shouldShowRequestPermissionRationale(Manifest.permission.ACTIVITY_RECOGNITION),
            )
    }

    private fun requestMissingPermissions() {
        val missing =
            buildList {
                if (!TrackingPermissions.hasActivityRecognition(this@MainActivity)) {
                    add(Manifest.permission.ACTIVITY_RECOGNITION)
                }
                if (!TrackingPermissions.hasNotifications(this@MainActivity)) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun openAppSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            ),
        )
    }

    private fun startTrackingIfAllowed() {
        if (TrackingPermissions.hasActivityRecognition(this)) {
            StepCounterService.start(this)
        }
    }
}
