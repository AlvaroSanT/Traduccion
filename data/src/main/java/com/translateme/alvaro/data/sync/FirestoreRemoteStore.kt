package com.translateme.alvaro.data.sync

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreException.Code
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.TransactionOptions
import com.translateme.alvaro.data.local.StudyLanguageEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

internal class FirestoreRemoteStore
    @Inject
    constructor(
        private val firestore: FirebaseFirestore,
    ) : RemoteStore {
        override fun observeLanguages(
            userId: String,
            deviceId: String,
            after: Long?,
        ): Flow<RemoteChanges<RemoteLanguage>> = TODO()

        override fun observeWords(
            userId: String,
            deviceId: String,
            after: Long?,
        ): Flow<RemoteChanges<RemoteWord>> = TODO()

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
            /** De reintentar se encarga WorkManager. */
            val singleAttempt = TransactionOptions.Builder().setMaxAttempts(1).build()

            /** No la dejan pasar las reglas, o no cabe en un documento. */
            val rejections = setOf(Code.PERMISSION_DENIED, Code.INVALID_ARGUMENT)
        }
    }
