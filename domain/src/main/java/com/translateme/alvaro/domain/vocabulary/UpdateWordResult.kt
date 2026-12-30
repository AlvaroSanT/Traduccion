package com.translateme.alvaro.domain.vocabulary

sealed interface UpdateWordResult {
    data object Saved : UpdateWordResult

    /** Otra palabra ya es igual y no se ha guardado nada. */
    data class Duplicate(
        val existing: Word,
    ) : UpdateWordResult

    /** Qué le pasa a cada campo, o `null` si es válido. */
    data class Invalid(
        val term: FieldProblem?,
        val translation: FieldProblem?,
    ) : UpdateWordResult

    /** Ya no está: se ha borrado en otro dispositivo. */
    data object NotFound : UpdateWordResult

    data object Unexpected : UpdateWordResult
}
