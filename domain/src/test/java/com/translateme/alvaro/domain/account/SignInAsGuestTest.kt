package com.translateme.alvaro.domain.account

import com.translateme.alvaro.domain.common.FakeErrorReporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SignInAsGuestTest {
    private val repository = FakeAccountRepository()
    private val reporter = FakeErrorReporter()
    private val signInAsGuest = SignInAsGuest(repository, reporter)

    @Test
    fun `inicia la sesion de invitado`() =
        runTest {
            assertEquals(SignInResult.SignedIn, signInAsGuest())

            assertEquals(repository.guestSession, repository.session.value)
        }

    @Test
    fun `quedarse sin red no se informa como error`() =
        runTest {
            repository.guestSignIn = { SignInResult.NoConnection }

            assertEquals(SignInResult.NoConnection, signInAsGuest())
            assertEquals(emptyList<Throwable>(), reporter.reported)
        }

    @Test
    fun `cualquier otro fallo es AuthFailed y se informa`() =
        runTest {
            val error = IllegalStateException()
            repository.guestSignIn = { throw error }

            assertEquals(SignInResult.AuthFailed, signInAsGuest())
            assertEquals(listOf<Throwable>(error), reporter.reported)
        }

    @Test
    fun `D7 cancelar no informa de ningun error`() {
        repository.guestSignIn = { throw CancellationException() }

        assertThrows(CancellationException::class.java) { runTest { signInAsGuest() } }
        assertEquals(emptyList<Throwable>(), reporter.reported)
    }
}
