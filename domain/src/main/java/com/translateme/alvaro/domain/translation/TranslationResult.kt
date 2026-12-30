package com.translateme.alvaro.domain.translation

import com.translateme.alvaro.domain.vocabulary.PartOfSpeech

sealed interface TranslationResult {
    /** [candidates] nunca está vacía. */
    data class Success(
        val source: TranslationSource,
        val candidates: List<TranslationCandidate>,
    ) : TranslationResult

    data object NotFound : TranslationResult

    data class Failure(
        val reason: FailureReason,
    ) : TranslationResult
}

enum class TranslationSource { ONLINE, ON_DEVICE }

data class TranslationCandidate(
    val translation: String,
    val partOfSpeech: PartOfSpeech?,
)

enum class FailureReason { INVALID_INPUT, OFFLINE_WITHOUT_MODEL, UNAVAILABLE }
