package com.translateme.alvaro.data.language

import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.translateme.alvaro.domain.language.GetAvailableLanguages
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Locale

/** Lo que se da por hecho de ML Kit, con su biblioteca de verdad. */
@RunWith(RobolectricTestRunner::class)
class MlKitModelClientTest {
    @Test
    fun `los idiomas de la app son los de ML Kit, con el mismo codigo`() {
        val studyLanguages = GetAvailableLanguages { Locale.forLanguageTag("es") }()

        assertEquals(TranslateLanguage.getAllLanguages().toSortedSet(), (studyLanguages + "es").toSortedSet())
    }

    @Test
    fun `el ingles no necesita descarga`() =
        runTest {
            val client = MlKitModelClient(RemoteModelManager.getInstance())

            assertTrue(client.isDownloaded("en"))
            // Termina sin red.
            client.download("en")
        }
}
