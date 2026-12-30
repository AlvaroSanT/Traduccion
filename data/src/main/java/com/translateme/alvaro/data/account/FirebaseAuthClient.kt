package com.translateme.alvaro.data.account

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

internal class FirebaseAuthClient
    @Inject
    constructor(
        private val auth: FirebaseAuth,
    ) : AuthClient {
        override fun observeUser(): Flow<AuthUser?> =
            callbackFlow {
                val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.toAuthUser()) }
                auth.addAuthStateListener(listener)
                awaitClose { auth.removeAuthStateListener(listener) }
            }.distinctUntilChanged()

        override suspend fun signInWithGoogle(idToken: String): AuthUser {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            return checkNotNull(auth.signInWithCredential(credential).await().user).toAuthUser()
        }

        override suspend fun signInAnonymously(): AuthUser = checkNotNull(auth.signInAnonymously().await().user).toAuthUser()

        override suspend fun idToken(forceRefresh: Boolean): String {
            val user = checkNotNull(auth.currentUser) { "No hay sesión" }
            return checkNotNull(user.getIdToken(forceRefresh).await().token)
        }
    }

private fun FirebaseUser.toAuthUser() = AuthUser(uid, isAnonymous)
