package com.stopokhod.app.feature.today

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Release binding: the demo-step hook does nothing. */
@Module
@InstallIn(SingletonComponent::class)
internal object DebugStepsModule {
    @Provides
    internal fun debugStepControls(): DebugStepControls = DebugStepControls { }
}
