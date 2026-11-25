package com.iven.musicplayergo.game

import org.junit.Assert.*
import org.junit.Test

class GameRulesTest {
    @Test fun judgmentWindowsAreSymmetricAndInclusive() {
        assertEquals(Judgment.PERFECT, judgeRhythmHit(45))
        assertEquals(Judgment.PERFECT, judgeRhythmHit(-45))
        assertEquals(Judgment.GREAT, judgeRhythmHit(46))
        assertEquals(Judgment.GREAT, judgeRhythmHit(-80))
        assertEquals(Judgment.GOOD, judgeRhythmHit(81))
        assertEquals(Judgment.GOOD, judgeRhythmHit(-130))
        assertEquals(Judgment.MISS, judgeRhythmHit(131))
    }

    @Test fun rhythmMissBreaksComboAndHpRuleFailsAtZero() {
        val state = RhythmScoreState(RuleSet.HP)
        state.record(Judgment.PERFECT)
        state.record(Judgment.GOOD)
        val afterMiss = state.record(Judgment.MISS)
        assertEquals(0, afterMiss.combo)
        assertEquals(2, afterMiss.maxCombo)
        assertEquals(90, afterMiss.hp)
        assertFalse(afterMiss.failed)
        repeat(9) { state.record(Judgment.MISS) }
        assertEquals(0, state.snapshot().hp)
        assertTrue(state.snapshot().failed)
    }

    @Test fun scoreRuleUsesWeightsComboAndAccuracy() {
        val state = RhythmScoreState(RuleSet.SCORE)
        val perfect = state.record(Judgment.PERFECT)
        val great = state.record(Judgment.GREAT)
        val miss = state.record(Judgment.MISS)
        assertEquals(1_826, great.score)
        assertEquals(1_826, miss.score)
        assertEquals(100, miss.hp)
        assertEquals(0, miss.combo)
        assertEquals(.6f, miss.weightedAccuracy, .0001f)
        assertEquals(1, miss.perfect)
        assertEquals(1, miss.great)
        assertEquals(1, miss.miss)
        assertTrue(perfect.score > 0)
    }

    @Test fun runnerScoreNeverDropsBelowZeroAndHpCollisionFails() {
        val score = RunnerScoreState(RuleSet.SCORE)
        assertEquals(0, score.collided().score)
        assertEquals(100, score.avoided().score)
        assertEquals(0, score.collided().score)
        assertEquals(100, score.snapshot().avoided)

        val hp = RunnerScoreState(RuleSet.HP)
        assertTrue(hp.collided().failed)
    }

    @Test fun runnerObstaclesAreStableAndBeatDriven() {
        val beats = listOf(0L, 500L, 1_000L, 1_500L)
        val first = createRunnerObstacles(beats, seed = 17)
        assertEquals(first, createRunnerObstacles(beats, seed = 17))
        assertEquals(beats, first.map { it.beatTimeMs })
        assertEquals(listOf(1_000L, 1_500L, 2_000L, 2_500L), first.map { it.impactTimeMs })
    }

    @Test fun runnerInputsAndDeflectionUseTheRightCollisionRules() {
        val tuning = GameTuning()
        val jump = RunnerActionWindow().jump(nowMs = 1_000, heldMs = 100, tuning)
        val guard = RunnerActionWindow().guard(nowMs = 1_000, tuning)
        assertTrue(isObstacleAvoided(ObstacleType.CACTUS, 1_100, jump))
        assertFalse(isObstacleAvoided(ObstacleType.TUMBLEWEED, 1_100, jump))
        assertTrue(isObstacleAvoided(ObstacleType.TUMBLEWEED, 1_100, guard))
        assertFalse(isObstacleAvoided(ObstacleType.CACTUS, 1_100, guard))

        val deflected = ObstacleCollisionState().deflect(1_100)
        assertFalse(deflected.participatesInCollision)
        assertEquals(1f, deflected.alpha(1_100), 0f)
        assertEquals(0f, deflected.alpha(1_100 + tuning.runnerDeflectFadeMs), 0f)
    }

    @Test fun moodSignalsAdjustOnlyConfigurableSimpleTuning() {
        assertEquals(GameplayTuning(.90f, .75f), gameplayTuningFor("calm"))
        assertEquals(GameplayTuning(1.10f, 1.10f), gameplayTuningFor("energetic"))
        assertEquals(GameplayTuning(1f, 1f), gameplayTuningFor(null))
    }
}
