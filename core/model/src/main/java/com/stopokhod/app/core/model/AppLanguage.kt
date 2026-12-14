package com.stopokhod.app.core.model

/**
 * Language of the app UI.
 *
 * First launch detects it from the system language: Russian for a Russian device, English for an
 * English device and for every unsupported system language (English is the default `values/`
 * resource set). The user can change it later in Settings; the explicit choice is persisted.
 */
enum class AppLanguage(
    val languageTag: String,
) {
    ENGLISH("en"),
    RUSSIAN("ru"),
    ;

    companion object {
        val DEFAULT: AppLanguage = ENGLISH

        /** Maps a system language code to a supported app language, falling back to English. */
        fun fromSystemLanguage(language: String?): AppLanguage =
            if (language?.lowercase() == RUSSIAN.languageTag) RUSSIAN else ENGLISH
    }
}
