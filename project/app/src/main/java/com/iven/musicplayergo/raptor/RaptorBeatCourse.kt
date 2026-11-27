package com.iven.musicplayergo.raptor

import kotlin.math.floor

/** A repeating excerpt. Choose the first measured beat after each jump's recovery window. */
internal class RaptorBeatCourse private constructor(val duration: Double, private val beats: List<Double>) {
    fun nextArrival(earliest: Double): Double {
        val lap = floor(earliest / duration)
        val start = lap * duration
        val index = beats.binarySearch(earliest - start).let { if (it < 0) -it - 1 else it }
        return if (index < beats.size) start + beats[index] else (lap + 1) * duration + beats.first()
    }

    companion object {
        const val OPENING_SECONDS = 2.0
        // The original jump lasts about 0.73 s. Leave time to land and jump again.
        const val MIN_GAP_SECONDS = 0.80

        fun from(duration: Double, detectedBeats: List<Double>): RaptorBeatCourse? {
            if (!duration.isFinite() || duration <= 0.0) return null
            val beats = detectedBeats.filter { it >= 0.0 && it < duration }.distinct().sorted()
            return if (beats.isEmpty()) null else RaptorBeatCourse(duration, beats)
        }
    }
}
