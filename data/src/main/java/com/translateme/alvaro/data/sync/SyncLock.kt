package com.translateme.alvaro.data.sync

import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject
import javax.inject.Singleton

/**
 * No deja apuntar a la vez lo que se sube y lo que se baja. Otro dispositivo puede contestar a una subida antes
 * de que aquí se apunte su confirmación, que entonces dejaría como vigente una revisión antigua.
 */
@Singleton
internal class SyncLock
    @Inject
    constructor() {
        val mutex = Mutex()
    }
