package com.translateme.alvaro.domain.account

import kotlinx.coroutines.flow.Flow

interface AccountRepository {
    /** `null` si no hay sesión. */
    fun observeSession(): Flow<Session?>

    /** Quedarse sin red es un resultado; cualquier otro fallo, una excepción. */
    suspend fun signInWithGoogle(idToken: String): SignInResult

    /** Crea un usuario anónimo. Falla igual que [signInWithGoogle]. */
    suspend fun signInAsGuest(): SignInResult
}
