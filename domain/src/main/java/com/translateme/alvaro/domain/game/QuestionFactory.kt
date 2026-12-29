package com.translateme.alvaro.domain.game

import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.vocabulary.Word
import kotlin.random.Random

data class Question(
    /** Empieza en 1 y no cuenta las palabras saltadas. */
    val number: Int,
    val word: Word,
    val options: List<String>,
    val correctIndex: Int,
    /** El id de su `ReviewLog`, para que guardar dos veces no lo duplique. */
    val reviewId: String,
)

/** Prepara las preguntas de una partida. Todo el azar está aquí: después, la partida es determinista. */
class QuestionFactory(
    private val random: Random,
    private val idGenerator: IdGenerator,
) {
    /**
     * Una pregunta por palabra de [queue], en su orden. [queue] tiene que ser el vocabulario completo del
     * idioma, porque los distractores también salen de ahí. Se salta las palabras sin 3 distractores.
     */
    fun create(queue: List<Word>): List<Question> =
        queue
            .mapNotNull { word -> pickDistractors(word, queue)?.let { word to it } }
            .mapIndexed { index, (word, distractors) ->
                val options = (distractors + word).shuffled(random)
                Question(
                    number = index + 1,
                    word = word,
                    options = options.map { it.translation },
                    correctIndex = options.indexOf(word),
                    reviewId = idGenerator.newId(),
                )
            }

    /** `null` si no hay suficientes. */
    private fun pickDistractors(
        word: Word,
        vocabulary: List<Word>,
    ): List<Word>? {
        // Todas las traducciones del término son correctas, aunque otra palabra también las tenga.
        val correct =
            vocabulary
                .filter { it.normalizedTerm == word.normalizedTerm }
                .mapTo(mutableSetOf()) { it.normalizedTranslation }
        return vocabulary
            .filter { it.normalizedTranslation !in correct }
            .shuffled(random)
            // El orden es estable: dentro de cada grupo se mantiene el azar.
            .sortedByDescending { word.partOfSpeech != null && it.partOfSpeech == word.partOfSpeech }
            .distinctBy { it.normalizedTranslation }
            .take(DISTRACTORS)
            .takeIf { it.size == DISTRACTORS }
    }

    private companion object {
        const val DISTRACTORS = 3
    }
}
