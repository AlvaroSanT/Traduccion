package com.translateme.alvaro.data.di

import android.content.Context
import android.net.ConnectivityManager
import android.os.SystemClock
import androidx.work.WorkManager
import com.google.firebase.crashlytics.FirebaseCrashlytics
import com.translateme.alvaro.data.common.AndroidConnectivity
import com.translateme.alvaro.data.common.CrashlyticsErrorReporter
import com.translateme.alvaro.domain.common.Connectivity
import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.common.MonotonicClock
import com.translateme.alvaro.domain.srs.FsrsScheduler
import com.translateme.alvaro.domain.srs.Scheduler
import com.translateme.alvaro.domain.srs.SrsConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

@Module
@InstallIn(SingletonComponent::class)
object CommonModule {
    @Provides
    fun provideClock(): Clock = Clock.systemUTC()

    @Provides
    fun provideMonotonicClock(): MonotonicClock = MonotonicClock(SystemClock::elapsedRealtime)

    @Provides
    fun provideRandom(): Random = Random.Default

    @Provides
    fun provideScheduler(config: SrsConfig): Scheduler = FsrsScheduler(config)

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

    @Provides
    fun provideWorkManager(
        @ApplicationContext context: Context,
    ): WorkManager = WorkManager.getInstance(context)
}
