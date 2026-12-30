package com.translateme.alvaro.data.translation

import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/** El contrato del Worker. Con un código que no es 2xx lanza `HttpException`. */
internal interface TranslationApi {
    @POST("v1/translate")
    suspend fun translate(
        @Header("Authorization") authorization: String,
        @Body request: TranslationRequest,
    ): TranslationResponse
}

@Serializable
internal data class TranslationRequest(
    val text: String,
    val from: String,
    val to: String,
)

/** Solo lo que usa la app: `provider`, por ejemplo, es para diagnóstico. */
@Serializable
internal data class TranslationResponse(
    val candidates: List<CandidateDto>,
)

@Serializable
internal data class CandidateDto(
    val translation: String,
    val partOfSpeech: String? = null,
)
