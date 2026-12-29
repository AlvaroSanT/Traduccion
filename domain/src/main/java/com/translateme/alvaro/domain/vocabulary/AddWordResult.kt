package com.translateme.alvaro.domain.vocabulary

sealed interface AddWordResult {
    data class Saved(
        val id: String,
    ) : AddWordResult

    /** Ya había una igual y no se ha guardado nada. */
    data class Duplicate(
        val existing: Word,
    ) : AddWordResult

    /** Qué le pasa a cada campo, o `null` si es válido. */
    data class Invalid(
        val term: FieldProblem?,
        val translation: FieldProblem?,
    ) : AddWordResult

    data object Unexpected : AddWordResult
}
