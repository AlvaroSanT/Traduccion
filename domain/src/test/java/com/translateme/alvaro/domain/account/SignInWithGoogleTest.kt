package com.translateme.alvaro.domain.account

import com.translateme.alvaro.domain.common.FakeErrorReporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SignInWithGoogleTest {
    private val repository = FakeAccountRepository()
    private val reporter = FakeErrorReporter()
    private val signInWithGoogle = SignInWithGoogle(repository, reporter)

    @Test
    fun `con el token de Google inicia la sesion`() =
        runTest {
            assertEquals(SignInResult.SignedIn, signInWithGoogle("token"))

            assertEquals(listOf("token"), repository.receivedTokens)
            assertEquals(repository.googleSession, repository.session.value)
        }

    @Test
    fun `quedarse sin red no se informa como error`() =
        runTest {
            repository.signIn = { SignInResult.NoConnection }

            assertEquals(SignInResult.NoConnection, signInWithGoogle("token"))
            assertEquals(emptyList<Throwable>(), reporter.reported)
        }

    @Test
    fun `cualquier otro fallo es AuthFailed y se informa`() =
        runTest {
            val error = IllegalStateException()
            repository.signIn = { throw error }

            assertEquals(SignInResult.AuthFailed, signInWithGoogle("token"))
            assertEquals(listOf<Throwable>(error), reporter.reported)
        }

    @Test
    fun `D7 cancelar no informa de ningun error`() {
        repository.signIn = { throw CancellationException() }

        assertThrows(CancellationException::class.java) { runTest { signInWithGoogle("token") } }
        assertEquals(emptyList<Throwable>(), reporter.reported)
    }
}
