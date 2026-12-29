package com.translateme.alvaro.app

import android.content.Context
import com.translateme.alvaro.BuildConfig
import com.translateme.alvaro.R
import com.translateme.alvaro.feature.language.InterfaceLocale
import com.translateme.alvaro.feature.settings.AppVersion
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.Locale

@Module
@InstallIn(SingletonComponent::class)
object ConfigModule {
    @Provides
    fun appVersion() = AppVersion(name = BuildConfig.VERSION_NAME, code = BuildConfig.VERSION_CODE.toLong())

    @Provides
    fun interfaceLocale(
        @ApplicationContext context: Context,
    ) = InterfaceLocale { Locale.forLanguageTag(context.getString(R.string.interface_language)) }
}
