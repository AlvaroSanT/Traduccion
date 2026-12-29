package com.translateme.alvaro.app

import com.translateme.alvaro.BuildConfig
import com.translateme.alvaro.feature.settings.AppVersion
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object ConfigModule {
    @Provides
    fun appVersion() = AppVersion(name = BuildConfig.VERSION_NAME, code = BuildConfig.VERSION_CODE.toLong())
}
