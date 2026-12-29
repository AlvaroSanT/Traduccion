package com.translateme.alvaro.feature.login

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** Qué evento sale de cada resultado de Credential Manager (account §3.1). */
class GoogleRequestTest {
    @Test
    fun `elegir una cuenta entrega su token`() =
        runTest {
            assertEquals(LoginEvent.GoogleCredentialReceived("token"), googleRequestEvent { "token" })
        }

    @Test
    fun `A3 cerrar la hoja es una cancelacion, no un error`() =
        runTest {
            assertEquals(LoginEvent.GoogleRequestCancelled, googleRequestEvent { throw GetCredentialCancellationException() })
        }

    @Test
    fun `sin cuentas en el dispositivo`() =
        runTest {
            assertEquals(LoginEvent.NoGoogleAccountFound, googleRequestEvent { throw NoCredentialException() })
        }

    @Test
    fun `cualquier otro error llega con su causa`() =
        runTest {
            val error = GetCredentialUnknownException()

            assertEquals(LoginEvent.GoogleRequestFailed(error), googleRequestEvent { throw error })
        }

    @Test
    fun `cerrar la pantalla no es un error`() {
        assertThrows(CancellationException::class.java) {
            runTest { googleRequestEvent { throw CancellationException() } }
        }
    }
}
