package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.language.LanguageRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Las palabras del idioma activo, sin un orden concreto. Sin sesión o sin idioma activo no emite. */
internal fun observeActiveVocabulary(
    accounts: AccountRepository,
    languages: LanguageRepository,
    vocabulary: VocabularyRepository,
): Flow<VocabularySnapshot> =
    observeActiveVocabulary(accounts, languages) { userId, languageCode ->
        vocabulary.observeWords(userId, languageCode).map { VocabularySnapshot(languageCode, it) }
    }

/** Lo que da [observe] para el usuario y el idioma activos. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun observeActiveVocabulary(
    accounts: AccountRepository,
    languages: LanguageRepository,
    observe: (userId: String, languageCode: String) -> Flow<VocabularySnapshot>,
): Flow<VocabularySnapshot> =
    accounts
        .observeSession()
        .flatMapLatest { session ->
            if (session == null) {
                flowOf(null)
            } else {
                languages.observeActiveLanguage(session.userId).map { code -> code?.let { ActiveLanguage(session.userId, it) } }
            }
        }.distinctUntilChanged()
        .flatMapLatest { active ->
            if (active == null) emptyFlow() else observe(active.userId, active.code)
        }

private data class ActiveLanguage(
    val userId: String,
    val code: String,
)
