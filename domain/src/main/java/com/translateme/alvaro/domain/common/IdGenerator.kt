package com.translateme.alvaro.domain.common

/** Genera identificadores únicos. Se inyecta para que los tests sean deterministas. */
fun interface IdGenerator {
    fun newId(): String
}
