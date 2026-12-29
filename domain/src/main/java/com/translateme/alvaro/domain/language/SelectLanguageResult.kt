package com.translateme.alvaro.domain.language

sealed interface SelectLanguageResult {
    data object Selected : SelectLanguageResult

    data object Unexpected : SelectLanguageResult
}
