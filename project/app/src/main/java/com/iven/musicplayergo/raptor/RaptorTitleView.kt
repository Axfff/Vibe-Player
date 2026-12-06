package com.iven.musicplayergo.raptor

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import com.iven.musicplayergo.R

/** Original five-column pixel lettering for the radio wordmark. */
class RaptorTitleView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val paint = Paint().apply { color = 0xFFFFF2DE.toInt() }
    init { contentDescription = context.getString(R.string.raptor_game_title); importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES }
    override fun onDraw(canvas: Canvas) {
        val label = "RAPTOR RADIO"
        val unit = kotlin.math.floor(minOf(width / (label.length * 6f - 1f), height / 8f)).coerceAtLeast(1f)
        canvas.save()
        canvas.translate(kotlin.math.floor((width - (label.length * 6 - 1) * unit) / 2), kotlin.math.floor((height - 7 * unit) / 2))
        canvas.scale(unit, unit)
        label.forEachIndexed { index, char ->
            glyphs[char]?.split('/')?.forEachIndexed { y, row ->
                row.forEachIndexed { x, bit -> if (bit == '1') canvas.drawRect(index * 6f + x, y.toFloat(), index * 6f + x + 1, y + 1f, paint) }
            }
        }
        canvas.restore()
    }
    private companion object {
        val glyphs = mapOf(
            'R' to "11110/11011/11011/11110/11100/11010/11011",
            'A' to "01110/11011/11011/11111/11011/11011/11011",
            'P' to "11110/11011/11011/11110/11000/11000/11000",
            'T' to "11111/11111/01110/01110/01110/01110/01110",
            'O' to "01110/11011/11011/11011/11011/11011/01110",
            'D' to "11110/11011/11011/11011/11011/11011/11110",
            'I' to "11111/01110/01110/01110/01110/01110/11111"
        )
    }
}

