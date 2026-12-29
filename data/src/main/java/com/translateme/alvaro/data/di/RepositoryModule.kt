package com.translateme.alvaro.data.di

import com.translateme.alvaro.data.account.FirebaseAccountRepository
import com.translateme.alvaro.data.vocabulary.RoomVocabularyRepository
import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    internal abstract fun bindAccountRepository(repository: FirebaseAccountRepository): AccountRepository

    @Binds
    internal abstract fun bindVocabularyRepository(repository: RoomVocabularyRepository): VocabularyRepository
}
