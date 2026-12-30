package com.translateme.alvaro.data.di

import com.google.mlkit.common.model.RemoteModelManager
import com.translateme.alvaro.data.BuildConfig
import com.translateme.alvaro.data.language.MlKitModelClient
import com.translateme.alvaro.data.language.ModelClient
import com.translateme.alvaro.data.translation.RemoteTranslator
import com.translateme.alvaro.data.translation.TranslationApi
import com.translateme.alvaro.data.translation.TranslationConfig
import com.translateme.alvaro.domain.translation.FailureReason
import com.translateme.alvaro.domain.translation.OnDevice
import com.translateme.alvaro.domain.translation.Online
import com.translateme.alvaro.domain.translation.TranslationResult
import com.translateme.alvaro.domain.translation.Translator
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.create
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    internal fun provideTranslationApi(): TranslationApi = translationApi(BuildConfig.WORKER_URL.toHttpUrl(), OkHttpClient())

    @Provides
    internal fun provideTranslationConfig() = TranslationConfig()

    @Provides
    @Online
    internal fun provideOnlineTranslator(translator: RemoteTranslator): Translator = translator

    @Provides
    internal fun provideModelClient(): ModelClient = MlKitModelClient(RemoteModelManager.getInstance())

    /** Provisional: hasta US-65 no se traduce con ML Kit, y es como si no hubiera ningún modelo descargado. */
    @Provides
    @OnDevice
    internal fun provideOnDeviceTranslator(): Translator =
        object : Translator {
            override suspend fun translate(
                text: String,
                from: String,
                to: String,
            ) = TranslationResult.Failure(FailureReason.UNAVAILABLE)
        }
}

internal fun translationApi(
    url: HttpUrl,
    client: OkHttpClient,
): TranslationApi {
    // El Worker puede añadir campos sin cambiar de versión.
    val json = Json { ignoreUnknownKeys = true }
    return Retrofit
        .Builder()
        .baseUrl(url)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create()
}
