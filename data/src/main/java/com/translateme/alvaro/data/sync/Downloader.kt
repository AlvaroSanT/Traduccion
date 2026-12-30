package com.translateme.alvaro.data.sync

import com.translateme.alvaro.data.local.AppDatabase
import com.translateme.alvaro.domain.common.DefaultDispatcher
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.sync.ChangesReceiver
import com.translateme.alvaro.domain.sync.UploadScheduler
import kotlinx.coroutines.CoroutineDispatcher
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
        override suspend fun receive(userId: String) = Unit
    }
