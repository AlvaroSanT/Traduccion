package com.translateme.alvaro.data.di

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.translateme.alvaro.data.account.AuthClient
import com.translateme.alvaro.data.account.FirebaseAuthClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {
    @Provides
    internal fun provideAuth(): FirebaseAuth = FirebaseAuth.getInstance()

    @Provides
    internal fun provideAuthClient(client: FirebaseAuthClient): AuthClient = client

    @Provides
    internal fun provideCrashlytics(): FirebaseCrashlytics = FirebaseCrashlytics.getInstance()
}
