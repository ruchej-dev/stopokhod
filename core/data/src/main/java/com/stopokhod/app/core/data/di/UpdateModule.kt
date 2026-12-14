package com.stopokhod.app.core.data.di

import android.content.Context
import com.stopokhod.app.core.data.update.GitHubUpdateChecker
import com.stopokhod.app.core.data.update.UpdateChecker
import com.stopokhod.app.core.data.update.fetchLatestReleaseJson
import com.stopokhod.app.core.data.update.readInstalledVersion
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** Hilt binding for the user-triggered GitHub update check. */
@Module
@InstallIn(SingletonComponent::class)
internal object UpdateModule {
    @Provides
    @Singleton
    internal fun updateChecker(
        @ApplicationContext context: Context,
    ): UpdateChecker {
        val appContext = context.applicationContext
        return GitHubUpdateChecker(
            currentVersion = { readInstalledVersion(appContext) },
            fetchReleaseJson = { currentVersion -> fetchLatestReleaseJson(currentVersion) },
        )
    }
}
