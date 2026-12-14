package com.stopokhod.app.core.tracking.di

import com.stopokhod.app.core.data.tracking.TrackingController
import com.stopokhod.app.core.tracking.ServiceTrackingController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Binds the service-backed implementation of the user-facing tracking control. */
@Module
@InstallIn(SingletonComponent::class)
internal interface TrackingModule {
    @Binds
    fun trackingController(impl: ServiceTrackingController): TrackingController
}
