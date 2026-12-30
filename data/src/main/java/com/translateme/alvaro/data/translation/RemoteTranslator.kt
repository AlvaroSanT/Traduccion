package com.translateme.alvaro.data.translation

import com.translateme.alvaro.data.account.AuthClient
import com.translateme.alvaro.domain.translation.TranslationResult
import com.translateme.alvaro.domain.translation.Translator
import javax.inject.Inject

/** Traduce con el Worker. */
internal class RemoteTranslator
    @Inject
    constructor(
        private val api: TranslationApi,
        private val authClient: AuthClient,
        private val config: TranslationConfig,
    ) : Translator {
        override suspend fun translate(
            text: String,
            from: String,
            to: String,
        ): TranslationResult = TODO()
    }
