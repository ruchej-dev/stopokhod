package com.stopokhod.app.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import com.stopokhod.app.core.data.settings.AppCompatLanguageGateway
import com.stopokhod.app.core.data.settings.AppIconGateway
import com.stopokhod.app.core.data.settings.AppLanguageGateway
import com.stopokhod.app.core.data.settings.DataStoreSettingsRepository
import com.stopokhod.app.core.data.settings.LegacySettings
import com.stopokhod.app.core.data.settings.Settings
import com.stopokhod.app.core.data.settings.SettingsDataStoreFactory
import com.stopokhod.app.core.data.settings.SettingsRepository
import com.stopokhod.app.core.data.settings.SharedPreferencesLegacySettings
import com.stopokhod.app.core.data.settings.SystemAppIconGateway
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import javax.inject.Singleton

/** Hilt bindings for the settings storage and the launcher-icon gateway. */
@Module
@InstallIn(SingletonComponent::class)
internal object SettingsModule {
    @Provides
    @Singleton
    internal fun settingsDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Settings> = SettingsDataStoreFactory.create(context)

    @Provides
    @Singleton
    internal fun legacySettings(
        @ApplicationContext context: Context,
    ): LegacySettings = SharedPreferencesLegacySettings(context)

    @Provides
    @Singleton
    internal fun appIconGateway(
        @ApplicationContext context: Context,
    ): AppIconGateway = SystemAppIconGateway(context)

    @Provides
    @Singleton
    internal fun appLanguageGateway(
        @ApplicationContext context: Context,
    ): AppLanguageGateway = AppCompatLanguageGateway(context)

    @Provides
    @Singleton
    internal fun settingsRepository(
        store: DataStore<Settings>,
        legacy: LegacySettings,
        appIcons: AppIconGateway,
        languageGateway: AppLanguageGateway,
        @ApplicationScope scope: CoroutineScope,
    ): SettingsRepository =
        DataStoreSettingsRepository(
            store = store,
            legacy = legacy,
            appIcons = appIcons,
            languageGateway = languageGateway,
            scope = scope,
        )
}
