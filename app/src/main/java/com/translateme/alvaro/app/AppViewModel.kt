package com.translateme.alvaro.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.translateme.alvaro.domain.account.ObserveSession
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

private const val STOP_TIMEOUT_MILLIS = 5_000L
private val RETRY_STEP = 5.seconds

/** Decide qué pila se ve. */
sealed interface AppUiState {
    data object Loading : AppUiState

    data object SignedOut : AppUiState

    data object PreparingAccount : AppUiState

    data object NeedsLanguage : AppUiState

    data object Ready : AppUiState
}

@HiltViewModel
class AppViewModel
    @Inject
    constructor(
        observeSession: ObserveSession,
    ) : ViewModel() {
        // Provisional: con cualquier sesión se ven las cuatro secciones, hasta que haya selección de idioma
        // (US-30) y US-23 lo calcule también a partir del idioma activo.
        val uiState: StateFlow<AppUiState> =
            observeSession()
                .map { session -> if (session == null) AppUiState.SignedOut else AppUiState.Ready }
                // El error ya está informado: se conserva lo que se veía o, si aún no se veía nada, el login.
                // Se vuelve a leer, cada vez más tarde: si no, entrar después no cambiaría lo que se ve.
                .retryWhen { _, attempt ->
                    if (isLoading()) emit(AppUiState.SignedOut)
                    delay(RETRY_STEP * (attempt + 1).toInt())
                    true
                }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AppUiState.Loading)

        private fun isLoading() = uiState.value == AppUiState.Loading
    }
