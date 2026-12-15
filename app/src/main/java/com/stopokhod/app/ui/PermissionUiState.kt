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
)
