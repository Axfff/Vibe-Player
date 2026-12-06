package com.iven.musicplayergo.game

import org.junit.Assert.*
import org.junit.Test

class RunnerExcerptTest {
    @Test fun invalidOrUnusableAnalysisDoesNotProduceASyntheticCourse() {
        assertNull(RunnerExcerpt.fromAnalysis(Double.NaN, listOf(2.0), 1))
        assertNull(RunnerExcerpt.fromAnalysis(30.0, listOf(Double.NaN, -1.0, 0.2, 30.0), 1))
    }

    @Test fun impactsUseRealBeatsWithinTheFirstThirtySeconds() {
        val excerpt = RunnerExcerpt.fromAnalysis(40.0, listOf(2.0, 1.0, 2.0, 29.9, 30.0, 35.0), 7)!!
        assertEquals(30000L, excerpt.durationMs)
        assertEquals(listOf(1000L, 2000L, 29900L), excerpt.obstacles.map { it.impactTimeMs })
        assertEquals(listOf(0L, 1000L, 28900L), excerpt.obstacles.map { it.beatTimeMs })
    }

    @Test fun denseBeatsAreThinnedWithoutInventingNewTimes() {
        val excerpt = RunnerExcerpt.fromAnalysis(4.0, listOf(1.0, 1.3, 1.8, 2.1, 2.7), 1)!!
        assertEquals(listOf(1000L, 1800L, 2700L), excerpt.obstacles.map { it.impactTimeMs })
    }

    @Test fun shortTracksFinishAtTheirAnalyzedDuration() {
        val excerpt = RunnerExcerpt.fromAnalysis(3.0, listOf(1.0, 2.5, 3.0), 1)!!
        assertEquals(3000L, excerpt.durationMs)
        assertEquals(listOf(1000L, 2500L), excerpt.obstacles.map { it.impactTimeMs })
    }
}
