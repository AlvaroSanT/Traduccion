package com.translateme.alvaro.domain.common

import java.lang.Character.UnicodeScript
import java.text.Normalizer
import java.util.Locale

/** Para detectar duplicados: sin espacios en los extremos y en minúsculas. Conserva los acentos. */
fun normalizeTerm(
    term: String,
    studyLocale: Locale,
): String = normalizeCase(term, studyLocale)

/** Para buscar y para el orden alfabético: como [normalizeTerm], pero sin acentos. */
fun normalizeForSearch(
    term: String,
    studyLocale: Locale,
): String = removeAccents(normalizeCase(term, studyLocale))

/** Para duplicados, distractores y búsqueda: sin espacios en los extremos, en minúsculas y sin acentos. */
fun normalizeTranslation(
    translation: String,
    translationLocale: Locale,
): String = removeAccents(normalizeCase(translation, translationLocale))

/** Recompone (NFC) para que "ü" sea igual escrita como una letra o como "u" más su marca. */
private fun normalizeCase(
    text: String,
    locale: Locale,
): String = Normalizer.normalize(text.trim().lowercase(locale), Normalizer.Form.NFC)

/** Solo en letras latinas y griegas: en otros alfabetos las marcas distinguen letras (й e и). */
private fun removeAccents(text: String): String {
    val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
    val result = StringBuilder(decomposed.length)
    var afterLatinOrGreek = false
    decomposed.codePoints().forEach { codePoint ->
        val isMark = Character.getType(codePoint) == Character.NON_SPACING_MARK.toInt()
        if (!isMark) {
            val script = UnicodeScript.of(codePoint)
            afterLatinOrGreek = script == UnicodeScript.LATIN || script == UnicodeScript.GREEK
        }
        if (!isMark || !afterLatinOrGreek) result.appendCodePoint(codePoint)
    }
    return Normalizer.normalize(result, Normalizer.Form.NFC)
}
