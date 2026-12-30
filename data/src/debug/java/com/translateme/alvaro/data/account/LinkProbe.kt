package com.translateme.alvaro.data.account

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.memoryCacheSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

private const val SECOND_APP = "link-check"

/**
 * Contesta a las tres preguntas de `account.md` §9 con el Firebase real.
 *
 * 1. Vincula a un invitado con una cuenta de Google sin usar y mira qué lleva el token renovado.
 * 2. Con otro invitado y la misma cuenta, que ya existe, hace las tres llamadas con un solo ID token.
 *
 * No escribe en Firestore. Al terminar borra el usuario de Google solo si lo ha creado esta prueba.
 * [report] nunca recibe tokens, correos ni `uid`.
 */
internal class LinkProbe(
    private val context: Context,
    private val requestIdToken: suspend () -> String,
    private val report: (String) -> Unit,
) {
    private val auth = FirebaseAuth.getInstance()

    /** La cuenta de Google que ha creado esta prueba: la única que se puede borrar. */
    private var createdUserId: String? = null

    suspend fun run() {
        if (auth.currentUser != null) {
            report("Hay una sesión abierta. Ciérrala en la app, o borra sus datos, y repite la prueba.")
            return
        }
        try {
            linkNewAccount()
            auth.signOut()
            linkExistingAccount()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            report("PRUEBA INTERRUMPIDA: ${error.summary()}")
        } finally {
            cleanUp()
        }
    }

    private suspend fun linkNewAccount() {
        report("PARTE 1. Elige una cuenta de Google que no se haya usado en la app.")
        val guest = checkNotNull(auth.signInAnonymously().await().user)
        val guestId = guest.uid
        val credential = GoogleAuthProvider.getCredential(requestIdToken(), null)
        try {
            guest.linkWithCredential(credential).await()
        } catch (_: FirebaseAuthUserCollisionException) {
            guest.delete().await()
            report("Pregunta 3 SIN RESPUESTA: esa cuenta ya existía. Repite la prueba con otra.")
            return
        }
        createdUserId = guestId
        report("Vincular conserva el uid: ${auth.currentUser?.uid == guestId}")
        reportIdentity("sin renovar", guest, forceRefresh = false)
        reportIdentity("renovado", guest, forceRefresh = true)
        step("Pregunta 3: las reglas dejan leer al recién vinculado") { readOneWord(FirebaseFirestore.getInstance(), guestId) }
    }

    private suspend fun linkExistingAccount() {
        report("PARTE 2. Elige la misma cuenta. Se pide una sola vez.")
        val guest = checkNotNull(auth.signInAnonymously().await().user)
        val guestId = guest.uid
        val idToken = requestIdToken()

        val collision =
            try {
                guest.linkWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                false
            } catch (_: FirebaseAuthUserCollisionException) {
                true
            }
        report("Llamada 1, vincular: la cuenta ya existe = $collision")
        if (!collision) {
            // Se ha elegido otra cuenta, sin usar: la prueba la acaba de crear.
            guest.delete().await()
            report("Preguntas 1 y 2 SIN RESPUESTA: en la parte 2 hay que elegir la misma cuenta.")
            return
        }

        val secondApp = FirebaseApp.initializeApp(context.applicationContext, auth.app.options, SECOND_APP)
        try {
            checkInSecondApp(secondApp, idToken)
        } finally {
            FirebaseAuth.getInstance(secondApp).signOut()
            secondApp.delete()
        }
        report("La sesión del invitado sigue intacta: ${auth.currentUser?.uid == guestId}")

        step("Pregunta 2: llamada 3, entrar en la instancia principal con el mismo ID token") {
            auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        }
    }

    private suspend fun checkInSecondApp(
        app: FirebaseApp,
        idToken: String,
    ) {
        val secondAuth = FirebaseAuth.getInstance(app)
        val isSignedIn =
            step("Preguntas 1 y 2: llamada 2, entrar en la segunda instancia con el mismo ID token") {
                secondAuth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            }
        if (!isSignedIn) return
        val firestore = FirebaseFirestore.getInstance(app)
        firestore.firestoreSettings = firestoreSettings { setLocalCacheSettings(memoryCacheSettings { }) }
        step("Pregunta 1: leer Firestore en la segunda instancia") {
            readOneWord(firestore, checkNotNull(secondAuth.currentUser).uid)
        }
    }

    /** La consulta de `account.md` §5.2: una lectura, sin pasar por la caché. */
    private suspend fun readOneWord(
        firestore: FirebaseFirestore,
        userId: String,
    ) {
        firestore
            .collection("users/$userId/words")
            .whereEqualTo("deletedAt", null)
            .limit(1)
            .get(Source.SERVER)
            .await()
    }

    private suspend fun reportIdentity(
        name: String,
        user: FirebaseUser,
        forceRefresh: Boolean,
    ) {
        val token = user.getIdToken(forceRefresh).await()
        val identities = (token.claims["firebase"] as? Map<*, *>)?.get("identities") as? Map<*, *>
        val hasGoogle = identities?.containsKey("google.com") == true
        report("Pregunta 3: token $name, identidad de Google = $hasGoogle, sign_in_provider = ${token.signInProvider}")
    }

    private suspend fun step(
        name: String,
        block: suspend () -> Unit,
    ): Boolean =
        try {
            block()
            report("$name: SÍ")
            true
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            report("$name: NO, ${error.summary()}")
            false
        }

    private suspend fun cleanUp() {
        val user = auth.currentUser
        val isDeleted =
            user != null &&
                (user.isAnonymous || user.uid == createdUserId) &&
                step("Limpieza: borrar el usuario de la prueba") { user.delete().await() }
        if (createdUserId != null && !(isDeleted && user?.uid == createdUserId)) {
            report("Queda en Firebase Auth la cuenta de la parte 1. Bórrala en la consola antes de repetir la prueba.")
        }
        auth.signOut()
        report("FIN")
    }
}

/** El tipo y el código del error. El mensaje se omite por si lleva datos de la cuenta. */
private fun Exception.summary(): String {
    val code =
        when (this) {
            is FirebaseAuthException -> errorCode
            is FirebaseFirestoreException -> code.name
            else -> null
        }
    return listOfNotNull(javaClass.simpleName, code).joinToString(" ")
}
