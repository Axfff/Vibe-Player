package com.iven.musicplayergo.raptor

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.sin

/** Shared visual vocabulary for the sky, scene badge and album lettering. */
internal object RaptorSceneArt {
    fun accent(theme: String): Int = when (theme) {
        "drift" -> 0xFF7AC9D7.toInt()
        "groove" -> 0xFFF2B77A.toInt()
        "surge" -> 0xFFB79AFF.toInt()
        else -> 0xFFA6B0BC.toInt()
    }

    fun symbol(theme: String) = when (theme) {
        "drift" -> "∿"
        "groove" -> "▂▅▇"
        "surge" -> "///"
        else -> "—"
    }

    fun motif(canvas: Canvas, theme: String, paint: Paint, pulse: Float = 0f) {
        paint.color = accent(theme)
        paint.alpha = (150 + pulse * 80).toInt()
        when (theme) {
            "drift" -> for (x in 0..290 step 6) {
                val y = 65f + (sin(x / 28.0) * 8).toFloat()
                canvas.drawRect(24f + x, y, 30f + x, y + 2, paint)
            }
            "groove" -> for ((index, height) in listOf(24, 34, 48, 34, 24).withIndex()) {
                for (y in 0 until height step 5) {
                    val x = 114f + index * 38
                    canvas.drawRect(x, 84f - y, x + 26, 87f - y, paint)
                }
            }
            "surge" -> for (i in 0..2) for (step in 0..9) {
                val x = 82f + i * 106 + step * 7
                val y = 67f - step * 3
                canvas.drawRect(x, y, x + 10, y + 5, paint)
            }
            else -> for (i in 0..2) canvas.drawRect(44f + i * 108, 65f, 116f + i * 108, 68f, paint)
        }
        paint.alpha = 255
    }
}
