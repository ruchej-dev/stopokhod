package com.stopokhod.app.feature.today

/** One-shot events of the Today screen. */
sealed interface TodayEvent {
    /** Today's steps crossed the daily goal: celebrate once with haptics and a short animation. */
    data object GoalReached : TodayEvent
}
