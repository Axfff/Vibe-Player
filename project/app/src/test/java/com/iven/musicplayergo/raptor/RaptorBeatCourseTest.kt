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

    @Test fun missingAndSparseBeatsStillProducePlayableObstacles() {
        assertNull(RaptorBeatCourse.from(0.0, emptyList()))
        assertNull(RaptorBeatCourse.from(Double.NaN, emptyList()))
        val empty = requireNotNull(RaptorBeatCourse.from(30.0, emptyList()))
        assertEquals(2.4, empty.nextArrival(2.0), 0.00001)
        assertEquals(3.6, empty.nextArrival(2.4 + RaptorBeatCourse.MIN_GAP_SECONDS), 0.00001)
        val sparse = requireNotNull(RaptorBeatCourse.from(10.0, listOf(2.1, 7.0)))
        assertEquals(2.1, sparse.nextArrival(2.0), 0.00001)
        assertEquals(3.3, sparse.nextArrival(2.9), 0.00001)
        assertEquals(7.0, sparse.nextArrival(6.0), 0.00001)
        assertEquals(Double.POSITIVE_INFINITY, sparse.nextArrival(9.8), 0.0)
        val run = RaptorRun().apply { reset(empty); phase = RaptorPhase.RUNNING }
        assertTrue(run.obstacles.isNotEmpty())
        run.stepToPlayback(1.0)
        assertTrue(run.travel > 0)
    }

    @Test fun fillingLongGapsNeverDisplacesTheNextPlayableDetectedBeat() {
        for (beat in listOf(3.19, 3.2, 3.20001, 4.401, 7.0)) {
            val course = RaptorBeatCourse.from(10.0, listOf(beat))!!
            var arrival = course.nextArrival(2.0)
            var previous = 1.2
            while (arrival < beat) {
                assertTrue(arrival - previous >= RaptorBeatCourse.MIN_GAP_SECONDS - 0.000001)
                previous = arrival
                arrival = course.nextArrival(arrival + RaptorBeatCourse.MIN_GAP_SECONDS)
            }
            assertEquals("Measured crossing must survive the preceding fallback", beat, arrival, 0.000001)
        }
    }

    @Test fun beatlessCourseFreezesOnPauseReanchorsSeekAndStopsAtSongEnd() {
        val course = RaptorBeatCourse.from(30.0, emptyList())!!
        val run = RaptorRun().apply { reset(course); phase = RaptorPhase.RUNNING }
        val opening = run.obstacles.first().x
        run.stepToPlayback(1.0)
        val x = run.obstacles.first().x
        val score = run.score
        run.phase = RaptorPhase.PAUSED
        run.stepToPlayback(1.5)
        assertEquals(x, run.obstacles.first().x, 0f)
        run.phase = RaptorPhase.RUNNING
        run.stepToPlayback(20.0)
        assertEquals(score, run.score)
        assertEquals(0, run.clearedCheckpoints)
        assertTrue(run.obstacles.all { it.arrivalSeconds >= run.time + 2.0 })
        run.reset(course)
        assertEquals(opening, run.obstacles.first().x, 0f)
        run.reset(course, 29.0)
        run.phase = RaptorPhase.RUNNING
        run.stepToPlayback(30.0)
        assertTrue(run.obstacles.isEmpty())
    }

    @Test fun songEndDoesNotInventMoreBeatsFromTheOpening() {
        val course = RaptorBeatCourse.from(3.0, listOf(2.85, 0.15, 0.96, 0.96, 2.2))!!
        assertEquals(2.2, course.nextArrival(2.0), 0.0001)
        assertEquals(Double.POSITIVE_INFINITY, course.nextArrival(2.85 + 0.8), 0.0)
    }

    @Test fun collisionOnDelayedFramesAndRetryUseTheNewTracksOwnOpening() {
        val run = RaptorRun()
        val first = periodic(86, 30.0)
        run.reset(first)
        assertEquals("cactus", run.obstacles.first().kind)
        val opening = run.obstacles.first().x
        run.phase = RaptorPhase.RUNNING
        run.stepToPlayback(1.5)
        run.stepToPlayback(3.0)
        assertEquals(RaptorPhase.OVER, run.phase)
        assertTrue(run.time < first.nextArrival(2.0))
        run.reset(first)
        assertEquals(opening, run.obstacles.first().x, 0f)
        run.reset(periodic(145, 30.0))
        assertNotEquals(opening, run.obstacles.first().x, 0.1f)
    }

    @Test fun jumpClearsFullSongBeatObstaclesAcrossPausesAndSpeedRamp() {
        for (bpm in listOf(86, 145)) {
            val duration = 61.0
            val run = RaptorRun().apply { reset(periodic(bpm, duration)); phase = RaptorPhase.RUNNING }
            val seen = mutableSetOf<RaptorObstacle>()
            var clears = 0
            for (frame in 1..3600) {
                val time = frame / 60.0
                val obstacle = run.obstacles.firstOrNull { it.arrivalSeconds >= run.time && it !in seen }
                if (obstacle != null && obstacle.arrivalSeconds - run.time <= 0.37 && run.jump()) seen.add(obstacle)
                run.stepToPlayback(time)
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

    @Test fun midSongRestartUsesUpcomingBeatsWithoutFastForwardingTheNewAttempt() {
        val course = periodic(113, 120.0)
        val origin = 64.75
        val run = RaptorRun().apply { reset(course, origin); phase = RaptorPhase.RUNNING }
        assertEquals(0, run.score)
        assertEquals(course.nextArrival(origin + 2.0) - origin, run.obstacles.first().arrivalSeconds, 0.00001)
        assertTrue(run.obstacles.first().arrivalSeconds >= 2.0)
        val jumped = mutableSetOf<RaptorObstacle>()
        for (frame in 1..900) {
            val next = run.obstacles.firstOrNull { it.arrivalSeconds >= run.time && it !in jumped }
            if (next != null && next.arrivalSeconds - run.time <= .37 && run.jump()) jumped += next
            run.stepToPlayback(origin + frame / 60.0)
            assertEquals(RaptorPhase.RUNNING, run.phase)
        }
        assertEquals(15f, run.time, .0001f)
        assertTrue(run.clearedCheckpoints >= 4)
        run.reset(course)
        assertEquals(0, run.clearedCheckpoints)
        assertEquals(course.nextArrival(2.0), run.obstacles.first().arrivalSeconds, .00001)
    }

    @Test fun seekAndActualRepeatReanchorWithoutAwardingSkippedProgress() {
        val course = periodic(120, 180.0)
        val run = RaptorRun().apply { reset(course); phase = RaptorPhase.RUNNING }
        run.stepToPlayback(1.0)
        val before = run.score
        run.stepToPlayback(140.0)
        assertEquals(before, run.score)
        assertEquals(0, run.clearedCheckpoints)
        assertEquals(RaptorPhase.RUNNING, run.phase)
        assertTrue(run.obstacles.all { it.arrivalSeconds >= run.time + 2.0 })
        run.stepToPlayback(140.1)
        assertEquals(1.1f, run.time, .001f)
        run.stepToPlayback(0.0)
        assertEquals(1.1f, run.time, .001f)
        run.stepToPlayback(.1)
        assertEquals(1.2f, run.time, .001f)
        run.reset(course, 179.0)
        assertTrue(run.obstacles.isEmpty())
        run.phase = RaptorPhase.RUNNING
        run.stepToPlayback(180.0)
        assertTrue(run.obstacles.isEmpty())
    }
}
