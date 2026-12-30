package com.translateme.alvaro.data.sync

import androidx.room3.withWriteTransaction
import com.translateme.alvaro.data.account.AuthClient
import com.translateme.alvaro.data.local.AppDatabase
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.common.catchUnexpected
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

internal enum class UploadResult {
    /** No queda nada que merezca la pena reintentar ahora. */
    DONE,
    RETRY,
}

/** Sube a Firestore lo que Room tiene marcado. Solo lee si se lo rechazan. */
@Singleton
internal class Uploader
    @Inject
    constructor(
        private val database: AppDatabase,
        private val authClient: AuthClient,
        private val remoteStore: RemoteStore,
        private val merger: RemoteChangeMerger,
        private val idGenerator: IdGenerator,
        private val errorReporter: ErrorReporter,
        private val config: SyncConfig,
        private val syncLock: SyncLock,
    ) {
        /**
         * Un cambio sustituye el trabajo en curso por otro. El nuevo espera a que el anterior apunte lo que
         * ha subido: si no, enviaría una `baseRevision` antigua y las reglas lo rechazarían.
         */
        suspend fun upload(userId: String): UploadResult =
            errorReporter.catchUnexpected(onUnexpected = { UploadResult.RETRY }) {
                syncLock.mutex.withLock {
                    try {
                        if (canUpload(userId)) uploadPending(userId)
                        UploadResult.DONE
                    } catch (_: RemoteUnavailableException) {
                        UploadResult.RETRY
                    }
                }
            }

        private suspend fun canUpload(userId: String) =
            authClient.observeUser().first()?.id == userId && database.userDao().isGuest(userId) == false

        private suspend fun uploadPending(userId: String) {
            val deviceId = database.syncState(userId, idGenerator).deviceId
            uploadLanguages(userId, deviceId)
            // La lista se pide una vez: si se repitiera hasta vaciarla, una palabra rechazada no la dejaría terminar.
            database
                .wordDao()
                .getPendingUploadIds(userId)
                .chunked(config.batchSize)
                .forEach { uploadWords(userId, deviceId, it) }
        }

        private suspend fun uploadLanguages(
            userId: String,
            deviceId: String,
        ) = database.studyLanguageDao().getDirty(userId).chunked(config.batchSize).forEach { batch ->
            if (sendLanguages(userId, deviceId, batch) != null) {
                // Uno a uno, para que solo se quede el que falla.
                batch.forEach { language -> sendLanguages(userId, deviceId, listOf(language))?.let { errorReporter.report(it) } }
            }
        }

        /**
         * Si las reglas rechazan el lote, otro dispositivo ha cambiado alguna palabra: se baja lo que falta, se
         * combina y se repite. Si no basta, una a una. La que siga sin entrar queda pendiente y se informa.
         */
        private suspend fun uploadWords(
            userId: String,
            deviceId: String,
            ids: List<String>,
        ) {
            sendWords(userId, deviceId, ids) ?: return
            reportingRejection { downloadChanges(userId) }
            // Al combinar, un idioma puede haber quedado con fechas que Firestore no tiene.
            uploadLanguages(userId, deviceId)
            sendWords(userId, deviceId, ids) ?: return
            ids.forEach { id ->
                sendWords(userId, deviceId, listOf(id)) ?: return@forEach
                reportingRejection { downloadWord(userId, id) }
                sendWords(userId, deviceId, listOf(id))?.let { errorReporter.report(it) }
            }
        }

        /** Combina en Room todo lo que han cambiado otros dispositivos, junto con su cursor. */
        private suspend fun downloadChanges(userId: String) {
            val state = database.syncState(userId, idGenerator)
            val languages = answer { remoteStore.getLanguages(userId, state.deviceId, state.languagesCursor) }
            val words = answer { remoteStore.getWords(userId, state.deviceId, state.wordsCursor) }
            database.withWriteTransaction {
                languages.forEach { merger.merge(userId, it.document) }
                words.forEach { merger.merge(userId, it.document) }
                languages.maxOfOrNull { it.syncedAt }?.let { database.syncStateDao().setLanguagesCursor(userId, it) }
                words.maxOfOrNull { it.syncedAt }?.let { database.syncStateDao().setWordsCursor(userId, it) }
            }
        }

        /** Como [downloadChanges], pero encuentra también lo que subió este dispositivo sin que le llegara la confirmación. */
        private suspend fun downloadWord(
            userId: String,
            id: String,
        ) {
            val word = answer { remoteStore.getWord(userId, id) } ?: return
            database.withWriteTransaction { merger.merge(userId, word) }
        }

        /** Sin poder leer no se combina, pero las demás palabras se siguen subiendo. */
        private suspend fun reportingRejection(download: suspend () -> Unit) =
            try {
                download()
            } catch (rejection: RequestRejectedException) {
                errorReporter.report(rejection)
            }

        private suspend fun sendLanguages(
            userId: String,
            deviceId: String,
            languages: List<StudyLanguageEntity>,
        ) = send(
            request = { remoteStore.uploadLanguages(userId, deviceId, languages) },
            confirm = {
                val dao = database.studyLanguageDao()
                languages.forEach { dao.confirmUpload(userId, it.languageCode, it.updatedAt) }
            },
        )

        private suspend fun sendWords(
            userId: String,
            deviceId: String,
            ids: List<String>,
        ): RequestRejectedException? {
            val words = pendingWords(userId, ids)
            if (words.isEmpty()) return null
            return send(
                request = { remoteStore.uploadWords(userId, deviceId, words) },
                confirm = {
                    words.forEach { upload ->
                        database.wordDao().confirmUpload(userId, upload.word.id, upload.revision)
                        database.reviewLogDao().markSynced(upload.reviews.map { it.id })
                    }
                },
            )
        }

        /** Las palabras tal como están ahora, con sus repasos: han podido cambiar mientras se subía otro lote. */
        private suspend fun pendingWords(
            userId: String,
            ids: List<String>,
        ): List<WordUpload> =
            database.withWriteTransaction {
                val reviews = database.reviewLogDao().getUnsynced(ids).groupBy { it.wordId }
                database.wordDao().getPendingUploads(userId, ids).map { WordUpload(it, reviews[it.id].orEmpty()) }
            }

        /** Hace un envío y apunta en Room que se ha subido. Devuelve el rechazo, o `null` si se ha aceptado. */
        private suspend fun send(
            request: suspend () -> Unit,
            confirm: suspend () -> Unit,
        ): RequestRejectedException? {
            currentCoroutineContext().ensureActive()
            return try {
                // Lo que ya ha salido hay que apuntarlo aunque el trabajo se cancele entretanto.
                withContext(NonCancellable) {
                    answer(request)
                    database.withWriteTransaction { confirm() }
                }
                null
            } catch (rejection: RequestRejectedException) {
                rejection
            }
        }

        private suspend fun <T> answer(request: suspend () -> T): T {
            // En una lista, para distinguir una respuesta `null` de que no haya respuesta.
            val answer = withTimeoutOrNull(config.responseTimeout) { listOf(request()) }
            return (answer ?: throw RemoteUnavailableException()).single()
        }
    }
