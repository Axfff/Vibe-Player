package com.iven.musicplayergo.raptor

import android.Manifest
import android.app.Application
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.view.View
import android.widget.TextView
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.MusicViewModel
import com.iven.musicplayergo.R
import com.iven.musicplayergo.player.MediaPlayerHolder
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Uses the launcher/library entry, a real decoder and MediaPlayer with an owned 72 s fixture. */
class RaptorFullSongDeviceTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val context = ins.targetContext
    private var loopDiagnostic = "standalone repeat not started"
    private fun <T> main(block: () -> T): T {
        val result = AtomicReference<Result<T>>()
        ins.runOnMainSync { result.set(runCatching(block)) }
        return result.get().getOrThrow()
    }
    private fun await(label: String, timeoutMs: Long = 30000, block: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + timeoutMs
        do { if (main(block)) return; SystemClock.sleep(25) } while (SystemClock.elapsedRealtime() < end)
        error("$label; $loopDiagnostic")
    }

    @Test fun libraryEntryUsesFullClockAfterThirtySecondsAndAfterSeekingBack() {
        val prefs = context.getSharedPreferences("raptor_radio", Context.MODE_PRIVATE)
        val hadMode = prefs.contains("playback_mode")
        val oldMode = prefs.getBoolean("playback_mode", true)
        var game: RaptorRadioActivity? = null
        var session: RaptorDeviceMainSession? = null
        val holder = MediaPlayerHolder.getInstance()
        val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, "Raptor_Full_Song_QA_${System.nanoTime()}.wav")
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
            put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/RaptorFullSongQA/")
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        })!!
        try {
            ins.uiAutomation.grantRuntimePermission(context.packageName, if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE)
            if (Build.VERSION.SDK_INT >= 33) ins.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
            context.contentResolver.openOutputStream(uri)!!.use { it.write(audio()) }
            context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            val model = MusicViewModel(context.applicationContext as Application)
            val song = model.queryForMusic(context.applicationContext as Application)!!.single { it.id == ContentUris.parseId(uri) }
            prefs.edit().remove("playback_mode").commit()
            session = RaptorDeviceMainSession.open()
            session.onActivity { it.onPlaylistSelected(listOf(song)) }
            await("library starts full song") { holder.playbackSnapshot()?.playing == true }
            val monitor = ins.addMonitor(RaptorRadioActivity::class.java.name, null, false)
            try {
                session.onActivity { it.findViewById<View>(R.id.library_raptor_radio).performClick() }
                game = monitor.waitForActivityWithTimeout(5000) as RaptorRadioActivity
            } finally { ins.removeMonitor(monitor) }
            val activity = game!!
            fun run() = activity.findViewById<RaptorStageView>(R.id.raptor_game_stage).run
            fun playback(): RaptorPlayback {
                val prepared = RaptorRadioActivity::class.java.getDeclaredField("track").apply { isAccessible = true }.get(activity)!!
                return prepared.javaClass.getDeclaredField("playback").apply { isAccessible = true }.get(prepared) as RaptorPlayback
            }
            await("full analysis and automatic start") { run().phase == RaptorPhase.RUNNING }
            main {
                assertEquals(72.0, playback().durationSeconds, .1)
                holder.seekTo(49000, true, true)
            }
            await("real song clock passes 49 seconds without modulo") { playback().positionSeconds in 49.1..51.5 && run().phase == RaptorPhase.RUNNING }
            main {
                assertEquals(holder.playbackSnapshot()!!.positionMs / 1000.0, playback().positionSeconds, .1)
                assertTrue(run().time < 4)
                assertEquals(0, run().clearedCheckpoints)
                assertTrue(holder.isPlaying)
                val jump = activity.findViewById<View>(R.id.raptor_game_jump)
                assertTrue(jump.left > activity.findViewById<View>(R.id.raptor_game_mute).left)
            }
            File(context.getExternalFilesDir(null), "full-song-after-49s.png").outputStream().use {
                ins.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            main { holder.seekTo(5000, true, true) }
            await("backward seek reanchors the same song") { playback().positionSeconds in 5.1..6.5 && run().phase == RaptorPhase.RUNNING }
            main { assertEquals(0, run().clearedCheckpoints); assertTrue(holder.isPlaying) }
            // A standalone selection uses the full source as well and repeats only at the full source boundary.
            main { activity.findViewById<View>(R.id.raptor_game_select).performClick(); activity.findViewById<View>(R.id.raptor_game_afterglow).performClick() }
            await("bundled source is ready") { !playback().followsLibrary && activity.findViewById<View>(R.id.raptor_game_primary).isEnabled }
            fun nativePlayer() = RaptorPlayback::class.java.getDeclaredField("player")
                .apply { isAccessible = true }.get(playback()) as android.media.MediaPlayer
            val standalone = main { nativePlayer() }
            fun sample(): Int {
                assertSame("The repeat keeps the selected native player", standalone, nativePlayer())
                val position = standalone.currentPosition
                loopDiagnostic = "nativePosition=$position, displayedPosition=${playback().positionSeconds}, " +
                    "nativePlaying=${standalone.isPlaying}, requestedPlaying=${playback().isPlaying}, " +
                    "looping=${standalone.isLooping}, duration=${standalone.duration}, phase=${run().phase}"
                return position
            }
            main { activity.findViewById<View>(R.id.raptor_game_primary).performClick() }
            // RUNNING is published while the initial rewind is still asynchronous.
            // Do not issue a second native seek until real playback has advanced.
            await("standalone native playback advances after startup rewind") {
                val position = sample()
                run().phase == RaptorPhase.RUNNING && standalone.isPlaying &&
                    playback().isPlaying && position >= 500
            }
            val nearEnd = main { standalone.duration - 500 }
            main {
                android.util.Log.i("RaptorFullSong", "before end seek: $loopDiagnostic")
                @Suppress("DEPRECATION")
                standalone.seekTo(nearEnd)
            }
            // Observe the near-end position first: an asynchronous seek must not let
            // the old low startup position falsely satisfy the subsequent wrap check.
            await("standalone end seek takes effect", timeoutMs = 5000) {
                sample() >= nearEnd - 100 && standalone.isPlaying && playback().isPlaying
            }
            main { android.util.Log.i("RaptorFullSong", "end seek observed: $loopDiagnostic") }
            await("standalone repeat returns to the actual beginning") {
                val position = sample()
                position in 100..1500 && playback().positionSeconds in .1..1.5 &&
                    standalone.isPlaying && playback().isPlaying
            }
            main {
                android.util.Log.i("RaptorFullSong", "natural repeat observed: $loopDiagnostic")
                assertEquals(RaptorPhase.RUNNING, run().phase)
            }

        } finally {
            main { game?.finish(); if (holder.isPlaying) holder.pauseMediaPlayer() }
            session?.close()
            prefs.edit().apply { if (hadMode) putBoolean("playback_mode", oldMode) else remove("playback_mode") }.commit()
            context.contentResolver.delete(uri, null, null)
        }
    }

    private fun audio(): ByteArray {
        val rate = 24000
        val frames = rate * 72
        val buffer = ByteBuffer.allocate(44 + frames * 2).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put("RIFF".toByteArray()).putInt(36 + frames * 2)
        buffer.put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        buffer.putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        buffer.put("data".toByteArray()).putInt(frames * 2)
        repeat(frames) { i ->
            val seconds = i.toDouble() / rate
            val phase = if (seconds < 40) (seconds - .25) % .5 else (seconds - 40.25) % .75
            val sample = if (phase in 0.0..0.07) .7 * sin(2 * PI * 100 * phase) * exp(-55 * phase) else 0.0
            buffer.putShort((sample * Short.MAX_VALUE).toInt().toShort())
        }
        return buffer.array()
    }
}
