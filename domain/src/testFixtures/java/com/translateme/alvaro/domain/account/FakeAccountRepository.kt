package com.translateme.alvaro.domain.account

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Al entrar, la sesión es [googleSession] o [guestSession], salvo que [signIn] o [guestSignIn] digan otra cosa. */
class FakeAccountRepository : AccountRepository {
    val googleSession = Session(userId = "google", isGuest = false)
    val guestSession = Session(userId = "guest", isGuest = true)
    val session = MutableStateFlow<Session?>(null)
    val receivedTokens = mutableListOf<String>()

    var signIn: suspend () -> SignInResult = {
        session.value = googleSession
        SignInResult.SignedIn
    }

    var guestSignIn: suspend () -> SignInResult = {
        session.value = guestSession
        SignInResult.SignedIn
    }

    override fun observeSession(): Flow<Session?> = session

    override suspend fun signInWithGoogle(idToken: String): SignInResult {
        receivedTokens += idToken
        return signIn()
    }

    override suspend fun signInAsGuest(): SignInResult = guestSignIn()
}
