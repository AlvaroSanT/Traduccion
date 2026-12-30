package com.translateme.alvaro.domain.sync

import kotlinx.coroutines.awaitCancellation

/** Apunta de quién se escucha ahora y de quién se ha escuchado. */
class FakeChangesReceiver : ChangesReceiver {
    private val _received = mutableListOf<String>()
    val received: List<String> get() = _received
    var current: String? = null
        private set

    override suspend fun receive(userId: String) {
        _received += userId
        current = userId
        try {
            awaitCancellation()
        } finally {
            current = null
        }
    }
}
