package com.iven.musicplayergo.raptor

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RaptorPhotoJumpDriverTest {
    @Test fun scoreObserverClearsFourObstaclesWithUnevenFrames() {
        val patterns = listOf(
            listOf(1f / 90, 1f / 90, 1f / 30, 1f / 120, 1f / 30, 1f / 30),
            listOf(1f / 30), listOf(1f / 60), listOf(1f / 120)
        )
        for (beatDriven in listOf(false, true)) for (frames in patterns) {
            val run = RaptorRun().apply {
                if (beatDriven) reset(RaptorBeatCourse.from(30.0, (0..30).map { it * 0.9 }))
                phase = RaptorPhase.RUNNING
            }
            var score = -1
            var frame = 0
            var playback = 0.0
            while (run.clearedCheckpoints < 4 && frame < 2400) {
                val elapsed = frames[frame++ % frames.size]
                playback += elapsed
                if (beatDriven) run.stepToPlayback(playback) else run.step(elapsed)
                assertEquals("beats=$beatDriven, frames=$frames, cleared=${run.clearedCheckpoints}, " +
                    "time=${run.time}, y=${run.player.y}", RaptorPhase.RUNNING, run.phase)
                // Exactly the integer-score cadence used by the actual UI observer.
                if (run.score != score) {
                    score = run.score
                    if (RaptorPhotoJumpDriver.shouldJump(run)) assertTrue(run.jump())
                }
            }
            assertEquals("Four real crossings: frames=$frames", 4, run.clearedCheckpoints)
        }
    }
}
