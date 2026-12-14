package com.stopokhod.app.feature.today

import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.settings.SettingsRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Debug binding: synthetic steps use the current sensitivity, like real sensor events. */
@Module
@InstallIn(SingletonComponent::class)
internal object DebugStepsModule {
    @Provides
    internal fun debugStepControls(
        steps: StepRepository,
        settings: SettingsRepository,
    ): DebugStepControls =
        DebugStepControls { delta ->
            steps.addSteps(delta, settings.sensitivity.value)
        }
}
