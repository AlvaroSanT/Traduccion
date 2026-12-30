package com.translateme.alvaro.domain.language

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.catchUnexpected
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import kotlinx.coroutines.flow.first
import java.time.Clock
import javax.inject.Inject

class SelectStudyLanguage
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val vocabulary: VocabularyRepository,
        private val clock: Clock,
        private val errorReporter: ErrorReporter,
    ) {
        /**
         * Lo elige para el usuario de la sesión. Lo borrado hasta entonces ya no se puede deshacer. Si ya era el activo, no
         * hace nada.
         */
        suspend operator fun invoke(languageCode: String): SelectLanguageResult =
            errorReporter.catchUnexpected(onUnexpected = { SelectLanguageResult.Unexpected }) {
                val session = checkNotNull(accounts.observeSession().first()) { "No hay sesión" }
                if (languages.observeActiveLanguage(session.userId).first() != languageCode) {
                    val now = clock.instant()
                    vocabulary.confirmDeletions(session.userId, now)
                    languages.selectLanguage(session.userId, languageCode, now)
                }
                SelectLanguageResult.Selected
            }
    }
