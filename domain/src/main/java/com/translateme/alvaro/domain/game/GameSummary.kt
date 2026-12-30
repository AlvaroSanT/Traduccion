package com.translateme.alvaro.domain.game

import com.translateme.alvaro.domain.srs.Rating

/** El resultado de una partida terminada. Las palabras van en el orden en que salieron. */
data class GameSummary(
    val mode: GameMode,
    val correct: List<SummaryWordItem>,
    val failed: List<SummaryWordItem>,
    /** Si ha terminado porque ya no quedaban palabras. */
    val isVocabularyCompleted: Boolean,
)

data class SummaryWordItem(
    val term: String,
    val translation: String,
    /** El idioma de [term]. */
    val languageCode: String,
    val isCorrect: Boolean,
    /** De quién es la palabra. */
    val ownerId: String,
    /** Si no lo está, se podrá añadir cuando se juegue con palabras de otros. */
    val isInMyVocabulary: Boolean,
)

/** [ownerId] es quien ha jugado: todas las palabras son suyas. */
fun GameState.Finished.summary(ownerId: String): GameSummary {
    val (correct, failed) = answers.map { it.toSummaryItem(ownerId) }.partition { it.isCorrect }
    return GameSummary(mode, correct, failed, isVocabularyCompleted = reason == EndReason.QUEUE_EXHAUSTED)
}

private fun Answer.toSummaryItem(ownerId: String) =
    SummaryWordItem(
        term = question.word.term,
        translation = question.word.translation,
        languageCode = question.word.languageCode,
        isCorrect = rating == Rating.GOOD,
        ownerId = ownerId,
        isInMyVocabulary = true,
    )
