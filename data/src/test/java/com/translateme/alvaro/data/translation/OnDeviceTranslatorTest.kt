package com.translateme.alvaro.data.translation

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.MlKitException
import com.google.mlkit.common.model.DownloadConditions
import com.translateme.alvaro.data.language.ModelClient
import com.translateme.alvaro.domain.translation.FailureReason
import com.translateme.alvaro.domain.translation.TranslationCandidate
import com.translateme.alvaro.domain.translation.TranslationResult
import com.translateme.alvaro.domain.translation.TranslationSource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import com.google.mlkit.nl.translate.Translator as MlKitTranslator

@RunWith(RobolectricTestRunner::class)
class OnDeviceTranslatorTest {
    private val downloaded = mutableSetOf("de", "fr", "es", "tr")
    private val models =
        object : ModelClient {
            override suspend fun isDownloaded(languageCode: String) = languageCode in downloaded

            override suspend fun download(languageCode: String) = error("No se descarga nada al traducir")
        }
    private val opened = mutableListOf<FakeMlKitTranslator>()
    private var answer: (String) -> Task<String> = { Tasks.forResult("casa") }
    private val translator = OnDeviceTranslator(models) { from, to -> FakeMlKitTranslator(from, to).also { opened += it } }

    @Test
    fun `T3 con los modelos da una candidata sin tipo, sin conexion y con mayuscula inicial`() =
        runTest {
            val expected = TranslationResult.Success(TranslationSource.ON_DEVICE, listOf(TranslationCandidate("Casa", null)))

            assertEquals(expected, translator.translate("Haus", "de", "es"))
            assertEquals(listOf("Haus"), opened.single().requests)
            assertEquals("de" to "es", opened.single().run { from to to })
        }

    @Test
    fun `la mayuscula es la del idioma de la traduccion`() =
        runTest {
            answer = { Tasks.forResult("ilk") }

            val result = translator.translate("erste", "de", "tr") as TranslationResult.Success
            assertEquals("İlk", result.candidates.single().translation)
        }

    @Test
    fun `T4 si falta un modelo, el que sea, no puede traducir ni descarga nada`() =
        runTest {
            for (missing in listOf("de", "es")) {
                downloaded -= missing
                assertEquals(TranslationResult.Failure(FailureReason.UNAVAILABLE), translator.translate("Haus", "de", "es"))
                downloaded += missing
            }
            assertEquals(0, opened.size)
        }

    @Test
    fun `el traductor sigue abierto con el mismo par y se cierra al cambiar de idioma`() =
        runTest {
            translator.translate("Haus", "de", "es")
            translator.translate("Maus", "de", "es")
            assertEquals(listOf("Haus", "Maus"), opened.single().requests)
            assertEquals(false, opened.single().isClosed)

            translator.translate("maison", "fr", "es")
            assertEquals(listOf(true, false), opened.map { it.isClosed })
            assertEquals("fr", opened.last().from)
        }

    @Test
    fun `un error de ML Kit llega a quien lo ha pedido, y despues se puede volver a traducir`() {
        answer = { Tasks.forException(MlKitException("Fallo interno", MlKitException.INTERNAL)) }
        assertThrows(MlKitException::class.java) { runTest { translator.translate("Haus", "de", "es") } }

        answer = { Tasks.forResult("casa") }
        runTest {
            assertEquals(
                "Casa",
                (translator.translate("Haus", "de", "es") as TranslationResult.Success).candidates.single().translation,
            )
        }
    }

    private inner class FakeMlKitTranslator(
        val from: String,
        val to: String,
    ) : MlKitTranslator {
        val requests = mutableListOf<String>()
        var isClosed = false

        override fun translate(text: String): Task<String> {
            check(!isClosed)
            requests += text
            return answer(text)
        }

        override fun close() {
            isClosed = true
        }

        override fun downloadModelIfNeeded(): Task<Void> = error("No se descarga nada al traducir")

        override fun downloadModelIfNeeded(conditions: DownloadConditions): Task<Void> = error("No se descarga nada al traducir")
    }
}
