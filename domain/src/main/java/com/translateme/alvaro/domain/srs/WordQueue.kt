package com.translateme.alvaro.domain.srs

import com.translateme.alvaro.domain.vocabulary.Word
import java.time.Duration
import java.time.Instant

/** Una palabra que puede salir en la partida. */
data class QueueCandidate(
    val word: Word,
    /** Su último acierto, cuente o no para el SRS. `null` si nunca se ha acertado. */
    val lastCorrectAt: Instant?,
)

/**
 * El orden en que salen las palabras en una partida que empieza en [now]: pendientes, nuevas,
 * relleno y, al final, el relleno ya acertado hoy, para no repetir siempre las mismas.
 */
fun buildWordQueue(
    candidates: List<QueueCandidate>,
    scheduler: Scheduler,
    config: SrsConfig,
    now: Instant,
): List<Word> {
    val (new, seen) = candidates.partition { it.word.srs.fsrsState == FsrsState.NEW }
    val (pending, filler) = seen.partition { it.word.srs.isPending(now) }
    val (correctToday, rest) =
        filler.partition { it.lastCorrectAt != null && Duration.between(it.lastCorrectAt, now) < config.sameDayWindow }
    return listOf(
        pending.sortedByThenId { it.word.srs.due },
        new.sortedByThenId { it.word.createdAt },
        rest.sortedByThenId { scheduler.retrievability(it.word.srs, now) },
        correctToday.sortedByThenId { it.lastCorrectAt },
    ).flatten().map { it.word }
}

private fun List<QueueCandidate>.sortedByThenId(key: (QueueCandidate) -> Comparable<*>?): List<QueueCandidate> =
    sortedWith(compareBy(key, { it.word.id }))
