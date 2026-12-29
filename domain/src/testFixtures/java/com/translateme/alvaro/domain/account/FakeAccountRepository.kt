package com.translateme.alvaro.domain.account

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Al entrar, la sesión es la de [googleSession], salvo que [signIn] diga otra cosa. */
class FakeAccountRepository : AccountRepository {
    val googleSession = Session(userId = "google", isGuest = false)
    val session = MutableStateFlow<Session?>(null)
    val receivedTokens = mutableListOf<String>()

    var signIn: suspend () -> SignInResult = {
        session.value = googleSession
        SignInResult.SignedIn
    }

    override fun observeSession(): Flow<Session?> = session

    override suspend fun signInWithGoogle(idToken: String): SignInResult {
        receivedTokens += idToken
        return signIn()
    }
}
