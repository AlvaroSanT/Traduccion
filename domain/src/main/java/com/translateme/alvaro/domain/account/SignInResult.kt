package com.translateme.alvaro.domain.account

sealed interface SignInResult {
    data object SignedIn : SignInResult

    data object NoConnection : SignInResult

    data object AuthFailed : SignInResult
}
