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

    /** Returns the currently enabled alias, falling back to the default icon. */
    fun current(context: Context): AppIcon {
        val pm = context.packageManager
        return AppIcon.entries.firstOrNull { icon ->
            try {
                pm.getComponentEnabledSetting(component(context, icon)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Alias ${icon.alias} is not declared in the manifest", e)
                false
            }
        } ?: AppIcon.DEFAULT
    }
}
