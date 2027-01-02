package com.translateme.alvaro.feature.login

import androidx.lifecycle.ViewModel
import com.translateme.alvaro.domain.account.PrepareAccount
import com.translateme.alvaro.domain.account.PrepareAccountResult
import com.translateme.alvaro.domain.common.ApplicationScope
import com.translateme.alvaro.domain.language.DownloadMissingModels
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface PreparingAccountUiState {
    data object CheckingLanguages : PreparingAccountUiState

    data object DownloadingVocabulary : PreparingAccountUiState

    data object Error : PreparingAccountUiState
}

sealed interface PreparingAccountEvent {
    data object RetryClicked : PreparingAccountEvent
}

@HiltViewModel
class PreparingAccountViewModel
    @Inject
    constructor(
        private val prepareAccount: PrepareAccount,
        private val downloadMissingModels: DownloadMissingModels,
        @param:ApplicationScope private val applicationScope: CoroutineScope,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<PreparingAccountUiState>(PreparingAccountUiState.CheckingLanguages)
        val uiState: StateFlow<PreparingAccountUiState> = _uiState.asStateFlow()

        init {
            prepare()
        }

        fun onEvent(event: PreparingAccountEvent) {
            when (event) {
                // Un segundo toque antes de que se oculte el botón no debe empezar otra vez.
                PreparingAccountEvent.RetryClicked -> {
                    if (_uiState.compareAndSet(PreparingAccountUiState.Error, PreparingAccountUiState.CheckingLanguages)) prepare()
                }
            }
        }

        /** No es de esta pantalla: se va en cuanto hay idioma activo, y aún falta pedir el modelo. */
        private fun prepare() {
            applicationScope.launch {
                when (prepareAccount(onDownloadStarted = { _uiState.value = PreparingAccountUiState.DownloadingVocabulary })) {
                    PrepareAccountResult.Ready -> downloadMissingModels()

                    // Sigue cargando: la raíz sustituye la pantalla por la selección de idioma.
                    PrepareAccountResult.NoLanguages -> Unit

                    PrepareAccountResult.Failed -> _uiState.value = PreparingAccountUiState.Error
                }
            }
        }
    }
