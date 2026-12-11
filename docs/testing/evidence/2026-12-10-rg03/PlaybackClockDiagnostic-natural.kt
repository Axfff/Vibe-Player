package com.iven.musicplayergo.regression

import android.app.UiAutomation
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import java.io.File

/** Temporary observation only: its successful completion does not certify playback correctness. */
class PlaybackClockDiagnosticTest {
    @Test fun observeWithoutRotation() = observe(false)
    @Test fun observeWithRotation() = observe(true)

    private fun observe(rotating: Boolean) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        automation.setRotation(UiAutomation.ROTATION_FREEZE_0)
        val lines = mutableListOf<String>()
        lines += "elapsedMs,positionMs,anchorMediaUs,anchorNano,rate,playing,playerId,orientation"
        try {
            repeat(3) { trial ->
                RegressionFixture.open().use { f ->
                    val playlist = f.createPlaylist("Clock diagnostics", "C", "A", "B")
                    f.playPlaylist(playlist.id)
                    f.expectPlaying("C")
                    f.onMain { f.holder.skip(isNext = true) }
                    f.expectPlaying("A")
                    f.await("natural playback reaches 5 seconds", 15000) {
                        f.onMain { f.player.currentPosition >= 5000 }
                    }
                    val original = f.player
                    val handler = Handler(Looper.getMainLooper())
                    var running = true
                    val start = SystemClock.elapsedRealtime()
                    var previous = -1
                    f.onMain {
                        original.setOnMediaTimeDiscontinuityListener { _, stamp ->
                            Log.i("RG03Clock", "discontinuity rotating=$rotating trial=$trial elapsed=${SystemClock.elapsedRealtime()-start} mediaUs=${stamp.anchorMediaTimeUs} nano=${stamp.anchorSytemNanoTime} rate=${stamp.mediaClockRate}")
                        }
                    }
                    val sample = object : Runnable {
                        override fun run() {
                            if (!running) return
                            val current = original.currentPosition
                            val stamp = original.timestamp
                            val elapsed = SystemClock.elapsedRealtime() - start
                            val line = "$elapsed,$current,${stamp?.anchorMediaTimeUs},${stamp?.anchorSytemNanoTime},${stamp?.mediaClockRate},${original.isPlaying},${System.identityHashCode(f.player)},${f.context.resources.configuration.orientation}"
                            lines += line
                            if (previous >= 0 && current < previous - 100) Log.w("RG03Clock", "BACKWARD rotating=$rotating trial=$trial previous=$previous sample=$line")
                            previous = current
                            handler.postDelayed(this, 40)
                        }
                    }
                    try {
                        f.onMain {
                            handler.post(sample)
                        }
                        repeat(8) { step ->
                            SystemClock.sleep(1_000)
                            if (rotating) {
                                Log.i("RG03Clock", "rotate trial=$trial step=$step elapsed=${SystemClock.elapsedRealtime()-start}")
                                automation.setRotation(if (step % 2 == 0) UiAutomation.ROTATION_FREEZE_90 else UiAutomation.ROTATION_FREEZE_0)
                            }
                        }
                    } finally {
                        f.onMain {
                            running = false
                            handler.removeCallbacks(sample)
                            original.clearOnMediaTimeDiscontinuityListener()
                        }
                    }
                    lines += "trial=$trial rotating=$rotating end"
                    Log.i("RG03Clock", "finished trial=$trial rotating=$rotating samples=${lines.size}")
                }
            }
        } finally {
            automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
            File(instrumentation.targetContext.getExternalFilesDir(null), "clock-natural-$rotating.csv").writeText(lines.joinToString("\n"))
        }
    }
}
