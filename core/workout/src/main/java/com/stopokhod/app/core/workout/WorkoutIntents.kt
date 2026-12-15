package com.stopokhod.app.core.workout

/** Intent contract between the workout UI, the notification and [WorkoutService]. */
object WorkoutIntents {
    const val ACTION_START = "com.stopokhod.app.action.START_WORKOUT"
    const val ACTION_PAUSE = "com.stopokhod.app.action.PAUSE_WORKOUT"
    const val ACTION_RESUME = "com.stopokhod.app.action.RESUME_WORKOUT"
    const val ACTION_LAP = "com.stopokhod.app.action.LAP_WORKOUT"
    const val ACTION_FINISH = "com.stopokhod.app.action.FINISH_WORKOUT"
    const val ACTION_START_CALIBRATION = "com.stopokhod.app.action.START_CALIBRATION"
    const val ACTION_STOP_CALIBRATION = "com.stopokhod.app.action.STOP_CALIBRATION"
    const val ACTION_CANCEL_CALIBRATION = "com.stopokhod.app.action.CANCEL_CALIBRATION"
    const val ACTION_START_LAP_MEASURE = "com.stopokhod.app.action.START_LAP_MEASURE"
    const val ACTION_PAUSE_LAP_MEASURE = "com.stopokhod.app.action.PAUSE_LAP_MEASURE"
    const val ACTION_RESUME_LAP_MEASURE = "com.stopokhod.app.action.RESUME_LAP_MEASURE"
    const val ACTION_FINISH_LAP_MEASURE = "com.stopokhod.app.action.FINISH_LAP_MEASURE"
    const val ACTION_CANCEL_LAP_MEASURE = "com.stopokhod.app.action.CANCEL_LAP_MEASURE"

    /** Workout kind name (`WorkoutKind`); missing or unknown means FREE. */
    const val EXTRA_KIND = "com.stopokhod.app.extra.WORKOUT_KIND"

    /** Lap length in meters (LAPS mode); values `<= 0` mean not set. */
    const val EXTRA_LAP_LENGTH_METERS = "com.stopokhod.app.extra.LAP_LENGTH_METERS"

    /** True when automatic laps are enabled (LAPS mode). */
    const val EXTRA_AUTO_LAP = "com.stopokhod.app.extra.AUTO_LAP"

    /** Goal in laps; values `<= 0` mean no goal. */
    const val EXTRA_GOAL_LAPS = "com.stopokhod.app.extra.GOAL_LAPS"

    /** True when the user asked to record the GPS route of this workout. */
    const val EXTRA_RECORD_ROUTE = "com.stopokhod.app.extra.RECORD_ROUTE"

    /** True when a FREE workout should use GPS distance and speed. */
    const val EXTRA_USE_GPS_DISTANCE = "com.stopokhod.app.extra.USE_GPS_DISTANCE"

    /** Set on the launch intent of a notification tap: open the Workout tab. */
    const val EXTRA_OPEN_WORKOUT = "com.stopokhod.app.extra.OPEN_WORKOUT"

    const val NO_AUTO_LAP = -1f

    const val NO_GOAL_LAPS = -1
}
