package com.translateme.alvaro.data.sync

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.translateme.alvaro.data.local.ReviewLogEntity
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.WordEntity
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import java.time.Instant

// Los campos de cada documento (data-model §3). Se escriben con `merge`: los que no van se quedan como estaban.

internal fun StudyLanguageEntity.toFirestore(deviceId: String): Map<String, Any?> =
    mapOf(
        "addedAt" to timestamp(addedAt),
        "updatedAt" to timestamp(updatedAt),
        "syncedAt" to FieldValue.serverTimestamp(),
        "deviceId" to deviceId,
    )

internal fun WordUpload.toFirestore(deviceId: String): Map<String, Any?> =
    buildMap {
        if (word.isContentDirty) putAll(word.content())
        reviewsField()?.let { put("reviews", it) }
        put("syncedAt", FieldValue.serverTimestamp())
        put("deviceId", deviceId)
        put("revision", revision)
        put("baseRevision", word.remoteRevision)
    }

private fun WordEntity.content(): Map<String, Any?> =
    mapOf(
        "languageCode" to languageCode,
        "term" to term,
        "translation" to translation,
        "partOfSpeech" to partOfSpeech?.name,
        "createdAt" to timestamp(createdAt),
        "updatedAt" to timestamp(updatedAt),
        "deletedAt" to deletedAt?.let(::timestamp),
    )

/** `null` si no hay que tocar los que tenga el documento. */
private fun WordUpload.reviewsField(): Any? =
    when {
        word.deletedAt != null -> emptyList<Any>()

        reviews.isNotEmpty() -> FieldValue.arrayUnion(*reviews.map { it.toFirestore() }.toTypedArray())

        // Las reglas exigen el campo desde que se crea.
        word.remoteRevision == null -> emptyList<Any>()

        else -> null
    }

internal fun ReviewLogEntity.toFirestore(): Map<String, Any> =
    mapOf(
        "id" to id,
        "rating" to rating.name,
        "at" to timestamp(reviewedAt),
        "mode" to gameMode.name,
    )

private fun timestamp(millis: Long) = Timestamp(Instant.ofEpochMilli(millis))

/** Los campos de `languages/{languageCode}`. Falla si no tienen la forma esperada. */
internal fun remoteLanguage(
    languageCode: String,
    fields: Map<String, Any?>,
) = RemoteLanguage(
    languageCode = languageCode,
    addedAt = fields.millis("addedAt"),
    updatedAt = fields.millis("updatedAt"),
)

/** Los campos de `words/{id}`. Falla si no tienen la forma esperada. */
internal fun remoteWord(
    id: String,
    fields: Map<String, Any?>,
) = RemoteWord(
    id = id,
    languageCode = fields.text("languageCode"),
    term = fields.text("term"),
    translation = fields.text("translation"),
    partOfSpeech = fields["partOfSpeech"]?.let { PartOfSpeech.valueOf(it as String) },
    createdAt = fields.millis("createdAt"),
    updatedAt = fields.millis("updatedAt"),
    deletedAt = fields["deletedAt"]?.let { (it as Timestamp).toMillis() },
    revision = fields.text("revision"),
    reviews = (fields["reviews"] as List<*>).map { remoteReview(id, it as Map<*, *>) },
)

private fun remoteReview(
    wordId: String,
    fields: Map<*, *>,
) = ReviewLogEntity(
    id = fields.text("id"),
    wordId = wordId,
    rating = Rating.valueOf(fields.text("rating")),
    reviewedAt = fields.millis("at"),
    gameMode = GameMode.valueOf(fields.text("mode")),
    isSynced = true,
)

private fun Map<*, *>.text(name: String) = get(name) as String

private fun Map<*, *>.millis(name: String) = (get(name) as Timestamp).toMillis()

private fun Timestamp.toMillis() = toInstant().toEpochMilli()

internal fun Timestamp.toMicros(): Long = seconds * MICROS_PER_SECOND + nanoseconds / NANOS_PER_MICRO

internal fun timestampOfMicros(micros: Long) = Timestamp(micros / MICROS_PER_SECOND, (micros % MICROS_PER_SECOND).toInt() * NANOS_PER_MICRO)

private const val MICROS_PER_SECOND = 1_000_000L
private const val NANOS_PER_MICRO = 1_000
