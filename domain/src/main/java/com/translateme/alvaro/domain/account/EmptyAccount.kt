package com.translateme.alvaro.domain.account

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * La cuenta que se ha consultado y no tiene idiomas. Solo dura lo que el proceso: al volver a abrir la app se consulta
 * otra vez, por si se ha elegido alguno en otro dispositivo.
 */
@Singleton
class EmptyAccount
    @Inject
    constructor() {
        private val _userId = MutableStateFlow<String?>(null)

        /** `null` si no hay ninguna. */
        val userId: StateFlow<String?> = _userId.asStateFlow()

        fun set(userId: String?) {
            _userId.value = userId
        }
    }
