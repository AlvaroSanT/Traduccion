package com.translateme.alvaro.domain.language

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant

/** Guarda en memoria el idioma activo de cada usuario. [onSelect] se ejecuta antes de guardarlo. */
class FakeLanguageRepository : LanguageRepository {
    val active = MutableStateFlow(emptyMap<String, String>())
    val selections = mutableListOf<Selection>()
    var onSelect: suspend () -> Unit = {}

    data class Selection(
        val userId: String,
        val languageCode: String,
        val now: Instant,
    )

    override fun observeActiveLanguage(userId: String): Flow<String?> = active.map { it[userId] }

    override suspend fun selectLanguage(
        userId: String,
        languageCode: String,
        now: Instant,
    ) {
        selections += Selection(userId, languageCode, now)
        onSelect()
        active.update { it + (userId to languageCode) }
    }
}
