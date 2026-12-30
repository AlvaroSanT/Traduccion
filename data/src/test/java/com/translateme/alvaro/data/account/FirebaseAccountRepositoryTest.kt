package com.translateme.alvaro.data.account

import com.google.firebase.FirebaseNetworkException
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.UserEntity
import com.translateme.alvaro.data.local.inMemoryDatabase
import com.translateme.alvaro.domain.account.Session
import com.translateme.alvaro.domain.account.SignInResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FirebaseAccountRepositoryTest {
    private val database = inMemoryDatabase()
    private val auth = FakeAuthClient()
    private val repository = FirebaseAccountRepository(auth, database.userDao())

    @After
    fun tearDown() = database.close()

    @Test
    fun `sin usuario en Firebase no hay sesion`() =
        runTest {
            assertNull(repository.observeSession().first())
        }

    @Test
    fun `entrar con Google crea la fila del usuario y su sesion`() =
        runTest {
            assertEquals(SignInResult.SignedIn, repository.signInWithGoogle("token"))

            assertEquals(listOf("token"), auth.receivedTokens)
            assertEquals(UserEntity("ana", isGuest = false), database.userDao().observe("ana").first())
            assertEquals(Session("ana", isGuest = false), repository.observeSession().first())
        }

    @Test
    fun `entrar como invitado crea la fila del usuario y su sesion`() =
        runTest {
            assertEquals(SignInResult.SignedIn, repository.signInAsGuest())

            assertEquals(UserEntity("invitado", isGuest = true), database.userDao().observe("invitado").first())
            assertEquals(Session("invitado", isGuest = true), repository.observeSession().first())
        }

    @Test
    fun `como invitado y sin red el resultado es NoConnection y no hay sesion`() =
        runTest {
            auth.error = FirebaseNetworkException("sin red")

            assertEquals(SignInResult.NoConnection, repository.signInAsGuest())
            assertNull(repository.observeSession().first())
        }

    @Test
    fun `volver a entrar conserva los datos que ya tenia en el dispositivo`() =
        runTest {
            val language = StudyLanguageEntity("ana", "de", addedAt = 1, updatedAt = 1, isDirty = true, isDownloaded = true)
            database.userDao().insert(UserEntity("ana", isGuest = false))
            database.studyLanguageDao().insert(language)

            repository.signInWithGoogle("token")

            assertEquals(listOf(language), database.studyLanguageDao().observeAll("ana").first())
        }

    @Test
    fun `si el proceso murio antes de crear la fila, se crea al leer la sesion`() =
        runTest {
            auth.currentUser.value = AuthUser("ana", isAnonymous = false)

            assertEquals(Session("ana", isGuest = false), repository.observeSession().first())
            assertEquals(UserEntity("ana", isGuest = false), database.userDao().observe("ana").first())
        }

    @Test
    fun `si es invitado lo dice Room`() =
        runTest {
            database.userDao().insert(UserEntity("ana", isGuest = true))
            auth.currentUser.value = AuthUser("ana", isAnonymous = false)

            assertEquals(Session("ana", isGuest = true), repository.observeSession().first())
        }

    @Test
    fun `sin red el resultado es NoConnection y no hay sesion`() =
        runTest {
            auth.error = FirebaseNetworkException("sin red")

            assertEquals(SignInResult.NoConnection, repository.signInWithGoogle("token"))
            assertNull(repository.observeSession().first())
        }

    @Test
    fun `un fallo que no entiende lo deja pasar`() =
        runTest {
            val error = IllegalStateException()
            auth.error = error

            assertSame(error, runCatching { repository.signInWithGoogle("token") }.exceptionOrNull())
        }
}

internal class FakeAuthClient : AuthClient {
    val currentUser = MutableStateFlow<AuthUser?>(null)
    val receivedTokens = mutableListOf<String>()
    var error: Exception? = null

    /** El token que se da sin renovar y, después, el renovado. */
    var token: suspend (forceRefresh: Boolean) -> String = { forceRefresh -> if (forceRefresh) "renovado" else "actual" }

    override fun observeUser(): Flow<AuthUser?> = currentUser

    override suspend fun signInWithGoogle(idToken: String): AuthUser {
        error?.let { throw it }
        receivedTokens += idToken
        return AuthUser("ana", isAnonymous = false).also { currentUser.value = it }
    }

    override suspend fun signInAnonymously(): AuthUser {
        error?.let { throw it }
        return AuthUser("invitado", isAnonymous = true).also { currentUser.value = it }
    }

    override suspend fun idToken(forceRefresh: Boolean): String = token(forceRefresh)
}
