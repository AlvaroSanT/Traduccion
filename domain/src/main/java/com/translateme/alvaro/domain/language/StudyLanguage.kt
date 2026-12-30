package com.translateme.alvaro.domain.language

/** Un idioma que estudia el usuario. */
data class StudyLanguage(
    val code: String,
    /** Las palabras no borradas. */
    val wordCount: Int,
    val isActive: Boolean,
)
