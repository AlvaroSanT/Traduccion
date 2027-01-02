package com.translateme.alvaro.data.sync

import androidx.room3.withWriteTransaction
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import com.translateme.alvaro.data.local.AppDatabase
import com.translateme.alvaro.domain.account.AccountDownloader
import com.translateme.alvaro.domain.common.DefaultDispatcher
import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.sync.UploadScheduler
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * Baja lo que ya había en la cuenta (data-model §5.3). Lo que cambie después llega por [Downloader].
 *
 * Cada lectura se guarda sin soltar [SyncLock]: si entretanto se aplicara un borrado más reciente, guardar después la
 * lectura antigua recuperaría la palabra.
 */
internal class RemoteAccountDownloader
    @Inject
    constructor(
        private val database: AppDatabase,
        private val remoteStore: RemoteStore,
        private val merger: RemoteChangeMerger,
        private val syncLock: SyncLock,
        private val uploads: UploadScheduler,
        private val workManager: WorkManager,
        private val idGenerator: IdGenerator,
        private val config: SyncConfig,
        @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
    ) : AccountDownloader {
        override suspend fun downloadLanguages(userId: String): List<String>? =
            withContext(dispatcher) {
                try {
                    saveLanguages(userId)
                    database.studyLanguageDao().getCodesByLastSelected(userId)
                } catch (_: RemoteUnavailableException) {
                    null
                }
            }

        override suspend fun downloadVocabulary(
            userId: String,
            languageCode: String,
        ): Boolean =
            withContext(dispatcher) {
                try {
                    if (languageCode in database.studyLanguageDao().getNotDownloaded(userId)) saveVocabulary(userId, languageCode)
                    true
                } catch (_: RemoteUnavailableException) {
                    false
                }
            }

        override suspend fun scheduleRemaining(userId: String) {
            val request =
                OneTimeWorkRequestBuilder<VocabularyDownloadWorker>()
                    .setInputData(workDataOf(VocabularyDownloadWorker.USER_ID to userId))
                    .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                    .setBackoffCriteria(
                        BackoffPolicy.EXPONENTIAL,
                        config.firstRetryDelay.inWholeMilliseconds,
                        TimeUnit.MILLISECONDS,
                    ).build()
            // Retoma por donde iba, así que sustituir un trabajo que espera para reintentar solo lo adelanta.
            workManager.enqueueUniqueWork(vocabularyDownloadWorkName(userId), ExistingWorkPolicy.REPLACE, request).await()
        }

        /** Baja todos los que falten. Falla con [RemoteUnavailableException] si el servidor no responde. */
        suspend fun downloadRemaining(userId: String) =
            withContext(dispatcher) {
                database.studyLanguageDao().getNotDownloaded(userId).forEach { saveVocabulary(userId, it) }
            }

        private suspend fun saveLanguages(userId: String) {
            val hasCursor = database.syncState(userId, idGenerator).wordsCursor != null
            save(
                userId,
                read = {
                    // Antes que los idiomas: uno creado entre las dos lecturas quedaría sin las palabras anteriores al cursor.
                    val cursor = if (hasCursor) null else remoteStore.getLastWordSyncedAt(userId)
                    cursor to remoteStore.getAllLanguages(userId)
                },
                merge = { (cursor, languages) ->
                    val dao = database.studyLanguageDao()
                    // De un idioma que ya se usaba aquí sin haber escuchado nunca, sus palabras solo llegan si se pide todo.
                    if (cursor != null && dao.countDownloaded(userId) == 0) database.syncStateDao().setWordsCursor(userId, cursor)
                    languages.count { merger.merge(userId, it, isDownloaded = false) } > 0
                },
            )
        }

        private suspend fun saveVocabulary(
            userId: String,
            languageCode: String,
        ) {
            var next: String? = null
            do {
                save(
                    userId,
                    read = { remoteStore.getVocabulary(userId, languageCode, next, config.pageSize) },
                    merge = { page ->
                        next = page.next
                        val pending = page.words.count { merger.merge(userId, it) }
                        if (page.next == null) database.studyLanguageDao().markDownloaded(userId, languageCode)
                        pending > 0
                    },
                )
            } while (next != null)
        }

        /** Guarda una lectura, todo o nada. [merge] devuelve si ha quedado algo que Firestore no tiene. */
        private suspend fun <T> save(
            userId: String,
            read: suspend () -> T,
            merge: suspend (T) -> Boolean,
        ) {
            val needsUpload =
                syncLock.mutex.withLock {
                    val answer = config.answer(read)
                    database.withWriteTransaction { merge(answer) }
                }
            if (needsUpload) uploads.schedule(userId)
        }
    }

internal fun vocabularyDownloadWorkName(userId: String) = "vocabulary-download-$userId"
