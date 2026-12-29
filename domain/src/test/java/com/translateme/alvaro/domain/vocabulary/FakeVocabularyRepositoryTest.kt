package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.srs.Rating
import java.time.Instant

class FakeVocabularyRepositoryTest : VocabularyRepositoryContract() {
    override val repository = FakeVocabularyRepository()

    override suspend fun givenStudyLanguage(
        userId: String,
        languageCode: String,
    ) = Unit

    override suspend fun givenReview(
        wordId: String,
        rating: Rating,
        at: Instant,
    ) = repository.addReview(wordId, rating, at)
}
