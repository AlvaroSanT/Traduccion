package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.srs.ReviewLog

class FakeVocabularyRepositoryTest : VocabularyRepositoryContract() {
    override val repository = FakeVocabularyRepository()

    override suspend fun givenStudyLanguage(
        userId: String,
        languageCode: String,
    ) = Unit

    override suspend fun savedReviews(
        userId: String,
        wordId: String,
    ): List<ReviewLog> = repository.savedReviews.filter { it.wordId == wordId }
}
