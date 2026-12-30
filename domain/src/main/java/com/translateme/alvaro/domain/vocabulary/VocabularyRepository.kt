package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.srs.QueueCandidate
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.srs.SrsState
import kotlinx.coroutines.flow.Flow
import java.time.Instant

data class WordMatches(
    /** Sin un orden concreto. */
    val words: List<Word>,
    /** Cuántas tiene el idioma, coincidan o no. */
    val totalCount: Int,
)

/** Las palabras del dispositivo. Todo se pide para un usuario: nunca devuelve las de otro. */
interface VocabularyRepository {
    /** Las palabras no borradas de un idioma, sin un orden concreto. */
    fun observeWords(
        userId: String,
        languageCode: String,
    ): Flow<List<Word>>

    /**
     * De las palabras de [observeWords], las que contienen [term] en el término o [translation] en la traducción. Los dos
     * llegan ya normalizados, como `searchTerm` y `normalizedTranslation`.
     */
    fun searchWords(
        userId: String,
        languageCode: String,
        term: String,
        translation: String,
    ): Flow<WordMatches>

    /** `null` si no existe, si está borrada o si es de otro usuario. */
    suspend fun getWord(
        userId: String,
        id: String,
    ): Word?

    /** Las palabras no borradas de un idioma con su último acierto, una vez cada una y sin un orden concreto. */
    suspend fun getQueueCandidates(
        userId: String,
        languageCode: String,
    ): List<QueueCandidate>

    /** Guarda una palabra nueva. El idioma de estudio ya tiene que existir. */
    suspend fun addWord(
        userId: String,
        word: Word,
    )

    /**
     * Cambia los textos, el tipo y `updatedAt` de una palabra. No toca nada más: su estado SRS sigue
     * siendo el guardado, aunque el de [word] sea otro. Devuelve `false`, sin guardar nada, si
     * [getWord] no la devolvería.
     */
    suspend fun updateWord(
        userId: String,
        word: Word,
    ): Boolean

    /**
     * Guarda repasos y el nuevo estado SRS de sus palabras, todo o nada. Omite los repasos que ya
     * existen y los de palabras que [getWord] no devolvería. [srsAfter] recibe todos los repasos de
     * la palabra, también los anteriores, y no puede usar el repositorio.
     */
    suspend fun addReviews(
        userId: String,
        reviews: List<ReviewLog>,
        srsAfter: (Word, List<ReviewLog>) -> SrsState,
    )

    /**
     * Deja pendiente el borrado de una palabra: ninguna otra función la devuelve ni la cambia, pero su
     * historial se conserva. Si [getWord] no la devolvería, no hace nada.
     */
    suspend fun markForDeletion(
        userId: String,
        id: String,
        now: Instant,
    )

    /** Cuántas palabras tienen el borrado pendiente, de todos los idiomas. */
    fun observePendingDeletionCount(userId: String): Flow<Int>

    /** Las palabras con el borrado pendiente vuelven a estar como antes. */
    suspend fun undoDeletions(userId: String)

    /** Borra del todo, con sus repasos, las palabras con el borrado pendiente. Todas o ninguna. */
    suspend fun confirmDeletions(
        userId: String,
        now: Instant,
    )

    /**
     * Borra del todo, con sus repasos, las palabras de un idioma, también las que tienen el borrado
     * pendiente. Todas o ninguna. El idioma de estudio sigue existiendo.
     */
    suspend fun deleteVocabulary(
        userId: String,
        languageCode: String,
        now: Instant,
    )
}
