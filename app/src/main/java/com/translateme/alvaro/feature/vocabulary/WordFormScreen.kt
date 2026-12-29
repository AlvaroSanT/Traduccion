package com.translateme.alvaro.feature.vocabulary

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun WordFormRoute(
    viewModel: WordFormViewModel,
    onClose: () -> Unit,
) = Unit

@Composable
fun WordFormContent(
    state: WordFormUiState,
    termField: TextFieldState,
    translationField: TextFieldState,
    onEvent: (WordFormEvent) -> Unit,
    modifier: Modifier = Modifier,
) = Unit
