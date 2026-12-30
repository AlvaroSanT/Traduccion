package com.translateme.alvaro.data.sync

import androidx.room3.withWriteTransaction
import com.translateme.alvaro.data.local.AppDatabase
import com.translateme.alvaro.data.local.SyncStateEntity
import com.translateme.alvaro.domain.common.IdGenerator

/** El estado de sincronización de un usuario. La primera vez lo crea, con el identificador de este dispositivo. */
internal suspend fun AppDatabase.syncState(
    userId: String,
    idGenerator: IdGenerator,
): SyncStateEntity =
    withWriteTransaction {
        syncStateDao().insertIfMissing(SyncStateEntity(userId, idGenerator.newId(), wordsCursor = null, languagesCursor = null))
        checkNotNull(syncStateDao().get(userId))
    }
