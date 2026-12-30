package com.translateme.alvaro.feature.settings

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Lo que genera AboutLibraries al compilar, con las dependencias de verdad. */
@RunWith(RobolectricTestRunner::class)
class LicensesContentTest {
    private val content = loadLicenses(ApplicationProvider.getApplicationContext<android.app.Application>().resources)

    @Test
    fun `estan las dependencias de la app con su licencia`() {
        val compose = content.libraries.single { it.id == "androidx.compose.ui:ui" }

        assertEquals(listOf("Apache License 2.0"), compose.licenses.map { it.name })
        // De `:data` y transitiva: la lista no se queda en lo que declara `:app`.
        assertTrue(content.libraries.any { it.id == "androidx.sqlite:sqlite" })
    }

    @Test
    fun `la tipografia va aparte, con el texto de la OFL`() {
        val onest = content.fonts.single()

        assertEquals("Onest", onest.name)
        assertTrue(
            onest.licenses
                .single()
                .text!!
                .contains("SIL OPEN FONT LICENSE"),
        )
        assertTrue(content.libraries.none { it.id == onest.id })
    }

    /** Su código está portado en `:domain`: no es una dependencia de Gradle, así que se declara a mano. */
    @Test
    fun `esta py-fsrs, con su licencia MIT`() {
        val license =
            content.libraries
                .single { it.name == "py-fsrs" }
                .licenses
                .single()

        assertEquals("MIT License", license.name)
        val original = checkNotNull(javaClass.getResource("/licenses/py-fsrs.txt")).readText()
        assertEquals(original.trim(), license.text!!.trim())
    }

    @Test
    fun `ninguna licencia se queda sin texto, salvo las que solo se pueden enlazar`() {
        val all = content.libraries + content.fonts

        assertEquals("Sin licencia", emptyList<String>(), all.filter { it.licenses.isEmpty() }.map { it.id })
        // Las condiciones de los SDK de Google (Play Core, Play Integrity, ML Kit y Android) se enlazan: no son de código
        // abierto. Si aparece otra, falta su fichero en app/aboutlibraries/licenses.
        val linked = all.flatMap { it.licenses }.filter { it.text == null }.toSet()
        assertEquals(
            setOf(
                "https://developer.android.com/google/play/integrity/overview#tos",
                "https://developer.android.com/guide/playcore/license",
                "https://developer.android.com/studio/terms.html",
                "https://developers.google.com/ml-kit/terms",
            ),
            linked.map { it.url }.toSet(),
        )
    }

    @Test
    fun `ningun texto es una plantilla sin rellenar`() {
        val texts = (content.libraries + content.fonts).flatMap { it.licenses }.mapNotNull { it.text }

        assertTrue(texts.none { "<<" in it || "<year>" in it })
    }

    /** El texto de la BSD lleva el copyright de su autor. Si otra biblioteca la usa, necesita su propio fichero. */
    @Test
    fun `la BSD con el copyright de Google solo la lleva protobuf`() {
        val bsd = content.libraries.filter { library -> library.licenses.any { it.name.startsWith("BSD") } }

        // Las dos son protobuf: DataStore lleva dentro su propia copia y Firestore usa la original.
        assertEquals(
            setOf("androidx.datastore:datastore-preferences-external-protobuf", "com.google.protobuf:protobuf-javalite"),
            bsd.map { it.id }.toSet(),
        )
        assertTrue(
            bsd
                .first()
                .licenses
                .single()
                .text!!
                .contains("Copyright 2008 Google Inc."),
        )
    }

    /** Como la BSD: el texto de la MIT lleva el copyright de su autor. */
    @Test
    fun `la MIT general solo la lleva animal-sniffer`() {
        val mit = content.libraries.filter { library -> library.licenses.any { it.url == "https://spdx.org/licenses/MIT.html" } }

        assertEquals(listOf("org.codehaus.mojo:animal-sniffer-annotations"), mit.map { it.id })
        assertTrue(
            mit
                .single()
                .licenses
                .single()
                .text!!
                .contains("Kohsuke Kawaguchi"),
        )
    }
}
