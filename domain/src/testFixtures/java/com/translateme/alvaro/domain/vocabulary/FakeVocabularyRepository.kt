package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.srs.QueueCandidate
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.srs.SrsState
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
        val isPendingDeletion: Boolean = false,
    )

    private val words = MutableStateFlow(emptyList<Owned>())

    override fun observeWords(
        userId: String,
        languageCode: String,
    ): Flow<List<Word>> =
        words.map { all ->
            all.filter { it.userId == userId && it.word.languageCode == languageCode && !it.isPendingDeletion }.map { it.word }
        }

    override fun searchWords(
        userId: String,
        languageCode: String,
        term: String,
        translation: String,
    ): Flow<WordMatches> =
        observeWords(userId, languageCode).map { all ->
            WordMatches(all.filter { term in it.searchTerm || translation in it.normalizedTranslation }, all.size)
        }

    override suspend fun getWord(
        userId: String,
        id: String,
    ): Word? = words.value.find { it.userId == userId && it.word.id == id && !it.isPendingDeletion }?.word

    override suspend fun getQueueCandidates(
        userId: String,
        languageCode: String,
    ): List<QueueCandidate> =
        observeWords(userId, languageCode).first().map { word ->
            val correct = savedReviews.filter { it.wordId == word.id && it.rating == Rating.GOOD }
            QueueCandidate(word, lastCorrectAt = correct.maxOfOrNull { it.reviewedAt })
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

    override suspend fun updateWord(
        userId: String,
        word: Word,
    ): Boolean {
        val saved = getWord(userId, word.id) ?: return false
        val updated = word.copy(languageCode = saved.languageCode, createdAt = saved.createdAt, srs = saved.srs)
        words.update { all -> all.map { if (it.word.id == word.id) it.copy(word = updated) else it } }
        return true
    }

    /** Los repasos guardados, de todas las palabras. */
    var savedReviews = emptyList<ReviewLog>()
        private set

    override suspend fun addReviews(
        userId: String,
        reviews: List<ReviewLog>,
        srsAfter: (Word, List<ReviewLog>) -> SrsState,
    ) {
        var newWords = words.value
        var newReviews = savedReviews
        for ((wordId, wordReviews) in reviews.groupBy { it.wordId }) {
            val word = getWord(userId, wordId) ?: continue
            val missing = wordReviews.filter { review -> newReviews.none { it.id == review.id } }
            if (missing.isEmpty()) continue
            newReviews = newReviews + missing
            val srs = srsAfter(word, newReviews.filter { it.wordId == wordId })
            newWords = newWords.map { if (it.word.id == wordId) it.copy(word = word.copy(srs = srs)) else it }
        }
        words.value = newWords
        savedReviews = newReviews
    }

    override suspend fun markForDeletion(
        userId: String,
        id: String,
        now: Instant,
    ) = words.update { all ->
        all.map { if (it.userId == userId && it.word.id == id) it.copy(isPendingDeletion = true) else it }
    }

    override fun observePendingDeletionCount(userId: String): Flow<Int> =
        words.map { all -> all.count { it.userId == userId && it.isPendingDeletion } }

    override suspend fun undoDeletions(userId: String) =
        words.update { all -> all.map { if (it.userId == userId) it.copy(isPendingDeletion = false) else it } }

    override suspend fun confirmDeletions(
        userId: String,
        now: Instant,
    ) = delete { it.userId == userId && it.isPendingDeletion }

    override suspend fun deleteVocabulary(
        userId: String,
        languageCode: String,
        now: Instant,
    ) = delete { it.userId == userId && it.word.languageCode == languageCode }

    /** Con sus repasos. */
    private fun delete(isDeleted: (Owned) -> Boolean) {
        val (deleted, kept) = words.value.partition(isDeleted)
        words.value = kept
        savedReviews = savedReviews.filter { review -> deleted.none { it.word.id == review.wordId } }
    }

    /** Como si se borrara en otro dispositivo. */
    fun deleteWord(id: String) = words.update { all -> all.filterNot { it.word.id == id } }
}
