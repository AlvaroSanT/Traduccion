package com.translateme.alvaro.feature.home

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

data object HomeUiState

/** Vacío: su contenido llega más adelante. */
@HiltViewModel
class HomeViewModel
    @Inject
    constructor() : ViewModel() {
        val uiState: StateFlow<HomeUiState> = MutableStateFlow(HomeUiState).asStateFlow()
    }
