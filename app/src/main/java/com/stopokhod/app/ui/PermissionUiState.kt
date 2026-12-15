package com.stopokhod.app.ui

/** Permission state that the UI uses to explain why tracking is not running. */
data class PermissionUiState(
    val activityRecognitionGranted: Boolean = false,
    /**
     * True while the system may still show the permission dialog.
     * False after a permanent denial: the user has to change it in the app settings.
     */
    val canRequestActivityRecognition: Boolean = false,
    /** Location access for optional workout route recording; does not block step counting. */
    val locationGranted: Boolean = true,
) {
    companion object {
        /**
         * Derives the UI state from the platform flags.
         *
         * `shouldShowRequestPermissionRationale` is false both before the first request and after a
         * permanent denial; [requestedBefore] distinguishes those two cases so that skipping the
         * onboarding still lets the card ask for the permission instead of sending the user to
         * system settings (docs/UI_AUDIT.md §2.4).
         */
        fun of(
            activityRecognitionGranted: Boolean,
            canShowRationale: Boolean,
            requestedBefore: Boolean,
            locationGranted: Boolean,
        ): PermissionUiState =
            PermissionUiState(
                activityRecognitionGranted = activityRecognitionGranted,
                canRequestActivityRecognition = canShowRationale || !requestedBefore,
                locationGranted = locationGranted,
            )
    }
}
