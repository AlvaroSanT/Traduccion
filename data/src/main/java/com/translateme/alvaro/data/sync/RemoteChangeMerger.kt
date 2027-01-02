package com.translateme.alvaro.data.sync

import com.translateme.alvaro.data.local.AppDatabase
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.WordEntity
import com.translateme.alvaro.data.vocabulary.toDomain
import com.translateme.alvaro.data.vocabulary.toNewEntity
import com.translateme.alvaro.data.vocabulary.toTombstone
import com.translateme.alvaro.data.vocabulary.withContent
import com.translateme.alvaro.data.vocabulary.withSrs
import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.language.translationLanguage
import com.translateme.alvaro.domain.srs.Scheduler
import com.translateme.alvaro.domain.srs.replay
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.newWord
import java.time.Instant
import java.util.Locale
import javax.inject.Inject

/**
 * Combina en Room lo que llega de Firestore con lo que hay en el dispositivo (data-model §6). Cada función
 * devuelve si ha quedado algo que Firestore no tiene. Hay que llamarlas dentro de una transacción.
 */
internal class RemoteChangeMerger
    @Inject
    constructor(
        private val database: AppDatabase,
        private val scheduler: Scheduler,
        private val deviceLocale: DeviceLocale,
        private val idGenerator: IdGenerator,
    ) {
        /** Quedan la elección más reciente y el alta más antigua. [isDownloaded] es para un idioma que aquí no estaba. */
        suspend fun merge(
            userId: String,
            remote: RemoteLanguage,
            isDownloaded: Boolean = true,
        ): Boolean {
            val dao = database.studyLanguageDao()
            val local = dao.get(userId, remote.languageCode)
            if (local == null) {
                dao.insert(downloadedLanguage(userId, remote).copy(isDownloaded = isDownloaded))
                return false
            }
            val addedAt = minOf(local.addedAt, remote.addedAt)
            val updatedAt = maxOf(local.updatedAt, remote.updatedAt)
            val isDirty = addedAt != remote.addedAt || updatedAt != remote.updatedAt
            dao.update(local.copy(addedAt = addedAt, updatedAt = updatedAt, isDirty = isDirty))
            return isDirty
        }

        suspend fun merge(
            userId: String,
            remote: RemoteWord,
        ): Boolean {
            val local = database.wordDao().getStored(userId, remote.id)
            return when {
                // Ya se había recibido.
                local?.remoteRevision == remote.revision -> {
                    false
                }

                remote.deletedAt != null -> {
                    local?.let { delete(it, remote, remote.deletedAt) }
                    false
                }

                local == null -> {
                    insert(userId, remote)
                    false
                }

                local.deletedAt != null -> {
                    // Gana el borrado de aquí.
                    database.wordDao().update(local.copy(remoteRevision = remote.revision, pendingRevision = idGenerator.newId()))
                    true
                }

                else -> {
                    combine(local, remote)
                }
            }
        }

        private suspend fun delete(
            local: WordEntity,
            remote: RemoteWord,
            deletedAt: Long,
        ) {
            database.reviewLogDao().deleteOfWord(local.id)
            database.wordDao().update(local.toTombstone(deletedAt, pendingRevision = null).upToDateWith(remote))
        }

        private suspend fun insert(
            userId: String,
            remote: RemoteWord,
        ) {
            // El documento de su idioma puede llegar después que ella.
            database.studyLanguageDao().insertIfMissing(
                downloadedLanguage(userId, RemoteLanguage(remote.languageCode, remote.createdAt, remote.updatedAt)),
            )
            val word = remote.toDomain()
            val entity = word.toNewEntity(userId, pendingRevision = null).upToDateWith(remote)
            database.wordDao().insert(entity)
            database.reviewLogDao().insertMissing(remote.reviews)
            database.wordDao().update(entity.withSrsOfItsReviews())
        }

        /** Gana el contenido más reciente y, si empatan, el de Firestore. Los repasos se unen. */
        private suspend fun combine(
            local: WordEntity,
            remote: RemoteWord,
        ): Boolean {
            val reviewDao = database.reviewLogDao()
            reviewDao.insertMissing(remote.reviews)
            reviewDao.markSynced(remote.reviews.map { it.id })
            val isLocalNewer = local.updatedAt > remote.updatedAt
            val hasNewReviews = reviewDao.getUnsynced(listOf(local.id)).isNotEmpty()
            val needsUpload = isLocalNewer || hasNewReviews
            val content = if (isLocalNewer) local else local.withContent(remote.toDomain())
            database.wordDao().update(
                content
                    .withSrsOfItsReviews()
                    .copy(
                        isContentDirty = isLocalNewer,
                        remoteRevision = remote.revision,
                        pendingRevision = if (needsUpload) idGenerator.newId() else null,
                    ),
            )
            return needsUpload
        }

        private suspend fun WordEntity.withSrsOfItsReviews(): WordEntity {
            val reviews = database.reviewLogDao().getStored(id).map { it.toDomain() }
            return withSrs(scheduler.replay(Instant.ofEpochMilli(createdAt), reviews))
        }

        private fun WordEntity.upToDateWith(remote: RemoteWord) =
            copy(updatedAt = remote.updatedAt, isContentDirty = false, remoteRevision = remote.revision, pendingRevision = null)

        private fun RemoteWord.toDomain(): Word =
            newWord(
                id = id,
                languageCode = languageCode,
                term = term,
                translation = translation,
                partOfSpeech = partOfSpeech,
                translationLocale = Locale.forLanguageTag(translationLanguage(deviceLocale.get())),
                now = Instant.ofEpochMilli(createdAt),
            ).copy(updatedAt = Instant.ofEpochMilli(updatedAt))

        /** Todo su vocabulario llega por la misma escucha, así que se puede elegir ya. */
        private fun downloadedLanguage(
            userId: String,
            remote: RemoteLanguage,
        ) = StudyLanguageEntity(
            userId = userId,
            languageCode = remote.languageCode,
            addedAt = remote.addedAt,
            updatedAt = remote.updatedAt,
            isDirty = false,
            isDownloaded = true,
        )
    }
