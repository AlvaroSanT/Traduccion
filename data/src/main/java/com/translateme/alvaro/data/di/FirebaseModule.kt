package com.translateme.alvaro.data.di

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.memoryCacheSettings
import com.translateme.alvaro.data.account.AuthClient
import com.translateme.alvaro.data.account.FirebaseAuthClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object FirebaseModule {
    @Provides
    internal fun provideAuth(): FirebaseAuth = FirebaseAuth.getInstance()

    @Provides
    internal fun provideAuthClient(client: FirebaseAuthClient): AuthClient = client

    /** Con la caché solo en memoria: lo que se guarda en el dispositivo está en Room. */
    @Provides
    @Singleton
    internal fun provideFirestore(): FirebaseFirestore =
        FirebaseFirestore.getInstance().apply {
            firestoreSettings = firestoreSettings { setLocalCacheSettings(memoryCacheSettings {}) }
        }

    @Provides
    internal fun provideCrashlytics(): FirebaseCrashlytics = FirebaseCrashlytics.getInstance()
}
