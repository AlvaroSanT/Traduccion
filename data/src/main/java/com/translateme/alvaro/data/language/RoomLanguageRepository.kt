package com.translateme.alvaro.data.language

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.translateme.alvaro.data.local.StudyLanguageDao
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.domain.language.LanguageRepository
import com.translateme.alvaro.domain.language.StudyLanguage
import com.translateme.alvaro.domain.sync.UploadScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject

private val activeUserKey = stringPreferencesKey("active_language_user")
private val activeLanguageKey = stringPreferencesKey("active_language")

/** Los idiomas de estudio están en Room. Cuál es el activo, en DataStore junto a su usuario. */
internal class RoomLanguageRepository
    @Inject
    constructor(
        private val studyLanguageDao: StudyLanguageDao,
        private val preferences: DataStore<Preferences>,
        private val uploads: UploadScheduler,
    ) : LanguageRepository {
        @OptIn(ExperimentalCoroutinesApi::class)
        override fun observeActiveLanguage(userId: String): Flow<String?> =
            preferences.data
                .map { saved -> saved[activeLanguageKey].takeIf { saved[activeUserKey] == userId } }
                .distinctUntilChanged()
                .flatMapLatest { code -> if (code == null) flowOf(null) else observeDownloaded(userId, code) }
                .distinctUntilChanged()

        private fun observeDownloaded(
            userId: String,
            languageCode: String,
        ): Flow<String?> = studyLanguageDao.observe(userId, languageCode).map { row -> row?.languageCode?.takeIf { row.isDownloaded } }

        override fun observeStudyLanguages(userId: String): Flow<List<StudyLanguage>> =
            combine(studyLanguageDao.observeWordCounts(userId), observeActiveLanguage(userId)) { languages, active ->
                languages.map { StudyLanguage(it.languageCode, it.wordCount, isActive = it.languageCode == active) }
            }

        override suspend fun selectLanguage(
            userId: String,
            languageCode: String,
            now: Instant,
        ) {
            val millis = now.toEpochMilli()
            // Primero Room: si el proceso muere a mitad, no queda como activo un idioma que no existe.
            studyLanguageDao.insertIfMissing(
                StudyLanguageEntity(userId, languageCode, addedAt = millis, updatedAt = millis, isDirty = true, isDownloaded = true),
            )
            studyLanguageDao.markSelected(userId, languageCode, millis)
            setActiveLanguage(userId, languageCode)
            uploads.schedule(userId)
        }

        override suspend fun setActiveLanguage(
            userId: String,
            languageCode: String,
        ) {
            preferences.edit {
                it[activeUserKey] = userId
                it[activeLanguageKey] = languageCode
            }
        }
    }
