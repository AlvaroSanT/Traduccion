package com.translateme.alvaro.domain.vocabulary

class FakeVocabularyRepositoryTest : VocabularyRepositoryContract() {
    override val repository = FakeVocabularyRepository()

    override suspend fun givenStudyLanguage(
        userId: String,
        languageCode: String,
    ) = Unit
}
