package com.translateme.alvaro.data.translation

import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.translateme.alvaro.data.account.AuthClient
import com.translateme.alvaro.domain.translation.FailureReason
import com.translateme.alvaro.domain.translation.TranslationCandidate
import com.translateme.alvaro.domain.translation.TranslationResult
import com.translateme.alvaro.domain.translation.TranslationSource
import com.translateme.alvaro.domain.translation.Translator
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import kotlinx.coroutines.withTimeoutOrNull
import retrofit2.HttpException
import java.io.IOException
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import javax.inject.Inject

/** Traduce con el Worker. Cancelar la corrutina cancela la petición HTTP. */
internal class RemoteTranslator
    @Inject
    constructor(
        private val api: TranslationApi,
        private val authClient: AuthClient,
        private val config: TranslationConfig,
    ) : Translator {
        override suspend fun translate(
            text: String,
            from: String,
            to: String,
        ): TranslationResult {
            val request = TranslationRequest(text, from, to)
            return try {
                withTimeoutOrNull(config.timeout) { send(request).toResult() } ?: unavailable
            } catch (error: HttpException) {
                if (error.code() == HTTP_BAD_REQUEST) TranslationResult.Failure(FailureReason.INVALID_INPUT) else unavailable
            } catch (_: IOException) {
                unavailable
            } catch (_: FirebaseNetworkException) {
                unavailable
            } catch (_: FirebaseAuthInvalidUserException) {
                // La cuenta ya no es válida. Cerrar la sesión llega con US-24.
                unavailable
            }
        }

        /** Con un 401, renueva el token y reintenta una vez. */
        private suspend fun send(request: TranslationRequest): TranslationResponse =
            try {
                send(request, forceRefresh = false)
            } catch (error: HttpException) {
                if (error.code() != HTTP_UNAUTHORIZED) throw error
                send(request, forceRefresh = true)
            }

        private suspend fun send(
            request: TranslationRequest,
            forceRefresh: Boolean,
        ): TranslationResponse = api.translate("Bearer ${authClient.idToken(forceRefresh)}", request)
    }

private val unavailable = TranslationResult.Failure(FailureReason.UNAVAILABLE)

private fun TranslationResponse.toResult(): TranslationResult =
    if (candidates.isEmpty()) {
        TranslationResult.NotFound
    } else {
        TranslationResult.Success(
            TranslationSource.ONLINE,
            candidates.map { TranslationCandidate(it.translation, it.partOfSpeech?.let(::toPartOfSpeech)) },
        )
    }

/** Un tipo que la app no conoce es `OTHER`. */
private fun toPartOfSpeech(value: String): PartOfSpeech = PartOfSpeech.entries.find { it.name == value } ?: PartOfSpeech.OTHER
