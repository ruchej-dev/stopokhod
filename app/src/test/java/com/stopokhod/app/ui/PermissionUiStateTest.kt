package com.stopokhod.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Permission card logic, including the onboarding "Not now" path (docs/UI_AUDIT.md §2.4). */
class PermissionUiStateTest {
    @Test
    fun `before the first request the card may ask for the permission`() {
        val state =
            PermissionUiState.of(
                activityRecognitionGranted = false,
                canShowRationale = false,
                requestedBefore = false,
                locationGranted = false,
            )

        assertTrue(state.canRequestActivityRecognition)
        assertFalse(state.locationGranted)
    }

    @Test
    fun `after one denial the system dialog is still available`() {
        val state =
            PermissionUiState.of(
                activityRecognitionGranted = false,
                canShowRationale = true,
                requestedBefore = true,
                locationGranted = true,
            )

        assertTrue(state.canRequestActivityRecognition)
    }

    @Test
    fun `after a permanent denial the card sends the user to system settings`() {
        val state =
            PermissionUiState.of(
                activityRecognitionGranted = false,
                canShowRationale = false,
                requestedBefore = true,
                locationGranted = true,
            )

        assertFalse(state.canRequestActivityRecognition)
    }

    @Test
    fun `a granted permission is reported as granted`() {
        val state =
            PermissionUiState.of(
                activityRecognitionGranted = true,
                canShowRationale = false,
                requestedBefore = true,
                locationGranted = true,
            )

        assertTrue(state.activityRecognitionGranted)
    }
}
