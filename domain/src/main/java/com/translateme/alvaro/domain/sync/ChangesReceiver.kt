package com.translateme.alvaro.domain.sync

/** Trae al dispositivo lo que el usuario hace en otros. */
fun interface ChangesReceiver {
    /** Escucha hasta que se cancela, y guarda en el dispositivo cada cambio que llega. Si no puede seguir, informa y vuelve. */
    suspend fun receive(userId: String)
}
