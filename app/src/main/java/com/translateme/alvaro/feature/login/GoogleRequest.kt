package com.translateme.alvaro.feature.login

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.translateme.alvaro.R
import kotlinx.coroutines.CancellationException

/** Abre la pantalla de cuentas de Google. [activity] tiene que ser la Activity: se abre encima de ella. */
internal suspend fun requestGoogleAccount(activity: Context): LoginEvent =
    googleRequestEvent {
        // Lo genera el plugin de Google Services a partir de google-services.json.
        val option = GetSignInWithGoogleOption.Builder(activity.getString(R.string.default_web_client_id)).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val response = CredentialManager.create(activity).getCredential(activity, request)
        GoogleIdTokenCredential.createFrom(response.credential.data).idToken
    }

/** Convierte cada resultado de Credential Manager en su evento. */
internal suspend fun googleRequestEvent(getIdToken: suspend () -> String): LoginEvent =
    try {
        LoginEvent.GoogleCredentialReceived(getIdToken())
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: GetCredentialCancellationException) {
        LoginEvent.GoogleRequestCancelled
    } catch (_: NoCredentialException) {
        LoginEvent.NoGoogleAccountFound
    } catch (error: Exception) {
        LoginEvent.GoogleRequestFailed(error)
    }
