package com.translateme.alvaro.domain.language

import java.util.Locale

private const val ENGLISH = "en"

/** Los de `TranslateLanguage`, de ML Kit Translate 17.0.3, con su mismo código. */
internal val mlKitLanguages: List<String> =
    (
        "af ar be bg bn ca cs cy da de el en eo es et fa fi fr ga gl gu he hi hr ht hu id is it ja " +
            "ka kn ko lt lv mk mr ms mt nl no pl pt ro ru sk sl sq sv sw ta te th tl tr uk ur vi zh"
    ).split(" ")

/** El idioma al que se traduce: el del dispositivo, o inglés si ML Kit no lo soporta. */
internal fun translationLanguage(deviceLocale: Locale): String {
    // `toLanguageTag` ya convierte los códigos antiguos de Java, como `iw` en `he`.
    val code =
        when (val language = deviceLocale.toLanguageTag().substringBefore('-')) {
            "nb", "nn" -> "no"
            "fil" -> "tl"
            else -> language
        }
    return if (code in mlKitLanguages) code else ENGLISH
}
