package com.translateme.alvaro.data.account

import com.google.firebase.FirebaseNetworkException
import com.translateme.alvaro.data.local.UserDao
import com.translateme.alvaro.data.local.UserEntity
import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.account.Session
import com.translateme.alvaro.domain.account.SignInResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** El usuario lo da Firebase Auth. Si es invitado, su fila de Room. */
internal class FirebaseAccountRepository
    @Inject
    constructor(
        private val authClient: AuthClient,
        private val userDao: UserDao,
    ) : AccountRepository {
        @OptIn(ExperimentalCoroutinesApi::class)
        override fun observeSession(): Flow<Session?> =
            authClient.observeUser().flatMapLatest { user -> if (user == null) flowOf(null) else observeSession(user) }

        private fun observeSession(user: AuthUser): Flow<Session?> =
            flow {
                // El proceso puede morir después de entrar y antes de crear la fila.
                createIfMissing(user)
                emitAll(userDao.observe(user.id).map { row -> row?.let { Session(it.id, it.isGuest) } })
            }

        override suspend fun signInWithGoogle(idToken: String): SignInResult =
            try {
                createIfMissing(authClient.signInWithGoogle(idToken))
                SignInResult.SignedIn
            } catch (_: FirebaseNetworkException) {
                SignInResult.NoConnection
            }

        override suspend fun signInAsGuest(): SignInResult = TODO()

        private suspend fun createIfMissing(user: AuthUser) = userDao.insertIfMissing(UserEntity(user.id, user.isAnonymous))
    }
