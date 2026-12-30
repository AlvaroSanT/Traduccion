package com.translateme.alvaro.data.sync

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.translateme.alvaro.data.local.ReviewLogEntity
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.WordEntity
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
): RemoteLanguage = TODO()

/** Los campos de `words/{id}`. Falla si no tienen la forma esperada. */
internal fun remoteWord(
    id: String,
    fields: Map<String, Any?>,
): RemoteWord = TODO()

internal fun Timestamp.toMicros(): Long = TODO()

internal fun timestampOfMicros(micros: Long): Timestamp = TODO()
