package com.translateme.alvaro.data.sync

import androidx.room3.withWriteTransaction
import com.translateme.alvaro.data.account.AuthClient
import com.translateme.alvaro.data.local.AppDatabase
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.SyncStateEntity
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.common.catchUnexpected
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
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

/** Sube a Firestore lo que Room tiene marcado, sin leer nada antes. */
@Singleton
internal class Uploader
    @Inject
    constructor(
        private val database: AppDatabase,
        private val authClient: AuthClient,
        private val remoteStore: RemoteStore,
        private val idGenerator: IdGenerator,
        private val errorReporter: ErrorReporter,
        private val config: SyncConfig,
    ) {
        /**
         * Un cambio sustituye el trabajo en curso por otro. El nuevo espera a que el anterior apunte lo que
         * ha subido: si no, enviaría una `baseRevision` antigua y las reglas lo rechazarían.
         */
        private val mutex = Mutex()

        suspend fun upload(userId: String): UploadResult =
            errorReporter.catchUnexpected(onUnexpected = { UploadResult.RETRY }) {
                mutex.withLock {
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
            val deviceId = deviceId(userId)
            database
                .studyLanguageDao()
                .getDirty(userId)
                .chunked(config.batchSize)
                .forEach { uploadLanguages(userId, deviceId, it) }
            // La lista se pide una vez: si se repitiera hasta vaciarla, una palabra rechazada no la dejaría terminar.
            database.wordDao().getPendingUploadIds(userId).chunked(config.batchSize).forEach { ids ->
                uploadWords(userId, deviceId, pendingWords(userId, ids))
            }
        }

        private suspend fun deviceId(userId: String): String =
            database.withWriteTransaction {
                val dao = database.syncStateDao()
                dao.insertIfMissing(SyncStateEntity(userId, idGenerator.newId(), wordsCursor = null, languagesCursor = null))
                checkNotNull(dao.get(userId)).deviceId
            }

        private suspend fun uploadLanguages(
            userId: String,
            deviceId: String,
            languages: List<StudyLanguageEntity>,
        ) = deliver(
            languages,
            send = { remoteStore.uploadLanguages(userId, deviceId, it) },
            confirm = { sent ->
                val dao = database.studyLanguageDao()
                sent.forEach { dao.confirmUpload(userId, it.languageCode, it.updatedAt) }
            },
        )

        private suspend fun uploadWords(
            userId: String,
            deviceId: String,
            words: List<WordUpload>,
        ) = deliver(
            words,
            send = { remoteStore.uploadWords(userId, deviceId, it) },
            confirm = { sent ->
                sent.forEach { upload ->
                    database.wordDao().confirmUpload(userId, upload.word.id, upload.revision)
                    database.reviewLogDao().markSynced(upload.reviews.map { it.id })
                }
            },
        )

        /** Las palabras tal como están ahora, con sus repasos: han podido cambiar mientras se subía otro lote. */
        private suspend fun pendingWords(
            userId: String,
            ids: List<String>,
        ): List<WordUpload> =
            database.withWriteTransaction {
                val reviews = database.reviewLogDao().getUnsynced(ids).groupBy { it.wordId }
                database.wordDao().getPendingUploads(userId, ids).map { WordUpload(it, reviews[it.id].orEmpty()) }
            }

        /** Envía [items] y apunta en Room que se han subido. Si los rechazan, uno a uno, para que solo se quede el que falla. */
        private suspend fun <T> deliver(
            items: List<T>,
            send: suspend (List<T>) -> Unit,
            confirm: suspend (List<T>) -> Unit,
        ) {
            if (items.isEmpty()) return
            currentCoroutineContext().ensureActive()
            try {
                // Lo que ya ha salido hay que apuntarlo aunque el trabajo se cancele entretanto.
                withContext(NonCancellable) {
                    withTimeoutOrNull(config.responseTimeout) { send(items) } ?: throw RemoteUnavailableException()
                    database.withWriteTransaction { confirm(items) }
                }
            } catch (rejection: UploadRejectedException) {
                if (items.size > 1) {
                    items.forEach { deliver(listOf(it), send, confirm) }
                } else {
                    // Sigue pendiente. Combinarla con lo que haya en Firestore llega con US-92.
                    errorReporter.report(rejection)
                }
            }
        }
    }
