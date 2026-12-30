package com.translateme.alvaro.data.sync

import com.translateme.alvaro.data.local.ReviewLogEntity
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.WordEntity

/** Una palabra con cambios y sus repasos sin subir. */
internal data class WordUpload(
    val word: WordEntity,
    val reviews: List<ReviewLogEntity>,
) {
    /** Identifica esta versión de la palabra, también si después cambia en el dispositivo. */
    val revision: String = checkNotNull(word.pendingRevision) { "La palabra no tiene cambios" }
}

/**
 * Lo que se usa de Firestore, para poder probar la subida sin llamarlo. Cada llamada escribe todo o nada
 * y vuelve cuando el servidor lo confirma. Si no, lanza [UploadRejectedException] o [RemoteUnavailableException].
 */
internal interface RemoteStore {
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

/** El servidor no acepta los datos: enviarlos otra vez igual no sirve. */
internal class UploadRejectedException(
    cause: Throwable? = null,
) : Exception(cause)

/** Sin red, sin cupo o sin respuesta: hay que volver a intentarlo más tarde. */
internal class RemoteUnavailableException(
    cause: Throwable? = null,
) : Exception(cause)
