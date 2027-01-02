package com.translateme.alvaro.data.sync

import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QueryDocumentSnapshot
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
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
        ): Flow<RemoteChanges<RemoteLanguage>> = observe(languages(userId), deviceId, after, ::remoteLanguage)

        override fun observeWords(
            userId: String,
            deviceId: String,
            after: Long?,
        ): Flow<RemoteChanges<RemoteWord>> = observe(words(userId), deviceId, after, ::remoteWord)

        override suspend fun getLanguages(
            userId: String,
            deviceId: String,
            after: Long?,
        ): List<RemoteChange<RemoteLanguage>> = get(languages(userId), deviceId, after, ::remoteLanguage)

        override suspend fun getWords(
            userId: String,
            deviceId: String,
            after: Long?,
        ): List<RemoteChange<RemoteWord>> = get(words(userId), deviceId, after, ::remoteWord)

        override suspend fun getWord(
            userId: String,
            id: String,
        ): RemoteWord? {
            val document = request(permanent) { firestore.document("${words(userId)}/$id").get(Source.SERVER).await() }
            return document.data?.let { fields -> readOrReport { remoteWord(id, fields) } }
        }

        override suspend fun getAllLanguages(userId: String): List<RemoteLanguage> =
            request(permanent) { firestore.collection(languages(userId)).get(Source.SERVER).await() }
                .mapNotNull { document -> readOrReport { remoteLanguage(document.id, document.data) } }

        override suspend fun getLastWordSyncedAt(userId: String): Long? {
            val last =
                firestore
                    .collection(words(userId))
                    .orderBy(SYNCED_AT, Query.Direction.DESCENDING)
                    .limit(1)
            return request(permanent) { last.get(Source.SERVER).await() }.firstOrNull()?.getTimestamp(SYNCED_AT)?.toMicros()
        }

        /** Por identificador: con las dos igualdades, basta con los índices simples. */
        override suspend fun getVocabulary(
            userId: String,
            languageCode: String,
            page: String?,
            limit: Int,
        ): RemotePage {
            val first =
                firestore
                    .collection(words(userId))
                    .whereEqualTo("languageCode", languageCode)
                    .whereEqualTo("deletedAt", null)
                    .orderBy(FieldPath.documentId())
                    .limit(limit.toLong())
            val query = if (page == null) first else first.startAfter(page)
            val documents = request(permanent) { query.get(Source.SERVER).await() }.documents
            return RemotePage(
                words = documents.mapNotNull { document -> readOrReport { remoteWord(document.id, checkNotNull(document.data)) } },
                // Cuentan también los que no se entienden: si no, parecería la última.
                next = documents.lastOrNull()?.id?.takeIf { documents.size == limit },
            )
        }

        private fun languages(userId: String) = "users/$userId/languages"

        private fun words(userId: String) = "users/$userId/words"

        /** Lo que han guardado otros dispositivos. Usa el índice compuesto de `firestore.indexes.json`. */
        private fun changes(
            collection: String,
            deviceId: String,
            after: Long?,
        ): Query =
            firestore
                .collection(collection)
                .whereGreaterThan(SYNCED_AT, timestampOfMicros(after ?: 0))
                .whereNotEqualTo("deviceId", deviceId)
                .orderBy(SYNCED_AT)

        /** Sin `Source.SERVER`, sin red respondería con la caché vacía. */
        private suspend fun <T : Any> get(
            collection: String,
            deviceId: String,
            after: Long?,
            read: (String, Map<String, Any?>) -> T,
        ): List<RemoteChange<T>> =
            request(permanent) { changes(collection, deviceId, after).get(Source.SERVER).await() }.toRemoteChanges(read).changes

        private fun <T : Any> observe(
            collection: String,
            deviceId: String,
            after: Long?,
            read: (String, Map<String, Any?>) -> T,
        ): Flow<RemoteChanges<T>> =
            callbackFlow {
                val registration =
                    changes(collection, deviceId, after)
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

        private fun <T : Any> QueryDocumentSnapshot.toRemoteChange(read: (String, Map<String, Any?>) -> T): RemoteChange<T>? =
            readOrReport { RemoteChange(read(id, data), checkNotNull(getTimestamp(SYNCED_AT)).toMicros()) }

        /** Si un documento no se entiende se informa y se omite, para que no impida recibir los demás. */
        private fun <T : Any> readOrReport(read: () -> T): T? =
            try {
                read()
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
        ) = write(languages.associate { "${languages(userId)}/${it.languageCode}" to it.toFirestore(deviceId) })

        override suspend fun uploadWords(
            userId: String,
            deviceId: String,
            words: List<WordUpload>,
        ) = write(words.associate { "${words(userId)}/${it.word.id}" to it.toFirestore(deviceId) })

        /**
         * Una transacción sin lecturas, y no un `WriteBatch`: el SDK guarda los lotes en una cola y los envía
         * aunque aquí ya no se esperen. Uno antiguo podría llegar antes que la versión siguiente de la palabra
         * y hacer que las reglas la rechazaran. Una transacción se envía en el momento o falla.
         */
        private suspend fun write(documents: Map<String, Map<String, Any?>>) {
            request(rejections) {
                firestore
                    .runTransaction(singleAttempt) { transaction ->
                        documents.forEach { (path, fields) -> transaction.set(firestore.document(path), fields, SetOptions.merge()) }
                    }.await()
            }
        }

        private suspend fun <T> request(
            rejections: Set<Code>,
            send: suspend () -> T,
        ): T =
            try {
                send()
            } catch (error: FirebaseFirestoreException) {
                throw if (error.code in rejections) RequestRejectedException(error) else RemoteUnavailableException(error)
            }

        private companion object {
            const val SYNCED_AT = "syncedAt"

            /** De reintentar se encarga WorkManager. */
            val singleAttempt = TransactionOptions.Builder().setMaxAttempts(1).build()

            /** No la dejan pasar las reglas, o no cabe en un documento. */
            val rejections = setOf(Code.PERMISSION_DENIED, Code.INVALID_ARGUMENT)

            /** En una consulta, además, puede faltar el índice. */
            val permanent = rejections + Code.FAILED_PRECONDITION
        }
    }
