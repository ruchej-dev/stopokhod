package com.stopokhod.app

import android.app.Application
import com.stopokhod.app.core.data.diagnostics.CrashComponent
import com.stopokhod.app.core.data.diagnostics.CrashContext
import com.stopokhod.app.di.AppEntryPoint
import dagger.hilt.EntryPoints
import dagger.hilt.android.HiltAndroidApp

/**
 * Application object without dependencies or state: Hilt owns the graph and [AppEntryPoint]
 * exposes the startup initializer (docs/AUDIT.md A1, A11).
 */
@HiltAndroidApp
class StopokhodApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val entryPoint = EntryPoints.get(this, AppEntryPoint::class.java)
        CrashContext.mark(CrashComponent.APP)
        entryPoint.crashReporting().install()
        entryPoint.initializer().initialize()
        entryPoint.widgetUpdater().start()
    }
}
