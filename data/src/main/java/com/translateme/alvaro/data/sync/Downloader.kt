package com.translateme.alvaro.data.sync

import androidx.room3.withWriteTransaction
import com.translateme.alvaro.data.local.AppDatabase
import com.translateme.alvaro.domain.common.DefaultDispatcher
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.common.catchUnexpected
import com.translateme.alvaro.domain.sync.ChangesReceiver
import com.translateme.alvaro.domain.sync.UploadScheduler
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Escucha en Firestore lo que cambian otros dispositivos y lo guarda en Room. */
internal class Downloader
    @Inject
    constructor(
        private val database: AppDatabase,
        private val remoteStore: RemoteStore,
        private val merger: RemoteChangeMerger,
        private val syncLock: SyncLock,
        private val uploads: UploadScheduler,
        private val idGenerator: IdGenerator,
        private val errorReporter: ErrorReporter,
        private val config: SyncConfig,
        @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
    ) : ChangesReceiver {
        override suspend fun receive(userId: String) =
            errorReporter.catchUnexpected(onUnexpected = {}) {
                withContext(dispatcher) {
                    var retryDelay = config.firstRetryDelay
                    while (true) {
                        try {
                            listen(userId)
                        } catch (_: RemoteUnavailableException) {
                            delay(retryDelay)
                            retryDelay *= 2
                        }
                    }
                }
            }

        private suspend fun listen(userId: String): Unit =
            coroutineScope {
                val state = database.syncState(userId, idGenerator)
                val languagesReceived = CompletableDeferred<Unit>()
                launch {
                    remoteStore
                        .observeLanguages(userId, state.deviceId, state.languagesCursor)
                        .saveEach(
                            userId,
                            merge = { merger.merge(userId, it) },
                            setCursor = { database.syncStateDao().setLanguagesCursor(userId, it) },
                            onUpToDate = { languagesReceived.complete(Unit) },
                        )
                }
                // Si una palabra llegara antes que su idioma, se crearía con las fechas de la palabra.
                languagesReceived.await()
                remoteStore
                    .observeWords(userId, state.deviceId, state.wordsCursor)
                    .saveEach(
                        userId,
                        merge = { merger.merge(userId, it) },
                        setCursor = { database.syncStateDao().setWordsCursor(userId, it) },
                    )
            }

        /** Guarda lo que llega junto con su cursor, todo o nada. */
        private suspend fun <T> Flow<RemoteChanges<T>>.saveEach(
            userId: String,
            merge: suspend (T) -> Boolean,
            setCursor: suspend (Long) -> Unit,
            onUpToDate: () -> Unit = {},
        ) {
            var newest: Long? = null
            collect { (changes, isUpToDate) ->
                newest = (listOfNotNull(newest) + changes.map { it.syncedAt }).maxOrNull()
                // El cursor solo avanza cuando no falta nada anterior: si no, lo que falta no se pediría nunca.
                val cursor = newest?.takeIf { isUpToDate }
                if (changes.isNotEmpty() || cursor != null) {
                    val needsUpload =
                        syncLock.mutex.withLock {
                            database.withWriteTransaction {
                                val pending = changes.count { merge(it.document) }
                                cursor?.let { setCursor(it) }
                                pending > 0
                            }
                        }
                    if (needsUpload) uploads.schedule(userId)
                }
                if (isUpToDate) onUpToDate()
            }
        }
    }
