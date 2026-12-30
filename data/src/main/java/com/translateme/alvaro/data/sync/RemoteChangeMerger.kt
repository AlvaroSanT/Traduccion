package com.translateme.alvaro.data.sync

import com.translateme.alvaro.data.local.AppDatabase
import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.srs.Scheduler
import javax.inject.Inject

/** Combina en Room lo que llega de Firestore con lo que hay en el dispositivo (data-model §6). */
internal class RemoteChangeMerger
    @Inject
    constructor(
        private val database: AppDatabase,
        private val scheduler: Scheduler,
        private val deviceLocale: DeviceLocale,
        private val idGenerator: IdGenerator,
    )
