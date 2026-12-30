package com.translateme.alvaro.domain.language

import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

/** `DownloadMissingModels`, `RetryModelDownload`, `ObserveModelStatus` y `ObserveActiveLanguage`. */
class ModelDownloadsTest {
    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
    private val models = FakeModelRepository(downloaded = setOf("en", "de", "es"))
    private val reporter = FakeErrorReporter()
    private var device = "es-ES"

    @Test
    fun `al cambiar el idioma del dispositivo se descarga lo que falta del nuevo par, sin elegir otro idioma`() =
        runTest {
            downloadMissingModels()
            assertEquals(emptyList<Pair<String, String>>(), models.downloads)

            device = "fr-FR"
            downloadMissingModels()

            assertEquals(listOf("de" to "fr"), models.downloads)
            assertEquals(emptyList<FakeLanguageRepository.Selection>(), languages.selections)
        }

    @Test
    fun `sin sesion o sin idioma activo no se descarga nada`() =
        runTest {
            models.downloaded = emptySet()
            languages.active.value = emptyMap()
            downloadMissingModels()
            accounts.session.value = null
            downloadMissingModels()

            assertEquals(emptyList<Pair<String, String>>(), models.downloads)
            assertEquals(emptyList<Throwable>(), reporter.reported)
        }

    @Test
    fun `reintentar vuelve a pedir el par del idioma tocado, aunque no sea el activo`() =
        runTest {
            RetryModelDownload(models, ::locale, reporter)("fr")

            assertEquals(listOf("fr" to "es"), models.retries)
        }

    @Test
    fun `si no se puede pedir la descarga se informa y no se cierra la app`() =
        runTest {
            val error = IllegalStateException()
            models.onDownload = { throw error }

            downloadMissingModels()
            RetryModelDownload(models, ::locale, reporter)("fr")

            assertEquals(listOf<Throwable>(error, error), reporter.reported)
        }

    @Test
    fun `el estado es el del par con el idioma de traduccion`() =
        runTest {
            models.statuses.value = mapOf(("de" to "es") to ModelStatus.READY, ("de" to "en") to ModelStatus.FAILED)
            val observeModelStatus = ObserveModelStatus(models, ::locale, reporter)

            assertEquals(ModelStatus.READY, observeModelStatus("de").first())
            device = "eu-ES"
            assertEquals(ModelStatus.FAILED, observeModelStatus("de").first())
        }

    @Test
    fun `si falla la lectura del estado se informa y se relanza`() =
        runTest {
            val failing =
                object : ModelRepository by models {
                    override fun observeStatus(
                        from: String,
                        to: String,
                    ): Flow<ModelStatus?> = flow { throw IllegalStateException() }
                }

            val failure = runCatching { ObserveModelStatus(failing, ::locale, reporter)("de").toList() }.exceptionOrNull()

            assertTrue(failure is IllegalStateException)
            assertEquals(1, reporter.reported.size)
        }

    @Test
    fun `el idioma activo es el del usuario de la sesion, y sin sesion ninguno`() =
        runTest {
            val observeActiveLanguage = ObserveActiveLanguage(accounts, languages, reporter)

            assertEquals("de", observeActiveLanguage().first())
            accounts.session.value = null
            assertNull(observeActiveLanguage().first())
        }

    private suspend fun downloadMissingModels() = DownloadMissingModels(accounts, languages, models, ::locale, reporter)()

    private fun locale() = Locale.forLanguageTag(device)
}
