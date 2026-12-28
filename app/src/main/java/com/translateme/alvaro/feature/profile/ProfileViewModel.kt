package com.translateme.alvaro.feature.profile

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

data object ProfileUiState

/** Vacío: su contenido llega más adelante. */
@HiltViewModel
class ProfileViewModel
    @Inject
    constructor() : ViewModel() {
        val uiState: StateFlow<ProfileUiState> = MutableStateFlow(ProfileUiState).asStateFlow()
    }
