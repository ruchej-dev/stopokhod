package com.stopokhod.app.core.model

/** App icon variants. Every variant maps to an activity-alias in the manifest. */
enum class AppIcon(
    val alias: String,
) {
    WARM("LauncherWarm"),
    BADGE("LauncherBadge"),
    CHIBI("LauncherChibi"),
    HEAD("LauncherHead"),
    ;

    companion object {
        val DEFAULT: AppIcon = WARM

        fun byName(name: String?): AppIcon = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}
