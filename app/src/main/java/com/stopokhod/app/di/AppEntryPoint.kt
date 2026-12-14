package com.stopokhod.app.di

import com.stopokhod.app.core.data.StepRepository
import com.stopokhod.app.core.data.di.DataInitializer
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Hilt accessor for the application object and the activity. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface AppEntryPoint {
    fun initializer(): DataInitializer

    fun stepRepository(): StepRepository
}
