package com.translateme.alvaro.domain.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.Locale

class NormalizationTest {
    private val german = Locale.forLanguageTag("de")
    private val spanish = Locale.forLanguageTag("es")
    private val russian = Locale.forLanguageTag("ru")
    private val turkish = Locale.forLanguageTag("tr")
    private val greek = Locale.forLanguageTag("el")
    private val hindi = Locale.forLanguageTag("hi")
    private val korean = Locale.forLanguageTag("ko")

    @Test
    fun `el término pierde los espacios de los extremos y las mayúsculas`() {
        assertEquals("umweg", normalizeTerm(" Umweg ", german))
    }

    @Test
    fun `los espacios interiores se conservan`() {
        assertEquals("guten tag", normalizeTerm("\tGuten Tag\u00A0", german))
    }

    @Test
    fun `la traducción pierde además los acentos`() {
        assertEquals("arbol", normalizeTranslation("Árbol", spanish))
        assertEquals("arbol", normalizeTranslation(" ÁRBOL ", spanish))
    }

    @Test
    fun `el término conserva los acentos y su término de búsqueda no`() {
        assertEquals("übung", normalizeTerm("Übung", german))
        assertEquals("ubung", normalizeForSearch("Übung", german))
    }

    @Test
    fun `M4 мой y мои se normalizan distinto`() {
        assertNotEquals(normalizeTerm("мой", russian), normalizeTerm("мои", russian))
        assertNotEquals(normalizeForSearch("мой", russian), normalizeForSearch("мои", russian))
        assertNotEquals(normalizeTranslation("мой", russian), normalizeTranslation("мои", russian))
    }

    @Test
    fun `en otros alfabetos las marcas se conservan`() {
        assertEquals("мой", normalizeForSearch("Мой", russian))
        assertEquals("हिन्दी", normalizeForSearch("हिन्दी", hindi))
        assertEquals("한국어", normalizeForSearch("한국어", korean))
    }

    @Test
    fun `en griego se quitan los acentos`() {
        assertEquals("καλημερα", normalizeForSearch("Καλημέρα", greek))
    }

    @Test
    fun `una letra latina con varias marcas las pierde todas`() {
        assertEquals("viet", normalizeForSearch("Việt", Locale.forLanguageTag("vi")))
    }

    @Test
    fun `cada letra sigue la regla de su alfabeto en un texto mixto`() {
        assertEquals("cafe мой", normalizeForSearch("Café Мой", russian))
    }

    @Test
    fun `las minúsculas siguen el idioma`() {
        assertEquals("ırmak", normalizeTerm("IRMAK", turkish))
        assertEquals("irmak", normalizeTerm("IRMAK", german))
        assertEquals("istanbul", normalizeTerm("İstanbul", turkish))
    }

    @Test
    fun `la misma palabra con acentos compuestos o descompuestos se normaliza igual`() {
        assertEquals(normalizeTerm("\u00DCbung", german), normalizeTerm("U\u0308bung", german))
        assertEquals(normalizeForSearch("мо\u0439", russian), normalizeForSearch("мо\u0438\u0306", russian))
    }
}
