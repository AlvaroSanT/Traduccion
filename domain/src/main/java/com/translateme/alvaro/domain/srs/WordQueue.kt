package com.translateme.alvaro.domain.srs

import com.translateme.alvaro.domain.vocabulary.Word
import java.time.Instant

/** Una palabra que puede salir en la partida. */
data class QueueCandidate(
    val word: Word,
    /** Su último acierto, cuente o no para el SRS. `null` si nunca se ha acertado. */
    val lastCorrectAt: Instant?,
)

/** El orden en que salen las palabras en una partida que empieza en [now]. */
fun buildWordQueue(
    candidates: List<QueueCandidate>,
    scheduler: Scheduler,
    config: SrsConfig,
    now: Instant,
): List<Word> = candidates.map { it.word }
