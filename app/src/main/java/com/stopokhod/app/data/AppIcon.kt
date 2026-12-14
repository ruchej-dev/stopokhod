package com.stopokhod.app.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.stopokhod.app.R

/** App icon variants. Every variant maps to an activity-alias in the manifest. */
enum class AppIcon(
    val alias: String,
    @StringRes val titleRes: Int,
    @DrawableRes val preview: Int,
) {
    WARM("LauncherWarm", R.string.icon_warm, R.drawable.icon_preview_warm),
    BADGE("LauncherBadge", R.string.icon_badge, R.drawable.icon_preview_badge),
    CHIBI("LauncherChibi", R.string.icon_chibi, R.drawable.icon_preview_chibi),
    HEAD("LauncherHead", R.string.icon_head, R.drawable.icon_preview_head),
    ;

    companion object {
        val DEFAULT: AppIcon = WARM

        fun byName(name: String?): AppIcon = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/**
 * Switches the launcher icon.
 *
 * Several activity-alias entries with different icons are declared in the manifest and exactly
 * one of them is enabled. Switching means enabling the selected alias and disabling the others
 * through [PackageManager].
 */
object AppIconManager {
    private const val TAG = "AppIconManager"

    private fun component(
        context: Context,
        icon: AppIcon,
    ) = ComponentName(context, "${context.packageName}.ui.${icon.alias}")

    /**
     * Enables [icon] and disables the other aliases.
     *
     * The selected alias is enabled first so the app never loses its launcher icon. Failures are
     * collected instead of aborting: one broken alias must not leave two icons enabled.
     */
    fun apply(
        context: Context,
        icon: AppIcon,
    ): Result<Unit> {
        val pm = context.packageManager
        var failure: Throwable? = null

        fun setState(
            target: AppIcon,
            state: Int,
        ) {
            try {
                pm.setComponentEnabledSetting(component(context, target), state, PackageManager.DONT_KILL_APP)
            } catch (e: SecurityException) {
                failure = failure ?: e
                Log.w(TAG, "Cannot change state of ${target.name}", e)
            } catch (e: IllegalArgumentException) {
                failure = failure ?: e
                Log.w(TAG, "Alias ${target.alias} is not declared in the manifest", e)
            }
        }

        setState(icon, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        AppIcon.entries.filter { it != icon }.forEach {
            setState(it, PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        }

        val error = failure
        return if (error == null) Result.success(Unit) else Result.failure(error)
    }

    /**
     * Aliases the launcher can currently resolve to.
     *
     * Exactly one element is the healthy state. More than one happens after an app update: the
     * system drops the explicit component states back to the manifest, where the default alias is
     * enabled, while a previously switched alias stays enabled — the launcher then picks either
     * one (docs/AUDIT.md A11).
     */
    fun enabled(context: Context): List<AppIcon> {
        val pm = context.packageManager
        return AppIcon.entries.filter { isEnabled(pm, component(context, it)) }
    }

    private fun isEnabled(
        pm: PackageManager,
        component: ComponentName,
    ): Boolean =
        when (pm.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true

            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER,
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED,
            -> false

            // No explicit state: the manifest decides. Never treat DEFAULT as disabled, that is
            // how two icons end up enabled after an update.
            else -> manifestEnabled(pm, component)
        }

    private fun manifestEnabled(
        pm: PackageManager,
        component: ComponentName,
    ): Boolean =
        try {
            pm.getActivityInfo(component, 0).enabled
        } catch (e: PackageManager.NameNotFoundException) {
            Log.w(TAG, "Alias ${component.className} is not declared in the manifest", e)
            false
        }
}
