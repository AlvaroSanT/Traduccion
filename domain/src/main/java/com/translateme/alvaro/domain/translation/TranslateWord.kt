package com.translateme.alvaro.domain.translation

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.Connectivity
import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.catchUnexpected
import com.translateme.alvaro.domain.language.LanguageRepository
import com.translateme.alvaro.domain.language.translationLanguage
import com.translateme.alvaro.domain.vocabulary.WordRules
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class TranslateWord
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        @param:Online private val online: Translator,
        @param:OnDevice private val onDevice: Translator,
        private val connectivity: Connectivity,
        private val deviceLocale: DeviceLocale,
        private val errorReporter: ErrorReporter,
    ) {
        /** Traduce del idioma activo al del dispositivo: con el Worker y, si no puede, con ML Kit. */
        suspend operator fun invoke(term: String): TranslationResult =
            catchUnexpected {
                if (WordRules.validate(term) == null) {
                    translate(term.trim())
                } else {
                    TranslationResult.Failure(FailureReason.INVALID_INPUT)
                }
            }

        private suspend fun translate(text: String): TranslationResult {
            val userId = checkNotNull(accounts.observeSession().first()) { "No hay sesión" }.userId
            val from = checkNotNull(languages.observeActiveLanguage(userId).first()) { "No hay idioma activo" }
            val to = translationLanguage(deviceLocale.get())

            val onlineResult = if (connectivity.isConnected()) catchUnexpected { online.translate(text, from, to) } else unavailable
            val result = if (onlineResult == unavailable) onDevice.translate(text, from, to) else onlineResult
            return when {
                result is TranslationResult.Success -> result.withoutLongCandidates()
                result == unavailable && !connectivity.isConnected() -> TranslationResult.Failure(FailureReason.OFFLINE_WITHOUT_MODEL)
                else -> result
            }
        }

        private fun TranslationResult.Success.withoutLongCandidates(): TranslationResult {
            val valid = candidates.filter { WordRules.validate(it.translation) == null }
            return if (valid.isEmpty()) TranslationResult.NotFound else copy(candidates = valid)
        }

        private suspend fun catchUnexpected(block: suspend () -> TranslationResult): TranslationResult =
            errorReporter.catchUnexpected(onUnexpected = { unavailable }, block)
    }

private val unavailable = TranslationResult.Failure(FailureReason.UNAVAILABLE)
