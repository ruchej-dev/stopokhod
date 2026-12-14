package com.stopokhod.app.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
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
 * Переключение иконки в лаунчере.
 *
 * В манифесте объявлено несколько activity-alias с разными иконками, включён
 * ровно один — его иконку и показывает лаунчер. Переключение — это включение
 * нужного alias'а и выключение остальных через PackageManager.
 */
object AppIconManager {
    private fun component(
        context: Context,
        icon: AppIcon,
    ) = ComponentName(context, "${context.packageName}.ui.${icon.alias}")

    fun apply(
        context: Context,
        icon: AppIcon,
    ) {
        val pm = context.packageManager

        // Сначала включаем нужный alias и только потом гасим остальные,
        // чтобы приложение ни на миг не осталось без иконки в лаунчере.
        runCatching {
            pm.setComponentEnabledSetting(
                component(context, icon),
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP,
            )
        }

        AppIcon.entries.filter { it != icon }.forEach { other ->
            runCatching {
                pm.setComponentEnabledSetting(
                    component(context, other),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }

    /** Какой alias включён сейчас; состояние по умолчанию считаем иконкой по умолчанию. */
    fun current(context: Context): AppIcon {
        val pm = context.packageManager
        return AppIcon.entries.firstOrNull { icon ->
            pm.getComponentEnabledSetting(component(context, icon)) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } ?: AppIcon.DEFAULT
    }
}
