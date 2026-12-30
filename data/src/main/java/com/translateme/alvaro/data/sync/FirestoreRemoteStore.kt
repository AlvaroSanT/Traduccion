package com.translateme.alvaro.data.sync

import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QueryDocumentSnapshot
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.TransactionOptions
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.domain.common.ErrorReporter
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

internal class FirestoreRemoteStore
    @Inject
    constructor(
        private val firestore: FirebaseFirestore,
        private val errorReporter: ErrorReporter,
    ) : RemoteStore {
        override fun observeLanguages(
            userId: String,
            deviceId: String,
            after: Long?,
        ): Flow<RemoteChanges<RemoteLanguage>> = observe("users/$userId/languages", deviceId, after, ::remoteLanguage)

        override fun observeWords(
            userId: String,
            deviceId: String,
            after: Long?,
        ): Flow<RemoteChanges<RemoteWord>> = observe("users/$userId/words", deviceId, after, ::remoteWord)

        /** Usa el índice compuesto de `firestore.indexes.json`. */
        private fun <T : Any> observe(
            collection: String,
            deviceId: String,
            after: Long?,
            read: (String, Map<String, Any?>) -> T,
        ): Flow<RemoteChanges<T>> =
            callbackFlow {
                val registration =
                    firestore
                        .collection(collection)
                        .whereGreaterThan(SYNCED_AT, timestampOfMicros(after ?: 0))
                        .whereNotEqualTo("deviceId", deviceId)
                        .orderBy(SYNCED_AT)
                        // Con los metadatos se sabe también cuándo se ha terminado de recibir, aunque no cambie nada más.
                        .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                            if (snapshot != null) trySend(snapshot) else close(error?.toListenFailure())
                        }
                awaitClose { registration.remove() }
            }
                // Si se perdiera un aviso, sus cambios no volverían a llegar.
                .buffer(Channel.UNLIMITED)
                .map { snapshot -> snapshot.toRemoteChanges(read) }

        private fun <T : Any> QuerySnapshot.toRemoteChanges(read: (String, Map<String, Any?>) -> T) =
            RemoteChanges(
                changes =
                    documentChanges
                        // Que un documento salga de la consulta no es un borrado: es que lo ha escrito este dispositivo.
                        .filter { it.type != DocumentChange.Type.REMOVED && !it.document.metadata.hasPendingWrites() }
                        .mapNotNull { it.document.toRemoteChange(read) },
                isUpToDate = !metadata.isFromCache,
            )

        /** Si un documento no se entiende se informa y se omite, para que no impida recibir los demás. */
        private fun <T : Any> QueryDocumentSnapshot.toRemoteChange(read: (String, Map<String, Any?>) -> T): RemoteChange<T>? =
            try {
                RemoteChange(read(id, data), checkNotNull(getTimestamp(SYNCED_AT)).toMicros())
            } catch (error: RuntimeException) {
                errorReporter.report(error)
                null
            }

        /** Sin permiso o con una consulta que no se admite, volver a intentarlo no sirve. */
        private fun FirebaseFirestoreException.toListenFailure() = if (code in permanent) this else RemoteUnavailableException(this)

        override suspend fun uploadLanguages(
            userId: String,
            deviceId: String,
            languages: List<StudyLanguageEntity>,
        ) = write(languages.associate { "users/$userId/languages/${it.languageCode}" to it.toFirestore(deviceId) })

        override suspend fun uploadWords(
            userId: String,
            deviceId: String,
            words: List<WordUpload>,
        ) = write(words.associate { "users/$userId/words/${it.word.id}" to it.toFirestore(deviceId) })

        /**
         * Una transacción sin lecturas, y no un `WriteBatch`: el SDK guarda los lotes en una cola y los envía
         * aunque aquí ya no se esperen. Uno antiguo podría llegar antes que la versión siguiente de la palabra
         * y hacer que las reglas la rechazaran. Una transacción se envía en el momento o falla.
         */
        private suspend fun write(documents: Map<String, Map<String, Any?>>) {
            try {
                firestore
                    .runTransaction(singleAttempt) { transaction ->
                        documents.forEach { (path, fields) -> transaction.set(firestore.document(path), fields, SetOptions.merge()) }
                    }.await()
            } catch (error: FirebaseFirestoreException) {
                throw if (error.code in rejections) UploadRejectedException(error) else RemoteUnavailableException(error)
            }
        }

        private companion object {
            const val SYNCED_AT = "syncedAt"

            /** De reintentar se encarga WorkManager. */
            val singleAttempt = TransactionOptions.Builder().setMaxAttempts(1).build()

            /** No la dejan pasar las reglas, o no cabe en un documento. */
            val rejections = setOf(Code.PERMISSION_DENIED, Code.INVALID_ARGUMENT)

            val permanent = rejections + Code.FAILED_PRECONDITION
        }
    }
