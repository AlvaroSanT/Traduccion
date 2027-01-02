package com.translateme.alvaro.domain.language

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant

/** Guarda en memoria los idiomas de cada usuario y cuál es el activo. [onSelect] se ejecuta antes de guardarlo. */
class FakeLanguageRepository : LanguageRepository {
    val active = MutableStateFlow(emptyMap<String, String>())

    /** Las palabras de cada idioma de estudio, por usuario. No salen del repositorio de palabras: las pone el test. */
    val wordCounts = MutableStateFlow(emptyMap<String, Map<String, Int>>())
    val selections = mutableListOf<Selection>()
    var onSelect: suspend () -> Unit = {}

    data class Selection(
        val userId: String,
        val languageCode: String,
        val now: Instant,
    )

    override fun observeActiveLanguage(userId: String): Flow<String?> = active.map { it[userId] }

    override fun observeStudyLanguages(userId: String): Flow<List<StudyLanguage>> =
        combine(wordCounts, observeActiveLanguage(userId)) { counts, active ->
            counts[userId].orEmpty().map { (code, count) -> StudyLanguage(code, count, isActive = code == active) }
        }

    override suspend fun setActiveLanguage(
        userId: String,
        languageCode: String,
    ) = active.update { it + (userId to languageCode) }

    override suspend fun selectLanguage(
        userId: String,
        languageCode: String,
        now: Instant,
    ) {
        selections += Selection(userId, languageCode, now)
        onSelect()
        wordCounts.update { it + (userId to (mapOf(languageCode to 0) + it[userId].orEmpty())) }
        active.update { it + (userId to languageCode) }
    }
}
