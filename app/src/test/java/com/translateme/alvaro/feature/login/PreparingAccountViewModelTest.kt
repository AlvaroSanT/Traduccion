package com.translateme.alvaro.feature.login

import com.translateme.alvaro.domain.account.EmptyAccount
import com.translateme.alvaro.domain.account.FakeAccountDownloader
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.account.PrepareAccount
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.DownloadMissingModels
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.language.FakeModelRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class PreparingAccountViewModelTest {
    private val accounts = FakeAccountRepository().apply { session.value = googleSession }
    private val languages = FakeLanguageRepository()
    private val downloader = FakeAccountDownloader(languages = listOf("de"))
    private val models = FakeModelRepository(downloaded = setOf("en", "es"))
    private val emptyAccount = EmptyAccount()
    private val reporter = FakeErrorReporter()

    @Test
    fun `consulta los idiomas, avisa de que prepara la cuenta y activa el idioma`() {
        val check = CompletableDeferred<Unit>()
        val download = CompletableDeferred<Boolean>()
        downloader.onCheck = check::await
        downloader.onDownload = download::await
        val viewModel = viewModel()
        assertEquals(PreparingAccountUiState.CheckingLanguages, viewModel.uiState.value)

        check.complete(Unit)
        assertEquals(PreparingAccountUiState.DownloadingVocabulary, viewModel.uiState.value)
        assertEquals(emptyMap<String, String>(), languages.active.value)

        // Sigue cargando: al haber idioma activo, la raíz sustituye la pantalla.
        download.complete(true)
        assertEquals(PreparingAccountUiState.DownloadingVocabulary, viewModel.uiState.value)
        assertEquals(mapOf("google" to "de"), languages.active.value)
    }

    @Test
    fun `el modelo sin conexion se pide al terminar, sin esperar a los demas idiomas`() {
        viewModel()

        assertEquals(listOf("de" to "es"), models.downloads)
        assertEquals(listOf("google"), downloader.scheduled)
    }

    @Test
    fun `una cuenta sin idiomas sigue cargando hasta que se ve la seleccion de idioma`() {
        downloader.languages = emptyList()

        assertEquals(PreparingAccountUiState.CheckingLanguages, viewModel().uiState.value)

        assertEquals("google", emptyAccount.userId.value)
        assertEquals(emptyList<Pair<String, String>>(), models.downloads)
    }

    @Test
    fun `M12 A2 sin conexion se ve el error, y cada toque en Reintentar repite la consulta una vez`() {
        downloader.languages = null
        val viewModel = viewModel()
        assertEquals(PreparingAccountUiState.Error, viewModel.uiState.value)

        val check = CompletableDeferred<Unit>()
        downloader.onCheck = check::await
        repeat(2) { viewModel.onEvent(PreparingAccountEvent.RetryClicked) }
        assertEquals(PreparingAccountUiState.CheckingLanguages, viewModel.uiState.value)
        assertEquals(2, downloader.checks)

        downloader.languages = listOf("de")
        check.complete(Unit)
        assertEquals(mapOf("google" to "de"), languages.active.value)
    }

    @Test
    fun `si falla la descarga del vocabulario se ve el error`() {
        downloader.onDownload = { false }

        assertEquals(PreparingAccountUiState.Error, viewModel().uiState.value)
        assertEquals(emptyMap<String, String>(), languages.active.value)
    }

    private fun viewModel() =
        PreparingAccountViewModel(
            PrepareAccount(accounts, languages, downloader, emptyAccount, reporter),
            DownloadMissingModels(accounts, languages, models, { Locale.forLanguageTag("es") }, reporter),
            CoroutineScope(UnconfinedTestDispatcher()),
        )
}
