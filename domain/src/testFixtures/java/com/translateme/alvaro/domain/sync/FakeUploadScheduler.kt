package com.translateme.alvaro.domain.sync

/** Apunta de quién se ha pedido subir, una vez por petición. */
class FakeUploadScheduler : UploadScheduler {
    private val _scheduled = mutableListOf<String>()
    val scheduled: List<String> get() = _scheduled

    override suspend fun schedule(userId: String) {
        _scheduled += userId
    }
}
