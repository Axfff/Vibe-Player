package com.iven.musicplayergo.raptor

import org.junit.Assert.*
import org.junit.Test

class RaptorCompanionTest {
    @Test fun optInAndReducedMotionRespectPhotosAndResult() {
        for (photo in listOf(false, true)) for (alternate in listOf(false, true)) {
            assertEquals(CompanionPlacement.OFF, RaptorCompanion.placement(false, photo, alternate, false, 9.0, null))
        }
        for (time in listOf(0.0, 8.0, 12.0, 200.0)) {
            assertEquals(CompanionPlacement.FULL, RaptorCompanion.placement(true, false, true, true, time, null))
            assertEquals(CompanionPlacement.CORNER, RaptorCompanion.placement(true, true, false, false, time, null))
            assertEquals(CompanionPlacement.CORNER, RaptorCompanion.placement(true, true, true, true, time, null))
            assertEquals(CompanionPlacement.CORNER, RaptorCompanion.placement(true, true, true, false, time, CompanionPose.ENCOURAGE))
        }
    }

    @Test fun alternateUsesActualSongPositionIncludingSeekAndRepeat() {
        for (time in listOf(0.0, 7.999, 12.0, 24.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY))
            assertEquals(CompanionPlacement.PHOTO, RaptorCompanion.placement(true, true, true, false, time, null))
        for (time in listOf(8.0, 11.999, 20.0, 47.9))
            assertEquals(CompanionPlacement.FULL, RaptorCompanion.placement(true, true, true, false, time, null))
    }

    @Test fun musicPosesAndResultsAreDistinctAndUseRealBest() {
        assertEquals(listOf(CompanionPose.DRIFT, CompanionPose.GROOVE, CompanionPose.SURGE, CompanionPose.NEUTRAL),
            listOf("drift", "groove", "surge", "other").map { RaptorCompanion.pose(it, null) })
        assertEquals(CompanionPose.CELEBRATE, RaptorCompanion.settlement(11, 10))
        for (score in listOf(0, 9, 10)) assertEquals(CompanionPose.ENCOURAGE, RaptorCompanion.settlement(score, 10))
        assertEquals(CompanionPose.ENCOURAGE, RaptorCompanion.settlement(0, 0))
        for (scene in listOf("drift", "groove", "surge", "neutral"))
            assertEquals(CompanionPose.CELEBRATE, RaptorCompanion.pose(scene, CompanionPose.CELEBRATE))
    }

    @Test fun motionIsBoundedAndDisabledAnimationIsStatic() {
        for (pose in CompanionPose.values()) {
            assertEquals(CompanionMotion(), RaptorCompanion.motion(pose, 1.2, 1f, false))
            assertEquals(CompanionMotion(), RaptorCompanion.motion(pose, Double.NaN, 1f, true))
            for (time in 0..100) for (pulse in listOf(-1f, 0f, 1f, 100f, Float.NaN)) {
                val motion = RaptorCompanion.motion(pose, time / 20.0, pulse, true)
                assertTrue(motion.rotation in -6f..6f)
                assertTrue(motion.rise in 0f..0.086f)
                assertTrue(motion.stretch in .94f..1.02f)
            }
        }
        assertNotEquals(RaptorCompanion.motion(CompanionPose.GROOVE, .25, 0f, true),
            RaptorCompanion.motion(CompanionPose.GROOVE, .25, 1f, true))
    }
}
