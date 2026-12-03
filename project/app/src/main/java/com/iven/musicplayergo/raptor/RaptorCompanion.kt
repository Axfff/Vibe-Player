package com.iven.musicplayergo.raptor

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

internal enum class CompanionPlacement { OFF, FULL, CORNER, PHOTO }
internal enum class CompanionPose { DRIFT, GROOVE, SURGE, NEUTRAL, CELEBRATE, ENCOURAGE }
internal data class CompanionMotion(val rotation: Float = 0f, val rise: Float = 0f, val stretch: Float = 1f)

/** Presentation uses the song clock; it never changes checkpoint/photo selection. */
internal object RaptorCompanion {
    const val ENABLED = "raptor_companion_enabled"
    const val ALTERNATE = "raptor_companion_alternate"

    fun placement(enabled: Boolean, hasPhoto: Boolean, alternate: Boolean,
                  reducedMotion: Boolean, seconds: Double, result: CompanionPose?): CompanionPlacement = when {
        !enabled -> CompanionPlacement.OFF
        !hasPhoto -> CompanionPlacement.FULL
        result != null || !alternate || reducedMotion -> CompanionPlacement.CORNER
        seconds.isFinite() && seconds >= 0 && seconds % 12 >= 8 -> CompanionPlacement.FULL
        else -> CompanionPlacement.PHOTO
    }

    fun pose(scene: String, result: CompanionPose?): CompanionPose = result ?: when (scene) {
        "drift" -> CompanionPose.DRIFT
        "groove" -> CompanionPose.GROOVE
        "surge" -> CompanionPose.SURGE
        else -> CompanionPose.NEUTRAL
    }

    fun settlement(score: Int, previousBest: Int): CompanionPose =
        if (score > 0 && score > previousBest) CompanionPose.CELEBRATE else CompanionPose.ENCOURAGE

    fun motion(pose: CompanionPose, seconds: Double, pulse: Float, animate: Boolean): CompanionMotion {
        if (!animate || !seconds.isFinite()) return CompanionMotion()
        val wave = sin(seconds * PI * 2).toFloat()
        val slow = sin(seconds * PI).toFloat()
        val beat = if (pulse.isFinite()) pulse.coerceIn(0f, 1f) else 0f
        return when (pose) {
            CompanionPose.DRIFT -> CompanionMotion(slow * 5, 0f, 1 + slow * .015f)
            CompanionPose.GROOVE -> CompanionMotion(wave * 4, beat * .025f, 1 - beat * .05f)
            CompanionPose.SURGE -> CompanionMotion(wave * 2, abs(wave) * .045f + beat * .04f)
            CompanionPose.NEUTRAL -> CompanionMotion(stretch = 1 + slow * .015f)
            CompanionPose.CELEBRATE -> CompanionMotion(wave * 6, abs(wave) * .07f)
            CompanionPose.ENCOURAGE -> CompanionMotion(slow * 5, 0f, 1 + slow * .015f)
        }
    }
}
