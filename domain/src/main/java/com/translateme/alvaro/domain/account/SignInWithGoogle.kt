package com.translateme.alvaro.domain.account

import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.catchUnexpected
import javax.inject.Inject

class SignInWithGoogle
    @Inject
    constructor(
        private val repository: AccountRepository,
        private val errorReporter: ErrorReporter,
    ) {
        /** [idToken] es el que da Credential Manager al elegir la cuenta. */
        suspend operator fun invoke(idToken: String): SignInResult =
            errorReporter.catchUnexpected(onUnexpected = { SignInResult.AuthFailed }) {
                repository.signInWithGoogle(idToken)
            }
    }
