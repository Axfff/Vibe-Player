package com.iven.musicplayergo.game

import org.junit.Assert.*
import org.junit.Test

class ChallengeRunTest {
    private fun course() = RunnerExcerpt.fromAnalysis(3.0, listOf(1.0, 2.0), 4)!!

    @Test fun scoreCollisionsContinueOnlyOnceAndCompleteAtAudioEnd() {
        val game = ChallengeRun(course(), RuleSet.SCORE)
        game.advance(1000)
        game.advance(1000)
        assertEquals(1, game.result.collisions)
        assertEquals(0, game.result.score)
        game.advance(3000)
        assertEquals(2, game.result.collisions)
        assertTrue(game.completed)
        assertFalse(game.result.failed)
    }

    @Test fun hpStopsAtFirstCollisionAndBackwardClockIsIgnored() {
        val game = ChallengeRun(course(), RuleSet.HP)
        game.advance(999)
        game.advance(200)
        assertEquals(0, game.result.collisions)
        game.advance(1000)
        game.advance(3000)
        assertTrue(game.result.failed)
        assertEquals(1, game.result.collisions)
        assertFalse(game.completed)
    }

    @Test fun holdingJumpExtendsItsWindowAndReleaseStopsExtension() {
        val short = ChallengeRun(course(), RuleSet.SCORE)
        short.advance(400)
        assertTrue(short.jumpDown())
        short.jumpUp()
        short.advance(800)
        assertFalse(short.jumping)
        val long = ChallengeRun(course(), RuleSet.SCORE)
        long.advance(400)
        assertTrue(long.jumpDown())
        long.advance(800)
        assertTrue(long.jumping)
        long.jumpUp()
        long.advance(1101)
        assertFalse(long.jumping)
    }

    @Test fun correctInputMatchesTheObstacleAndCannotDoubleJump() {
        val excerpt = course()
        val game = ChallengeRun(excerpt, RuleSet.HP)
        game.advance(800)
        when (excerpt.obstacles.first().type) {
            ObstacleType.CACTUS -> {
                assertTrue(game.jumpDown())
                game.jumpUp()
                assertFalse(game.jumpDown())
            }
            ObstacleType.TUMBLEWEED -> game.guard()
        }
        game.advance(1000)
        assertEquals(1, game.result.avoided)
        assertFalse(game.result.failed)
    }
}
