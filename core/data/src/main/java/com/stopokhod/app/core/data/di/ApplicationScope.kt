package com.stopokhod.app.core.data.di

import javax.inject.Qualifier

/** Application-wide coroutine scope used by storage that outlives any screen (docs/AUDIT.md A1). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
