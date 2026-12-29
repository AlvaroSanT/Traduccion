package com.translateme.alvaro.data.di

import android.content.Context
import android.net.ConnectivityManager
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.translateme.alvaro.data.common.AndroidConnectivity
import com.translateme.alvaro.data.common.CrashlyticsErrorReporter
import com.translateme.alvaro.domain.common.Connectivity
import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.IdGenerator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.util.Locale
import java.util.UUID

@Module
@InstallIn(SingletonComponent::class)
object CommonModule {
    @Provides
    fun provideClock(): Clock = Clock.systemUTC()

    @Provides
    fun provideDeviceLocale(): DeviceLocale = DeviceLocale { Locale.getDefault() }

    @Provides
    fun provideIdGenerator(): IdGenerator = IdGenerator { UUID.randomUUID().toString() }

    @Provides
    internal fun provideErrorReporter(crashlytics: FirebaseCrashlytics): ErrorReporter =
        CrashlyticsErrorReporter(crashlytics::recordException)

    @Provides
    fun provideConnectivity(
        @ApplicationContext context: Context,
    ): Connectivity = AndroidConnectivity(context.getSystemService(ConnectivityManager::class.java))
}
