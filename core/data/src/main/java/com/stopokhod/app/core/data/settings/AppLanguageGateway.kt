package com.stopokhod.app.core.data.settings

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.LocaleManagerCompat
import androidx.core.os.LocaleListCompat
import com.stopokhod.app.core.model.AppLanguage
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * Platform boundary for the app language.
 *
 * Lets the settings repository stay testable while the real implementation applies the chosen
 * locale through AppCompat (backed by `LocaleManager` on Android 13+ and by a context wrapper on
 * older versions).
 */
interface AppLanguageGateway {
    /** Language code of the device system locale, ignoring any app-specific override. */
    fun systemLanguage(): String

    /** Applies the chosen language to app resources; returns a failure if the platform refused. */
    fun apply(language: AppLanguage): Result<Unit>
}

/** AppCompat-backed implementation; the locale is auto-stored for a flash-free cold start. */
@Suppress("TooGenericExceptionCaught")
internal class AppCompatLanguageGateway(
    @ApplicationContext context: Context,
) : AppLanguageGateway {
    private val appContext = context.applicationContext

    override fun systemLanguage(): String =
        LocaleManagerCompat.getSystemLocales(appContext).get(0)?.language ?: DEFAULT_LANGUAGE

    override fun apply(language: AppLanguage): Result<Unit> =
        try {
            val target = language.languageTag
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // The framework API works even before the first Activity exists; AppCompat only
                // delegates to it once an AppCompatDelegate is active.
                val manager = appContext.getSystemService(LocaleManager::class.java)
                if (manager == null) {
                    Result.failure(IllegalStateException("LocaleManager is unavailable"))
                } else {
                    if (manager.applicationLocales.toLanguageTags() != target) {
                        manager.applicationLocales = LocaleList.forLanguageTags(target)
                    }
                    Result.success(Unit)
                }
            } else {
                if (AppCompatDelegate.getApplicationLocales().toLanguageTags() != target) {
                    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(target))
                }
                Result.success(Unit)
            }
        } catch (e: RuntimeException) {
            Log.e(TAG, "Cannot apply the app language ${language.name}", e)
            Result.failure(e)
        }

    private companion object {
        const val TAG = "AppLanguageGateway"
        const val DEFAULT_LANGUAGE = "en"
    }
}
