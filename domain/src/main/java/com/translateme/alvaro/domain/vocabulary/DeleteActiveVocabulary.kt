package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.WriteResult
import com.translateme.alvaro.domain.common.catchUnexpected
import com.translateme.alvaro.domain.language.LanguageRepository
import kotlinx.coroutines.flow.first
import java.time.Clock
import javax.inject.Inject

class DeleteActiveVocabulary
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val vocabulary: VocabularyRepository,
        private val clock: Clock,
        private val errorReporter: ErrorReporter,
    ) {
        /** Borra todas las palabras del idioma activo, que lo sigue siendo. No se puede deshacer. */
        suspend operator fun invoke(): WriteResult =
            errorReporter.catchUnexpected(onUnexpected = { WriteResult.Unexpected }) {
                val userId = checkNotNull(accounts.observeSession().first()) { "No hay sesión" }.userId
                val languageCode = checkNotNull(languages.observeActiveLanguage(userId).first()) { "No hay idioma activo" }
                vocabulary.deleteVocabulary(userId, languageCode, clock.instant())
                WriteResult.Done
            }
    }
