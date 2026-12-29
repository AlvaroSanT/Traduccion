package com.translateme.alvaro.domain.game

import com.translateme.alvaro.domain.vocabulary.Word

data class Question(
    val number: Int,
    val word: Word,
    val options: List<String>,
    val correctIndex: Int,
    /** El id de su `ReviewLog`: nace con la pregunta para que guardar dos veces no duplique el repaso. */
    val reviewId: String,
)
