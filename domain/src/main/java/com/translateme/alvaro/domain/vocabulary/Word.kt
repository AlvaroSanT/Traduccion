package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.common.normalizeForSearch
import com.translateme.alvaro.domain.common.normalizeTerm
import com.translateme.alvaro.domain.common.normalizeTranslation
import com.translateme.alvaro.domain.srs.SrsState
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class PartOfSpeech { NOUN, VERB, ADJECTIVE, ADVERB, OTHER }

data class Word(
    val id: String,
    val languageCode: String,
    val term: String,
    val normalizedTerm: String,
    val searchTerm: String,
    val translation: String,
    val normalizedTranslation: String,
    val partOfSpeech: PartOfSpeech?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val srs: SrsState,
)

/** Si son la misma para el usuario: con otra traducción sería otra. No compara el idioma. */
fun Word.isSameWordAs(other: Word): Boolean = normalizedTerm == other.normalizedTerm && normalizedTranslation == other.normalizedTranslation

/** Una palabra sin repasos, con sus formas normalizadas. No valida los textos: eso lo hace [WordRules]. */
fun newWord(
    id: String,
    languageCode: String,
    term: String,
    translation: String,
    partOfSpeech: PartOfSpeech?,
    translationLocale: Locale,
    now: Instant,
): Word {
    val studyLocale = Locale.forLanguageTag(languageCode)
    // Las fechas se guardan en milisegundos: así la palabra es igual antes y después de guardarla.
    val createdAt = now.truncatedTo(ChronoUnit.MILLIS)
    return Word(
        id = id,
        languageCode = languageCode,
        term = term.trim(),
        normalizedTerm = normalizeTerm(term, studyLocale),
        searchTerm = normalizeForSearch(term, studyLocale),
        translation = translation.trim(),
        normalizedTranslation = normalizeTranslation(translation, translationLocale),
        partOfSpeech = partOfSpeech,
        createdAt = createdAt,
        updatedAt = createdAt,
        srs = SrsState.new(createdAt),
    )
}

/** La misma palabra con otros textos y tipo. Conserva su estado SRS. Tampoco valida los textos. */
fun Word.withContent(
    term: String,
    translation: String,
    partOfSpeech: PartOfSpeech?,
    translationLocale: Locale,
    now: Instant,
): Word =
    newWord(id, languageCode, term, translation, partOfSpeech, translationLocale, now).let {
        // Siempre avanza: con el reloj atrasado, al sincronizar ganaría la versión anterior.
        it.copy(createdAt = createdAt, updatedAt = maxOf(it.updatedAt, updatedAt.plusMillis(1)), srs = srs)
    }
