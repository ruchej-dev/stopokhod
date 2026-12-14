package com.stopokhod.app.feature.settings

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.stopokhod.app.core.model.AppIcon

/** Localized name of a launcher icon variant. */
@StringRes
internal fun AppIcon.titleRes(): Int =
    when (this) {
        AppIcon.WARM -> R.string.icon_warm
        AppIcon.BADGE -> R.string.icon_badge
        AppIcon.CHIBI -> R.string.icon_chibi
        AppIcon.HEAD -> R.string.icon_head
    }

/** Preview image of a launcher icon variant. */
@DrawableRes
internal fun AppIcon.previewRes(): Int =
    when (this) {
        AppIcon.WARM -> R.drawable.icon_preview_warm
        AppIcon.BADGE -> R.drawable.icon_preview_badge
        AppIcon.CHIBI -> R.drawable.icon_preview_chibi
        AppIcon.HEAD -> R.drawable.icon_preview_head
    }
