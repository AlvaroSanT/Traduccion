package com.translateme.alvaro.domain.common

import java.util.Locale

/** Para detectar duplicados: sin espacios en los extremos y en minúsculas. Conserva los acentos. */
fun normalizeTerm(
    term: String,
    studyLocale: Locale,
): String = TODO()

/** Para buscar y para el orden alfabético: como [normalizeTerm], pero sin acentos. */
fun normalizeForSearch(
    term: String,
    studyLocale: Locale,
): String = TODO()

/** Para duplicados, distractores y búsqueda: sin espacios en los extremos, en minúsculas y sin acentos. */
fun normalizeTranslation(
    translation: String,
    translationLocale: Locale,
): String = TODO()
