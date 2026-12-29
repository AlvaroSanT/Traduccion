package com.translateme.alvaro.data.di

import com.google.firebase.crashlytics.FirebaseCrashlytics
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {
    @Provides
    internal fun provideCrashlytics(): FirebaseCrashlytics = FirebaseCrashlytics.getInstance()
}
