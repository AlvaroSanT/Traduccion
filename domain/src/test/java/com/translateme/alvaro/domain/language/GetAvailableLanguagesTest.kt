package com.translateme.alvaro.domain.language

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class GetAvailableLanguagesTest {
    @Test
    fun `son los 59 de ML Kit menos el de traduccion, que es el del dispositivo`() {
        val languages = availableIn("es-ES")

        assertEquals(58, languages.toSet().size)
        assertTrue("es" !in languages)
        assertTrue(languages.containsAll(listOf("de", "en", "fr", "ja", "zh")))
    }

    @Test
    fun `la region del dispositivo no importa`() {
        assertEquals(availableIn("es-ES"), availableIn("es-MX"))
        assertEquals(listOf("zh"), missingIn("zh-Hant-TW"))
    }

    @Test
    fun `si ML Kit no soporta el idioma del dispositivo, el de traduccion es el ingles`() {
        assertEquals(listOf("en"), missingIn("eu-ES"))
    }

    @Test
    fun `reconoce los idiomas que Android y ML Kit llaman de otra forma`() {
        assertEquals(listOf("no"), missingIn("nb-NO"))
        assertEquals(listOf("no"), missingIn("nn-NO"))
        assertEquals(listOf("tl"), missingIn("fil-PH"))
        assertEquals(listOf("he"), missingIn("iw-IL"))
        assertEquals(listOf("id"), missingIn("in-ID"))
    }

    private fun missingIn(deviceLanguage: String) = mlKitLanguages - availableIn(deviceLanguage).toSet()

    private fun availableIn(deviceLanguage: String) = GetAvailableLanguages { Locale.forLanguageTag(deviceLanguage) }()
}
