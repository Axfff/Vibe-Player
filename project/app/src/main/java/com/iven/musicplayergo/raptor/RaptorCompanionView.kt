package com.iven.musicplayergo.raptor

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import com.iven.musicplayergo.R

/** The approved six-pose atlas, animated locally without changing the photo or audio. */
internal class RaptorCompanionView(context: Context) : View(context) {
    private val atlas by lazy { BitmapFactory.decodeResource(resources, R.drawable.raptor_companion) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val source = Rect()
    private val destination = RectF()
    internal var pose = CompanionPose.NEUTRAL
        private set
    private var previousPose = pose
    private var transitionAt = 0L
    private var sampledAt = 0L
    private var songSeconds = 0.0
    private var pulse = 0f
    private var active = false
    private var motion = true
    private var result: CompanionPose? = null
    private var resultAt = 0L
    private var frozenSeconds = 0.0
    private var frozenPulse = 0f
    internal var frameScheduled = false
        private set
    private val tick = object : Runnable {
        override fun run() { frameScheduled = false; invalidate(); schedule() }
    }

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    fun present(signal: RaptorSignal, seconds: Double, playing: Boolean, motionEnabled: Boolean,
                settlement: CompanionPose?, foreground: Boolean) {
        val now = SystemClock.uptimeMillis()
        val wasActive = active
        if (settlement != result) {
            result = settlement
            resultAt = now
        }
        val next = RaptorCompanion.pose(signal.theme, settlement)
        if (next != pose) { previousPose = pose; pose = next; transitionAt = now }
        motion = motionEnabled
        active = foreground && (playing || settlement != null && now - resultAt < 1600)
        if (active || wasActive) {
            frozenSeconds = if (settlement != null) (now - resultAt) / 1000.0 else seconds
            frozenPulse = signal.pulse
        }
        songSeconds = seconds
        pulse = signal.pulse
        sampledAt = now
        if (!motion || !foreground) previousPose = pose
        invalidate()
        schedule()
    }

    private fun schedule() {
        removeCallbacks(tick)
        frameScheduled = isAttachedToWindow && isShown && active && motion
        if (frameScheduled) postOnAnimation(tick)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        // Bound interpolation if the Activity clock stops delivering samples.
        val age = ((now - sampledAt) / 1000.0).coerceIn(0.0, .15)
        val seconds = if (!active) frozenSeconds else if (result != null) (now - resultAt) / 1000.0 else songSeconds + age
        val beat = if (active) (pulse - age.toFloat() * 4).coerceAtLeast(0f) else frozenPulse
        val transform = RaptorCompanion.motion(pose, seconds, beat, motion)
        val size = minOf(width.toFloat(), height.toFloat())
        val cx = width / 2f
        val bottom = height - size * .03f
        canvas.save()
        canvas.translate(0f, -size * transform.rise)
        canvas.rotate(transform.rotation, cx, bottom)
        canvas.scale(1f, transform.stretch, cx, bottom)
        destination.set(cx - size / 2, bottom - size, cx + size / 2, bottom)
        val blend = if (motion && active) ((now - transitionAt) / 240f).coerceIn(0f, 1f) else 1f
        if (blend < 1f && previousPose != pose) drawPose(canvas, previousPose, 1 - blend)
        drawPose(canvas, pose, if (previousPose == pose) 1f else blend)
        canvas.restore()
    }

    private fun drawPose(canvas: Canvas, value: CompanionPose, opacity: Float) {
        val cellWidth = atlas.width / 3
        val cellHeight = atlas.height / 2
        val x = value.ordinal % 3 * cellWidth
        val y = value.ordinal / 3 * cellHeight
        // Full cells include the scene-specific wave, beat, speed and result marks.
        source.set(x, y, x + cellWidth, y + cellHeight)
        paint.alpha = (opacity * 255).toInt()
        canvas.drawBitmap(atlas, source, destination, paint)
    }

    fun suspendMotion() { active = false; removeCallbacks(tick); frameScheduled = false }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); schedule() }
    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        // View's constructor can invoke this before the callback has been initialized.
        if (sampledAt != 0L) schedule()
    }
    override fun onDetachedFromWindow() { suspendMotion(); super.onDetachedFromWindow() }
}
