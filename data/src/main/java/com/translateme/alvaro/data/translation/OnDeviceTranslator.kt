package com.translateme.alvaro.data.translation

import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import com.translateme.alvaro.data.language.ModelClient
import com.translateme.alvaro.data.language.missing
import com.translateme.alvaro.domain.translation.FailureReason
import com.translateme.alvaro.domain.translation.TranslationCandidate
import com.translateme.alvaro.domain.translation.TranslationResult
import com.translateme.alvaro.domain.translation.TranslationSource
import com.translateme.alvaro.domain.translation.Translator
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.Locale
import com.google.mlkit.nl.translate.Translator as MlKitTranslator

/** Traduce con los modelos descargados. Si falta alguno no lo descarga: de eso se encarga `ModelDownloadWorker`. */
internal class OnDeviceTranslator(
    private val models: ModelClient,
    private val open: (from: String, to: String) -> MlKitTranslator,
) : Translator {
    private val mutex = Mutex()

    /** El del último par: abrirlo carga los modelos, así que se conserva hasta que se traduce con otro. */
    private var current: OpenTranslator? = null

    override suspend fun translate(
        text: String,
        from: String,
        to: String,
    ): TranslationResult {
        if (models.missing(from, to).isNotEmpty()) return TranslationResult.Failure(FailureReason.UNAVAILABLE)
        // De una en una, para no cerrar un traductor que se está usando.
        val translation = mutex.withLock { translatorFor(from, to).translate(text).await() }
        val candidate = TranslationCandidate(translation.withInitialCapital(Locale.forLanguageTag(to)), partOfSpeech = null)
        return TranslationResult.Success(TranslationSource.ON_DEVICE, listOf(candidate))
    }

    private fun translatorFor(
        from: String,
        to: String,
    ): MlKitTranslator {
        current?.let {
            if (it.from == from && it.to == to) return it.translator
            it.translator.close()
        }
        return open(from, to).also { current = OpenTranslator(from, to, it) }
    }

    private class OpenTranslator(
        val from: String,
        val to: String,
        val translator: MlKitTranslator,
    )
}

internal fun openMlKitTranslator(
    from: String,
    to: String,
): MlKitTranslator =
    Translation.getClient(
        TranslatorOptions
            .Builder()
            .setSourceLanguage(from)
            .setTargetLanguage(to)
            .build(),
    )
