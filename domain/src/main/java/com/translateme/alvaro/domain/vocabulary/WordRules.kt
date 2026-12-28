package com.translateme.alvaro.domain.vocabulary

enum class FieldProblem { EMPTY, TOO_LONG }

/** Lo que tiene que cumplir un término o una traducción para poder guardarse. */
object WordRules {
    const val MAX_LENGTH = 30

    /** Devuelve el problema de [text], o `null` si es válido. No cuenta los espacios de los extremos. */
    fun validate(text: String): FieldProblem? = TODO()
}
