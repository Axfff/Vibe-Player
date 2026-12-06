package com.iven.musicplayergo.raptor

import org.junit.Assert.*
import org.junit.Test

class RaptorPhotoCheckpointTest {
    @Test fun successfulCrossingsAdvanceOnceAndPauseCollisionRetryDoNotAdvance() {
        val course = RaptorBeatCourse.from(5.0, (0..9).map { it / 2.0 })!!
        val run = RaptorRun().apply { reset(course); phase = RaptorPhase.RUNNING }
        assertEquals(0, run.clearedCheckpoints)
        val seen = mutableSetOf<RaptorObstacle>()
        for (frame in 1..900) {
            val obstacle = run.obstacles.firstOrNull { it.arrivalSeconds >= run.time && it !in seen }
            if (obstacle != null && obstacle.arrivalSeconds - run.time <= .37 && run.jump()) seen.add(obstacle)
            run.stepToPlayback(frame / 60.0 % 5.0)
            assertEquals(RaptorPhase.RUNNING, run.phase)
            if (frame == 240) {
                val before = run.clearedCheckpoints
                run.phase = RaptorPhase.PAUSED
                run.stepToPlayback(4.5)
                assertEquals(before, run.clearedCheckpoints)
                run.phase = RaptorPhase.RUNNING
            }
        }
        assertTrue(run.clearedCheckpoints >= 4)
        run.reset(course)
        assertEquals(0, run.clearedCheckpoints)
        run.phase = RaptorPhase.RUNNING
        run.stepToPlayback(1.5)
        run.stepToPlayback(3.0)
        assertEquals(RaptorPhase.OVER, run.phase)
        assertEquals(0, run.clearedCheckpoints)
        run.stepToPlayback(.1)
        assertEquals(0, run.clearedCheckpoints)
    }
}
