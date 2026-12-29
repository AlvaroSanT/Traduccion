package com.translateme.alvaro.ui.components

import java.util.Locale

/** El idioma en el que se ven los textos de la app. No es el del dispositivo si la app no está traducida a él. */
fun interface InterfaceLocale {
    fun get(): Locale
}

/** Un idioma de estudio, con su nombre ya en el idioma de la app. */
data class LanguageUi(
    val code: String,
    val displayName: String,
)

/** El idioma [code] con su nombre en [locale]. En español van en minúscula: aquí, siempre con mayúscula. */
fun languageUi(
    code: String,
    locale: Locale,
): LanguageUi {
    val name = Locale.forLanguageTag(code).getDisplayLanguage(locale)
    return LanguageUi(code, name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() })
}
