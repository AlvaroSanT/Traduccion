package com.translateme.alvaro.data.account

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.google.firebase.FirebaseNetworkException
import com.translateme.alvaro.data.di.DatabaseModule
import com.translateme.alvaro.data.language.RoomLanguageRepository
import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.account.AppState
import com.translateme.alvaro.domain.account.EmptyAccount
import com.translateme.alvaro.domain.account.ObserveAppState
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.LanguageRepository
import com.translateme.alvaro.domain.sync.FakeUploadScheduler
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Clock
import java.time.Instant

/** Cerrar la app y volver a abrirla sin red, con Room y DataStore en ficheros de verdad. */
@RunWith(RobolectricTestRunner::class)
class KeepSessionTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `A1 con Google y un idioma activo se sigue dentro, con el mismo idioma`() =
        runTest {
            openApp(user = null) {
                accounts.signInWithGoogle("token")
                languages.selectLanguage("ana", "fr", Instant.ofEpochMilli(1))
                languages.selectLanguage("ana", "de", Instant.ofEpochMilli(2))
            }

            openApp(AuthUser("ana", isAnonymous = false), isOffline = true) {
                assertEquals(AppState.Ready, firstState())
                assertEquals("de", languages.observeActiveLanguage("ana").first())
            }
        }

    @Test
    fun `A1 como invitado y con un idioma activo se sigue dentro, con el mismo idioma`() =
        runTest {
            openApp(user = null) {
                accounts.signInAsGuest()
                languages.selectLanguage("invitado", "de", Instant.ofEpochMilli(1))
            }

            openApp(AuthUser("invitado", isAnonymous = true), isOffline = true) {
                assertEquals(AppState.Ready, firstState())
                assertEquals("de", languages.observeActiveLanguage("invitado").first())
            }
        }

    @Test
    fun `el ultimo idioma elegido sigue siendo el activo al volver a abrir la app`() =
        runTest {
            openApp(user = null) {
                accounts.signInAsGuest()
                listOf("de", "fr", "it", "fr").forEach { languages.selectLanguage("invitado", it, Instant.EPOCH) }
            }

            openApp(AuthUser("invitado", isAnonymous = true), isOffline = true) {
                assertEquals("fr", languages.observeActiveLanguage("invitado").first())
            }
        }

    @Test
    fun `un invitado que cerro la app sin elegir idioma pasa a elegirlo`() =
        runTest {
            openApp(user = null) { accounts.signInAsGuest() }

            openApp(AuthUser("invitado", isAnonymous = true), isOffline = true) {
                assertEquals(AppState.NeedsLanguage, firstState())
            }
        }

    @Test
    fun `A2 una cuenta de Google que cerro la app sin idioma se prepara otra vez, tambien sin conexion`() =
        runTest {
            openApp(user = null) { accounts.signInWithGoogle("token") }

            openApp(AuthUser("ana", isAnonymous = false), isOffline = true) {
                assertEquals(AppState.PreparingAccount, firstState())
            }
        }

    /** [user] es el que Firebase recuerda de la vez anterior. */
    private suspend fun openApp(
        user: AuthUser?,
        isOffline: Boolean = false,
        use: suspend OpenApp.() -> Unit,
    ) {
        val job = Job()
        val database = DatabaseModule.provideDatabase(RuntimeEnvironment.getApplication())
        val preferences =
            PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) {
                folder.root.resolve("test.preferences_pb")
            }
        val auth = FakeAuthClient()
        auth.currentUser.value = user
        if (isOffline) auth.error = FirebaseNetworkException("sin red")
        try {
            OpenApp(
                FirebaseAccountRepository(auth, database.userDao()),
                RoomLanguageRepository(database.studyLanguageDao(), preferences, FakeUploadScheduler()),
            ).use()
        } finally {
            // Hasta que no se sueltan los ficheros, no se pueden volver a abrir.
            job.cancelAndJoin()
            database.close()
        }
    }

    private class OpenApp(
        val accounts: AccountRepository,
        val languages: LanguageRepository,
    ) {
        /** El primero es el que quita la splash: si no fuera el definitivo, se vería otra pantalla un momento. */
        suspend fun firstState(): AppState =
            ObserveAppState(
                accounts,
                languages,
                FakeVocabularyRepository(),
                FakeUploadScheduler(),
                EmptyAccount(),
                Clock.systemUTC(),
                FakeErrorReporter(),
            )().first()
    }
}
