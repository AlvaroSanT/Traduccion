package com.translateme.alvaro.data.account

import kotlinx.coroutines.flow.Flow

internal data class AuthUser(
    val id: String,
    val isAnonymous: Boolean,
)

/** Lo que se usa de Firebase Auth, para poder probar el repositorio sin llamarlo. */
internal interface AuthClient {
    /** Emite el usuario actual al empezar, también sin red, y cada vez que cambia. `null` si no hay. */
    fun observeUser(): Flow<AuthUser?>

    suspend fun signInWithGoogle(idToken: String): AuthUser

    suspend fun signInAnonymously(): AuthUser

    /** El token que identifica al usuario en el Worker. [forceRefresh] pide otro aunque el actual no haya caducado. */
    suspend fun idToken(forceRefresh: Boolean): String
}
