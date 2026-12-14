package com.stopokhod.app.core.data.di

import com.stopokhod.app.core.data.diagnostics.AnalyticsTracker
import com.stopokhod.app.core.data.diagnostics.CrashReporter
import com.stopokhod.app.core.data.diagnostics.CrashReporting
import com.stopokhod.app.core.data.diagnostics.LocalAnalyticsTracker
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Hilt bindings for local crash reporting and opt-in analytics. */
@Module
@InstallIn(SingletonComponent::class)
internal interface DiagnosticsModule {
    @Binds
    @Singleton
    fun analyticsTracker(impl: LocalAnalyticsTracker): AnalyticsTracker

    @Binds
    @Singleton
    fun crashReporting(impl: CrashReporter): CrashReporting
}
