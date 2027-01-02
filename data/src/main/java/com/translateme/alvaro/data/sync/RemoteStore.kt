package com.translateme.alvaro.data.sync

import com.translateme.alvaro.data.local.ReviewLogEntity
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.WordEntity
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeoutOrNull

/** Una palabra con cambios y sus repasos sin subir. */
internal data class WordUpload(
    val word: WordEntity,
    val reviews: List<ReviewLogEntity>,
) {
    /** Identifica esta versión de la palabra, también si después cambia en el dispositivo. */
    val revision: String = checkNotNull(word.pendingRevision) { "La palabra no tiene cambios" }
}

/** Un idioma tal como está en Firestore. Fechas en milisegundos. */
internal data class RemoteLanguage(
    val languageCode: String,
    val addedAt: Long,
    val updatedAt: Long,
)

/** Una palabra tal como está en Firestore, con todos sus repasos. Si está borrada, no tiene ni textos ni repasos. */
internal data class RemoteWord(
    val id: String,
    val languageCode: String,
    val term: String,
    val translation: String,
    val partOfSpeech: PartOfSpeech?,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val revision: String,
    val reviews: List<ReviewLogEntity>,
)

/** Un documento nuevo o cambiado. */
internal data class RemoteChange<T>(
    val document: T,
    /** Cuándo lo guardó el servidor, en microsegundos. */
    val syncedAt: Long,
)

internal data class RemoteChanges<T>(
    val changes: List<RemoteChange<T>>,
    /** Con esto ya ha llegado todo lo que había. Si no, puede faltar algo anterior a lo recibido. */
    val isUpToDate: Boolean,
)

/** Una parte de las palabras de un idioma. */
internal data class RemotePage(
    val words: List<RemoteWord>,
    /** Para pedir la siguiente. `null` si es la última. */
    val next: String?,
)

/**
 * Lo que se usa de Firestore, para poder probar la sincronización sin llamarlo.
 *
 * Cada subida escribe todo o nada y vuelve cuando el servidor lo confirma. Si no, lanza
 * [RequestRejectedException] o [RemoteUnavailableException].
 *
 * Los `observe` emiten lo que otros dispositivos han guardado después de `after`, en microsegundos,
 * y lo que vayan guardando. Nunca lo que ha guardado `deviceId`. Si se cortan de forma pasajera, fallan con
 * [RemoteUnavailableException].
 *
 * Los `get` responden una vez, siempre con lo que tiene el servidor, y fallan como las subidas.
 */
internal interface RemoteStore {
    fun observeLanguages(
        userId: String,
        deviceId: String,
        after: Long?,
    ): Flow<RemoteChanges<RemoteLanguage>>

    fun observeWords(
        userId: String,
        deviceId: String,
        after: Long?,
    ): Flow<RemoteChanges<RemoteWord>>

    /** Lo mismo que entregaría ahora [observeLanguages]. */
    suspend fun getLanguages(
        userId: String,
        deviceId: String,
        after: Long?,
    ): List<RemoteChange<RemoteLanguage>>

    /** Lo mismo que entregaría ahora [observeWords]. */
    suspend fun getWords(
        userId: String,
        deviceId: String,
        after: Long?,
    ): List<RemoteChange<RemoteWord>>

    /** Una palabra, la haya guardado quien la haya guardado. `null` si no está. */
    suspend fun getWord(
        userId: String,
        id: String,
    ): RemoteWord?

    /** Todos los idiomas de la cuenta, también los que ha guardado este dispositivo. */
    suspend fun getAllLanguages(userId: String): List<RemoteLanguage>

    /** Cuándo se guardó la última palabra de la cuenta, en microsegundos. `null` si no hay ninguna. */
    suspend fun getLastWordSyncedAt(userId: String): Long?

    /** Las palabras no borradas de un idioma, de [limit] en [limit], las haya guardado quien las haya guardado. */
    suspend fun getVocabulary(
        userId: String,
        languageCode: String,
        page: String?,
        limit: Int,
    ): RemotePage

    suspend fun uploadLanguages(
        userId: String,
        deviceId: String,
        languages: List<StudyLanguageEntity>,
    )

    suspend fun uploadWords(
        userId: String,
        deviceId: String,
        words: List<WordUpload>,
    )
}

/** Hace una petición. Si no hay respuesta a tiempo, falla con [RemoteUnavailableException]. */
internal suspend fun <T> SyncConfig.answer(request: suspend () -> T): T {
    // En una lista, para distinguir una respuesta `null` de que no haya respuesta.
    val answer = withTimeoutOrNull(responseTimeout) { listOf(request()) }
    return (answer ?: throw RemoteUnavailableException()).single()
}

/** El servidor no acepta la petición: enviarla otra vez igual no sirve. */
internal class RequestRejectedException(
    cause: Throwable? = null,
) : Exception(cause)

/** Sin red, sin cupo o sin respuesta: hay que volver a intentarlo más tarde. */
internal class RemoteUnavailableException(
    cause: Throwable? = null,
) : Exception(cause)
