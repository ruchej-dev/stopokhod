package com.stopokhod.app.data.settings

import android.content.Context
import com.stopokhod.app.data.AppIcon
import com.stopokhod.app.data.AppIconManager

/**
 * Platform side of the switchable launcher icon.
 *
 * Extracted so that [SettingsRepository] can be unit-tested without `PackageManager` and so that
 * the repository does not call the framework on the main thread (docs/AUDIT.md A11, O3).
 */
interface AppIconGateway {
    /** Enables [icon] and disables the other aliases. */
    fun apply(icon: AppIcon): Result<Unit>

    /** Aliases the launcher can currently show; exactly one is the healthy state. */
    fun enabled(): List<AppIcon>
}

class SystemAppIconGateway(
    context: Context,
) : AppIconGateway {
    private val appContext = context.applicationContext

    override fun apply(icon: AppIcon): Result<Unit> = AppIconManager.apply(appContext, icon)

    override fun enabled(): List<AppIcon> = AppIconManager.enabled(appContext)
}
