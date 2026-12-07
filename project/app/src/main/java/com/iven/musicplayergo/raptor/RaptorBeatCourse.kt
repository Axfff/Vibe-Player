package com.iven.musicplayergo.raptor

/** Schedules detected beats, filling long detection gaps with a playable fallback. */
internal class RaptorBeatCourse private constructor(val duration: Double, private val beats: List<Double>) {
    fun nextArrival(earliest: Double): Double {
        val index = beats.binarySearch(earliest).let { if (it < 0) -it - 1 else it }
        val detected = beats.getOrNull(index)
        if (detected != null && detected <= earliest + MAX_WAIT_SECONDS) return detected
        val fallback = earliest + FALLBACK_OFFSET_SECONDS
        return if (fallback < duration) fallback else Double.POSITIVE_INFINITY
    }

    companion object {
        const val OPENING_SECONDS = 2.0
        // The original jump lasts about 0.73 s. Leave time to land and jump again.
        const val MIN_GAP_SECONDS = 0.80
        private const val MAX_WAIT_SECONDS = 1.20
        private const val FALLBACK_OFFSET_SECONDS = 0.40

        fun from(duration: Double, detectedBeats: List<Double>): RaptorBeatCourse? {
            if (!duration.isFinite() || duration <= 0.0) return null
            val beats = detectedBeats.filter { it >= 0.0 && it < duration }.distinct().sorted()
            return RaptorBeatCourse(duration, beats)
        }
    }
}
