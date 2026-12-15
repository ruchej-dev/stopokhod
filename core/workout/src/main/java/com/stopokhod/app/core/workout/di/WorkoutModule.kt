package com.stopokhod.app.core.workout.di

import com.stopokhod.app.core.workout.ServiceWorkoutController
import com.stopokhod.app.core.workout.WorkoutController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Binds the service-backed implementation of the workout control. */
@Module
@InstallIn(SingletonComponent::class)
internal interface WorkoutModule {
    @Binds
    fun workoutController(impl: ServiceWorkoutController): WorkoutController
}
