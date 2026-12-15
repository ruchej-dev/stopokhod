package com.stopokhod.app.feature.workout

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Release binding: the test-route generator does nothing. */
@Module
@InstallIn(SingletonComponent::class)
internal object DebugRouteModule {
    @Provides
    internal fun debugRouteControls(): DebugRouteControls = DebugRouteControls { }
}
