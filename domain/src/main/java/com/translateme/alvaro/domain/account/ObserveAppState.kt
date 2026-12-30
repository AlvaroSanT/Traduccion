package com.translateme.alvaro.domain.account

import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.reportUnexpected
import com.translateme.alvaro.domain.language.LanguageRepository
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject

class ObserveAppState
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val vocabulary: VocabularyRepository,
        private val clock: Clock,
        private val errorReporter: ErrorReporter,
    ) {
        @OptIn(ExperimentalCoroutinesApi::class)
        operator fun invoke(): Flow<AppState> =
            accounts
                .observeSession()
                .flatMapLatest { session -> if (session == null) flowOf(AppState.SignedOut) else observeSignedIn(session) }
                .distinctUntilChanged()
                .reportUnexpected(errorReporter)

        // Provisional: hasta que se prepare la cuenta (US-22), una de Google también pasa a elegir idioma.
        private fun observeSignedIn(session: Session): Flow<AppState> =
            languages.observeActiveLanguage(session.userId).map { if (it == null) AppState.NeedsLanguage else AppState.Ready }
    }
