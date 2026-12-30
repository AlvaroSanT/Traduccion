package com.translateme.alvaro.data.translation

import com.translateme.alvaro.domain.translation.TranslationCandidate
import com.translateme.alvaro.domain.translation.TranslationResult
import com.translateme.alvaro.domain.translation.TranslationSource
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import java.util.Locale

/** [to] es el idioma de las traducciones. Si dos quedan iguales al ponerles la mayúscula, vale la primera. */
internal fun TranslationResponse.toResult(to: String): TranslationResult {
    if (candidates.isEmpty()) return TranslationResult.NotFound
    val locale = Locale.forLanguageTag(to)
    return TranslationResult.Success(
        TranslationSource.ONLINE,
        candidates.map { it.toCandidate(locale) }.distinctBy { it.translation },
    )
}

private fun CandidateDto.toCandidate(locale: Locale) =
    TranslationCandidate(translation.withInitialCapital(locale), partOfSpeech?.let(::toPartOfSpeech))

/** Con mayúscula inicial, como la propone el teclado al escribir a mano. Se salta los signos de apertura, como "¡". */
internal fun String.withInitialCapital(locale: Locale): String {
    val first = indexOfFirst { it.isLetterOrDigit() }
    return if (first == -1) this else replaceRange(first, first + 1, this[first].titlecase(locale))
}

/** Un tipo que la app no conoce es `OTHER`. */
private fun toPartOfSpeech(value: String): PartOfSpeech = PartOfSpeech.entries.find { it.name == value } ?: PartOfSpeech.OTHER
