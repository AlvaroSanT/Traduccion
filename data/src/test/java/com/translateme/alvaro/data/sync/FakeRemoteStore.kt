package com.translateme.alvaro.data.sync

import com.translateme.alvaro.data.local.StudyLanguageEntity

/** Un Firestore que apunta cada petición y, como las reglas, rechaza una `baseRevision` que no es la vigente. */
internal class FakeRemoteStore : RemoteStore {
    val languages = mutableListOf<StudyLanguageEntity>()

    /** Los lotes de palabras que han llegado, también los rechazados. */
    val wordRequests = mutableListOf<List<WordUpload>>()

    /** La revisión vigente de cada palabra. */
    val revisions = mutableMapOf<String, String>()

    /** Se llama en cada petición antes de contestar. */
    var beforeAnswer: suspend () -> Unit = {}

    /** Se llama con lo ya guardado y la respuesta sin entregar. */
    var afterSaving: suspend () -> Unit = {}

    override suspend fun uploadLanguages(
        userId: String,
        deviceId: String,
        languages: List<StudyLanguageEntity>,
    ) {
        beforeAnswer()
        this.languages += languages
        afterSaving()
    }

    override suspend fun uploadWords(
        userId: String,
        deviceId: String,
        words: List<WordUpload>,
    ) {
        wordRequests += words
        beforeAnswer()
        if (words.any { !isAccepted(it) }) throw UploadRejectedException()
        words.forEach { revisions[it.word.id] = it.revision }
        afterSaving()
    }

    private fun isAccepted(upload: WordUpload): Boolean {
        val current = revisions[upload.word.id]
        return upload.word.remoteRevision == current || upload.revision == current
    }
}
