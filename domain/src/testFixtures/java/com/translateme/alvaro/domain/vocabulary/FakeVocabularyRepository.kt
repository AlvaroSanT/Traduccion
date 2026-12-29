package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.srs.QueueCandidate
import com.translateme.alvaro.domain.srs.Rating
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant

/** Guarda las palabras en memoria. A diferencia del real, no comprueba que exista el idioma de estudio. */
class FakeVocabularyRepository : VocabularyRepository {
    private data class Owned(
        val userId: String,
        val word: Word,
    )

    private data class Review(
        val wordId: String,
        val rating: Rating,
        val at: Instant,
    )

    private val reviews = mutableListOf<Review>()
    private val words = MutableStateFlow(emptyList<Owned>())

    override fun observeWords(
        userId: String,
        languageCode: String,
    ): Flow<List<Word>> =
        words.map { all ->
            all.filter { it.userId == userId && it.word.languageCode == languageCode }.map { it.word }
        }

    override suspend fun getWord(
        userId: String,
        id: String,
    ): Word? = words.value.find { it.userId == userId && it.word.id == id }?.word

    override suspend fun getQueueCandidates(
        userId: String,
        languageCode: String,
    ): List<QueueCandidate> =
        observeWords(userId, languageCode).first().map { word ->
            val correct = reviews.filter { it.wordId == word.id && it.rating == Rating.GOOD }
            QueueCandidate(word, lastCorrectAt = correct.maxOfOrNull { it.at })
        }

    /** Un repaso ya guardado. No cambia el estado SRS de la palabra. */
    fun addReview(
        wordId: String,
        rating: Rating,
        at: Instant,
    ) {
        reviews += Review(wordId, rating, at)
    }

    override suspend fun addWord(
        userId: String,
        word: Word,
    ) {
        words.update { all ->
            check(all.none { it.word.id == word.id }) { "Ya existe una palabra con ese id" }
            all + Owned(userId, word)
        }
    }
}
