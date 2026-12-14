package com.stopokhod.app.feature.settings

import androidx.annotation.StringRes
import com.stopokhod.app.core.model.AppLanguage

/** Localized name of an app language option. */
@StringRes
internal fun AppLanguage.titleRes(): Int =
    when (this) {
        AppLanguage.ENGLISH -> R.string.language_english
        AppLanguage.RUSSIAN -> R.string.language_russian
    }
