package com.translateme.alvaro.domain.srs

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class MasteryLevelTest {
    private fun level(
        fsrsState: FsrsState,
        stability: Double,
        config: SrsConfig = SrsConfig(),
    ) = SrsState.new(Instant.EPOCH).copy(fsrsState = fsrsState, stability = stability).masteryLevel(config)

    @Test
    fun `una palabra sin repasos es Nueva`() {
        assertEquals(MasteryLevel.NEW, SrsState.new(Instant.EPOCH).masteryLevel(SrsConfig()))
    }

    @Test
    fun `en LEARNING o en RELEARNING es Aprendiendo, sea cual sea la estabilidad`() {
        for (state in listOf(FsrsState.LEARNING, FsrsState.RELEARNING)) {
            assertEquals(MasteryLevel.LEARNING, level(state, stability = 0.5))
            assertEquals(MasteryLevel.LEARNING, level(state, stability = 21.0))
        }
    }

    @Test
    fun `S12 en REVIEW con 20,9 días es En repaso y con 21 es Dominada`() {
        assertEquals(MasteryLevel.REVIEW, level(FsrsState.REVIEW, stability = 20.9))
        assertEquals(MasteryLevel.MASTERED, level(FsrsState.REVIEW, stability = 21.0))
        assertEquals(MasteryLevel.MASTERED, level(FsrsState.REVIEW, stability = 28.7656))
    }

    @Test
    fun `el umbral de Dominada sale de la configuración`() {
        val config = SrsConfig(masteredStabilityDays = 30.0)
        assertEquals(MasteryLevel.REVIEW, level(FsrsState.REVIEW, stability = 25.0, config = config))
        assertEquals(MasteryLevel.MASTERED, level(FsrsState.REVIEW, stability = 30.0, config = config))
    }
}
