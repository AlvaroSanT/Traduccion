package com.translateme.alvaro.data.sync

import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.WordEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update

/**
 * Un Firestore que apunta cada petición y, como las reglas, rechaza una `baseRevision` que no es la vigente.
 * Lo que un dispositivo sube les llega a los demás que estén escuchando.
 */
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

    private val languageDocuments = MutableStateFlow(emptyMap<String, Stored<RemoteLanguage>>())
    private val wordDocuments = MutableStateFlow(emptyMap<String, Stored<RemoteWord>>())
    private var lastSyncedAt = 0L

    /** Desde dónde se ha empezado a escuchar las palabras, una vez por escucha. */
    val wordCursors = mutableListOf<Long?>()

    /** Los identificadores de las palabras entregadas, por dispositivo. */
    val deliveredWords = mutableMapOf<String, MutableList<String>>()

    /** Se llama al empezar a escuchar cada colección. */
    var beforeListening: suspend () -> Unit = {}

    /** Cuántas veces se ha leído sin escuchar. */
    var reads = 0

    /** Se llama en cada una de esas lecturas antes de contestar. */
    var beforeReading: suspend () -> Unit = {}

    /** Se llama con la respuesta ya leída y sin entregar. */
    var afterReading: suspend () -> Unit = {}

    /** Los tamaños de las páginas de palabras entregadas. */
    val pageSizes = mutableListOf<Int>()

    /** Si es `false`, lo que se entrega podría no ser todo lo que hay. */
    var isUpToDate = true

    private data class Stored<T>(
        val change: RemoteChange<T>,
        val deviceId: String,
    )

    fun saveLanguage(
        deviceId: String,
        language: RemoteLanguage,
    ) = languageDocuments.save(language.languageCode, deviceId, language)

    fun saveWord(
        deviceId: String,
        word: RemoteWord,
    ) {
        revisions[word.id] = word.revision
        wordDocuments.save(word.id, deviceId, word)
    }

    private fun <T> MutableStateFlow<Map<String, Stored<T>>>.save(
        id: String,
        deviceId: String,
        document: T,
    ) {
        val stored = Stored(RemoteChange(document, ++lastSyncedAt), deviceId)
        update { it + (id to stored) }
    }

    override fun observeLanguages(
        userId: String,
        deviceId: String,
        after: Long?,
    ): Flow<RemoteChanges<RemoteLanguage>> = observe(languageDocuments, deviceId, after)

    override fun observeWords(
        userId: String,
        deviceId: String,
        after: Long?,
    ): Flow<RemoteChanges<RemoteWord>> =
        flow {
            wordCursors += after
            observe(wordDocuments, deviceId, after).collect { snapshot ->
                deliveredWords.getOrPut(deviceId) { mutableListOf() } += snapshot.changes.map { it.document.id }
                emit(snapshot)
            }
        }

    /** La consulta de data-model §5.2. La primera respuesta llega aunque no haya nada. */
    private fun <T> observe(
        documents: MutableStateFlow<Map<String, Stored<T>>>,
        deviceId: String,
        after: Long?,
    ): Flow<RemoteChanges<T>> =
        flow {
            beforeListening()
            var last = after ?: 0
            documents.collect { stored ->
                val new = stored.values.filter { it.change.syncedAt > last && it.deviceId != deviceId }.map { it.change }
                last = maxOf(last, new.maxOfOrNull { it.syncedAt } ?: 0)
                emit(RemoteChanges(new.sortedBy { it.syncedAt }, isUpToDate))
            }
        }

    override suspend fun getLanguages(
        userId: String,
        deviceId: String,
        after: Long?,
    ): List<RemoteChange<RemoteLanguage>> = read { observe(languageDocuments, deviceId, after).first().changes }

    override suspend fun getWords(
        userId: String,
        deviceId: String,
        after: Long?,
    ): List<RemoteChange<RemoteWord>> = read { observe(wordDocuments, deviceId, after).first().changes }

    override suspend fun getWord(
        userId: String,
        id: String,
    ): RemoteWord? = read { wordDocuments.value[id]?.change?.document }

    override suspend fun getAllLanguages(userId: String): List<RemoteLanguage> =
        read { languageDocuments.value.values.map { it.change.document } }

    override suspend fun getLastWordSyncedAt(userId: String): Long? = read { wordDocuments.value.values.maxOfOrNull { it.change.syncedAt } }

    override suspend fun getVocabulary(
        userId: String,
        languageCode: String,
        page: String?,
        limit: Int,
    ): RemotePage =
        read {
            val words =
                wordDocuments.value.values
                    .map { it.change.document }
                    .filter { it.languageCode == languageCode && it.deletedAt == null && it.id > page.orEmpty() }
                    .sortedBy { it.id }
                    .take(limit)
            pageSizes += words.size
            RemotePage(words, next = words.lastOrNull()?.id?.takeIf { words.size == limit })
        }

    private suspend fun <T> read(answer: suspend () -> T): T {
        reads++
        beforeReading()
        return answer().also { afterReading() }
    }

    override suspend fun uploadLanguages(
        userId: String,
        deviceId: String,
        languages: List<StudyLanguageEntity>,
    ) {
        beforeAnswer()
        this.languages += languages
        languages.forEach { saveLanguage(deviceId, RemoteLanguage(it.languageCode, it.addedAt, it.updatedAt)) }
        afterSaving()
    }

    override suspend fun uploadWords(
        userId: String,
        deviceId: String,
        words: List<WordUpload>,
    ) {
        wordRequests += words
        beforeAnswer()
        if (words.any { !isAccepted(it) }) throw RequestRejectedException()
        words.forEach { saveWord(deviceId, it.mergedInto(wordDocuments.value[it.word.id]?.change?.document)) }
        afterSaving()
    }

    private fun isAccepted(upload: WordUpload): Boolean {
        val current = revisions[upload.word.id]
        return upload.word.remoteRevision == current || upload.revision == current
    }

    /** El documento que queda tras un `set` con `merge` y `arrayUnion`. */
    private fun WordUpload.mergedInto(saved: RemoteWord?): RemoteWord {
        val content = if (saved == null || word.isContentDirty) word.toRemote() else saved
        val savedReviews = if (word.deletedAt == null) saved?.reviews.orEmpty() else emptyList()
        val newReviews = reviews.map { it.copy(isSynced = true) }
        return content.copy(revision = revision, reviews = (savedReviews + newReviews).distinct())
    }

    private fun WordEntity.toRemote() =
        RemoteWord(id, languageCode, term, translation, partOfSpeech, createdAt, updatedAt, deletedAt, revision = "", reviews = emptyList())
}
