package com.translateme.alvaro.domain.vocabulary

import kotlinx.coroutines.flow.Flow

/** Las palabras del dispositivo. Todo se pide para un usuario: nunca devuelve las de otro. */
interface VocabularyRepository {
    /** Las palabras no borradas de un idioma, sin un orden concreto. */
    fun observeWords(
        userId: String,
        languageCode: String,
    ): Flow<List<Word>>

    /** `null` si no existe, si está borrada o si es de otro usuario. */
    suspend fun getWord(
        userId: String,
        id: String,
    ): Word?

    /** Guarda una palabra nueva. El idioma de estudio ya tiene que existir. */
    suspend fun addWord(
        userId: String,
        word: Word,
    )
}
