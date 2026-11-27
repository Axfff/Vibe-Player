package com.iven.musicplayergo.raptor

import org.junit.Assert.*
import org.junit.Test

class RaptorBeatCourseTest {
    private fun periodic(bpm: Int, duration: Double): RaptorBeatCourse {
        val beats = generateSequence(0.11) { it + 60.0 / bpm }.takeWhile { it < duration }.toList()
        return requireNotNull(RaptorBeatCourse.from(duration, beats))
    }

    @Test fun slowAndFastTracksUseDifferentPlayableBeatSubsets() {
        val slow = periodic(86, 30.0)
        val fast = periodic(145, 30.0)
        for ((course, bpm) in listOf(slow to 86, fast to 145)) {
            val first = course.nextArrival(RaptorBeatCourse.OPENING_SECONDS)
            val second = course.nextArrival(first + RaptorBeatCourse.MIN_GAP_SECONDS)
            assertTrue(first >= 2.0)
            assertEquals(2 * 60.0 / bpm, second - first, 0.00001)
        }
        assertNotEquals(slow.nextArrival(2.0), fast.nextArrival(2.0), 0.001)
    }

    @Test fun emptyOrInvalidBeatMapsKeepTheOriginalPlayableCourse() {
        for (duration in listOf(0.0, Double.NaN, 4.0)) {
            assertNull(RaptorBeatCourse.from(duration, listOf(-1.0, Double.NaN, 4.0)))
        }
        val run = RaptorRun().apply {
            reset(RaptorBeatCourse.from(30.0, emptyList()))
            phase = RaptorPhase.RUNNING
        }
        run.stepToPlayback(1.5)
        assertEquals(0f, run.time, 0f)
        run.step(1f / 30)
        assertTrue(run.travel > 0)
    }

    @Test fun clipBoundaryPreservesMinimumGapAcrossUnsortedDuplicateBeats() {
        val course = RaptorBeatCourse.from(3.0, listOf(2.85, 0.15, 0.96, 0.96, 2.2))!!
        assertEquals(2.2, course.nextArrival(2.0), 0.0001)
        assertEquals(3.96, course.nextArrival(2.85 + 0.8), 0.0001)
    }

    @Test fun collisionOnDelayedFramesAndRetryUseTheNewTracksOwnOpening() {
        val run = RaptorRun()
        val first = periodic(86, 30.0)
        run.reset(first)
        assertEquals("cactus", run.obstacles.first().kind)
        val opening = run.obstacles.first().x
        run.phase = RaptorPhase.RUNNING
        run.stepToPlayback(8.0)
        assertEquals(RaptorPhase.OVER, run.phase)
        assertTrue(run.time < first.nextArrival(2.0))
        run.reset(first)
        assertEquals(opening, run.obstacles.first().x, 0f)
        run.reset(periodic(145, 30.0))
        assertNotEquals(opening, run.obstacles.first().x, 0.1f)
    }

    @Test fun jumpClearsBeatCenteredObstaclesAcrossLoopsPausesAndSpeedRamp() {
        for (bpm in listOf(86, 145)) {
            val duration = 5.0
            val run = RaptorRun().apply { reset(periodic(bpm, duration)); phase = RaptorPhase.RUNNING }
            val seen = mutableSetOf<RaptorObstacle>()
            var clears = 0
            for (frame in 1..3600) {
                val time = frame / 60.0
                val obstacle = run.obstacles.firstOrNull { it.arrivalSeconds >= run.time && it !in seen }
                if (obstacle != null && obstacle.arrivalSeconds - run.time <= 0.37 && run.jump()) seen.add(obstacle)
                run.stepToPlayback(time % duration)
                assertEquals(RaptorPhase.RUNNING, run.phase)
                for (item in run.obstacles) {
                    if (time >= item.arrivalSeconds && time - item.arrivalSeconds < 1.0 / 60.0) {
                        val center = item.x + item.w / 2f
                        assertEquals(run.player.x + run.player.w / 2f, center, 4f)
                        clears++
                    }
                }
                if (frame == 90) {
                    val x = run.obstacles.first().x
                    run.phase = RaptorPhase.PAUSED
                    run.stepToPlayback(3.0)
                    run.phase = RaptorPhase.RUNNING
                    run.stepToPlayback(time - 0.01)
                    run.stepToPlayback(time)
                    assertEquals(x, run.obstacles.first().x, 0f)
                }
            }
            assertEquals(60f, run.time, 0.0001f)
            assertTrue(clears > 30)
        }
    }
}
