package com.translateme.alvaro.data.di

import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.translateme.alvaro.data.common.CrashlyticsErrorReporter
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.IdGenerator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.UUID

@Module
@InstallIn(SingletonComponent::class)
object CommonModule {
    @Provides
    fun provideIdGenerator(): IdGenerator = IdGenerator { UUID.randomUUID().toString() }

    @Provides
    internal fun provideErrorReporter(crashlytics: FirebaseCrashlytics): ErrorReporter =
        CrashlyticsErrorReporter(crashlytics::recordException)
}
