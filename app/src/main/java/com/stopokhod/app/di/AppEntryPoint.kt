package com.stopokhod.app.di

import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.di.DataInitializer
import com.stopokhod.app.core.data.diagnostics.AnalyticsTracker
import com.stopokhod.app.core.data.diagnostics.CrashReporting
import com.stopokhod.app.core.data.tracking.TrackingController
import com.stopokhod.app.widget.StepsWidgetUpdater
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Hilt accessor for the application object and the activity. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AppEntryPoint {
    fun initializer(): DataInitializer

    fun stepRepository(): StepRepository

    fun trackingController(): TrackingController

    fun crashReporting(): CrashReporting

    fun analyticsTracker(): AnalyticsTracker

    fun widgetUpdater(): StepsWidgetUpdater
}
