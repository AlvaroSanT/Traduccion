package com.translateme.alvaro.domain.account

import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.catchUnexpected
import javax.inject.Inject

class SignInAsGuest
    @Inject
    constructor(
        private val repository: AccountRepository,
        private val errorReporter: ErrorReporter,
    ) {
        suspend operator fun invoke(): SignInResult =
            errorReporter.catchUnexpected(onUnexpected = { SignInResult.AuthFailed }) { repository.signInAsGuest() }
    }
