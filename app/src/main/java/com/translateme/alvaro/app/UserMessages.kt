package com.translateme.alvaro.app

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/** Aviso que se genera en una pantalla y se ve en otra. Cada historia añade los suyos. */
sealed interface UserMessage {
    data object GameInterrupted : UserMessage

    data object NotEnoughWords : UserMessage

    /** Se ha borrado en otro dispositivo mientras se editaba. */
    data object WordDeleted : UserMessage

    data class DownloadingLanguage(
        val languageName: String,
        val megabytes: Int,
    ) : UserMessage

    data object UnexpectedError : UserMessage
}

/** Cola de avisos. Uno sigue pendiente hasta que se confirma, así que no se pierde al rotar. */
@Singleton
class UserMessages
    @Inject
    constructor() {
        private val _pending = MutableStateFlow(emptyList<UserMessage>())
        val pending: StateFlow<List<UserMessage>> = _pending.asStateFlow()

        fun send(message: UserMessage) = _pending.update { it + message }

        fun consumeFirst() = _pending.update { it.drop(1) }
    }
