package com.translateme.alvaro.domain.vocabulary

/** El orden de la lista de palabras. */
enum class WordSort { RECENT, ALPHABETICAL, NEXT_REVIEW, MOST_FAILED }

/** Si empatan, siempre quedan igual: por su `id`. */
internal fun WordSort.comparator(): Comparator<Word> =
    when (this) {
        WordSort.RECENT -> compareByDescending { it.createdAt }
        WordSort.ALPHABETICAL -> compareBy { it.searchTerm }
        WordSort.NEXT_REVIEW -> compareBy { it.srs.due }
        WordSort.MOST_FAILED -> compareByDescending<Word> { it.srs.lapses }.thenBy { it.srs.due }
    }.thenBy { it.id }
