package com.stopokhod.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import com.stopokhod.app.data.settings.AppIconGateway
import com.stopokhod.app.data.settings.LegacySettings
import com.stopokhod.app.data.settings.Settings
import com.stopokhod.app.data.settings.SettingsDataStoreFactory
import com.stopokhod.app.data.settings.SettingsRepository
import com.stopokhod.app.data.settings.SharedPreferencesLegacySettings
import com.stopokhod.app.data.settings.SystemAppIconGateway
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
object SettingsModule {
    @Provides
    @Singleton
    fun settingsDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Settings> = SettingsDataStoreFactory.create(context)

    @Provides
    @Singleton
    fun legacySettings(
        @ApplicationContext context: Context,
    ): LegacySettings = SharedPreferencesLegacySettings(context)

    @Provides
    @Singleton
    fun appIconGateway(
        @ApplicationContext context: Context,
    ): AppIconGateway = SystemAppIconGateway(context)

    @Provides
    @Singleton
    fun settingsRepository(
        store: DataStore<Settings>,
        legacy: LegacySettings,
        appIcons: AppIconGateway,
        @ApplicationScope scope: CoroutineScope,
    ): SettingsRepository =
        SettingsRepository(
            store = store,
            legacy = legacy,
            appIcons = appIcons,
            scope = scope,
        )
}
