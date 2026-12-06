package com.iven.musicplayergo.raptor

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper

/** Owns the only delayed failure effect; cancellation restores the source volume. */
internal class RaptorFailureEffect {
    private val handler = Handler(Looper.getMainLooper())
    private var animation: ValueAnimator? = null
    private var tone: ToneGenerator? = null
    private var source: RaptorPlayback? = null
    private val releaseTone = Runnable { tone?.release(); tone = null }

    fun play(playback: RaptorPlayback, muted: () -> Boolean) {
        cancel()
        source = playback
        var cancelled = false
        animation = ValueAnimator.ofFloat(1f, 0f).apply {
            duration = 450
            addUpdateListener { playback.setFade(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) { cancelled = true }
                override fun onAnimationEnd(animation: Animator) {
                    if (cancelled) return
                    playback.pause()
                    playback.setFade(1f)
                    source = null
                    if (!muted()) {
                        tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }.getOrNull()
                        tone?.startTone(ToneGenerator.TONE_PROP_NACK, 250)
                        handler.postDelayed(releaseTone, 350)
                    }
                }
            })
            start()
        }
    }

    fun silence() {
        handler.removeCallbacks(releaseTone)
        releaseTone.run()
    }

    fun cancel() {
        animation?.cancel()
        animation = null
        source?.pause()
        source?.setFade(1f)
        source = null
        silence()
    }
}
