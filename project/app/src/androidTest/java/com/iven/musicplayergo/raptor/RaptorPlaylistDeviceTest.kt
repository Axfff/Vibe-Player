package com.iven.musicplayergo.raptor

import android.Manifest
import android.app.Application
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.SystemClock
import android.provider.MediaStore
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.GoPreferences
import com.iven.musicplayergo.MusicViewModel
import com.iven.musicplayergo.R
import com.iven.musicplayergo.player.MediaPlayerHolder
import com.iven.musicplayergo.ui.MainActivity
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/** Phone-safe: only creates/deletes its own media rows; never clears preferences or app data. */
class RaptorPlaylistDeviceTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val context = ins.targetContext
    private val holder get() = MediaPlayerHolder.getInstance()
    private fun <T> main(block: () -> T): T {
        val result = AtomicReference<Result<T>>()
        ins.runOnMainSync { result.set(runCatching(block)) }
        return result.get().getOrThrow()
    }
    private fun await(label: String, timeout: Long = 25000, block: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + timeout
        do { if (main(block)) return; SystemClock.sleep(25) } while (SystemClock.elapsedRealtime() < end)
        error(label)
    }
    private fun syncSafe(size: Int) = byteArrayOf((size shr 21 and 127).toByte(), (size shr 14 and 127).toByte(), (size shr 7 and 127).toByte(), (size and 127).toByte())
    private fun taggedAudio(label: String, album: String): ByteArray {
        val source = ins.context.assets.open("playlist-display-$label.mp3").use { it.readBytes() }
        val offset = if (source.take(3).toByteArray().toString(Charsets.US_ASCII) == "ID3")
            10 + ((source[6].toInt() and 127) shl 21) + ((source[7].toInt() and 127) shl 14) + ((source[8].toInt() and 127) shl 7) + (source[9].toInt() and 127) else 0
        fun frame(id: String, text: String): ByteArray {
            val body = byteArrayOf(3) + text.toByteArray(Charsets.UTF_8)
            return id.toByteArray(Charsets.US_ASCII) + syncSafe(body.size) + byteArrayOf(0, 0) + body
        }
        val tags = frame("TIT2", "Radio QA $label") + frame("TALB", album) + frame("TPE1", "Raptor Device QA")
        return "ID3".toByteArray() + byteArrayOf(4, 0, 0) + syncSafe(tags.size) + tags + source.copyOfRange(offset, source.size)
    }

    @Test fun defaultPlaybackFollowsNaturalCompletionAndRapidSkipsWithoutRestartingThePlayer() {
        require(context.packageName.endsWith(".debug"))
        val prefs = context.getSharedPreferences("raptor_radio", Context.MODE_PRIVATE)
        val hadMode = prefs.contains("playback_mode")
        val previousMode = prefs.getBoolean("playback_mode", true)
        val owned = mutableListOf<android.net.Uri>()
        val session = "RaptorDeviceQA_${System.nanoTime()}"
        val albums = listOf("晨光电台", "夜航电台", "星河电台").map { "$it · $session" }
        var activity: RaptorRadioActivity? = null
        var scenario: RaptorDeviceMainSession? = null
        var oldContinue: Boolean? = null
        var oldEnd: String? = null
        try {
            ins.uiAutomation.grantRuntimePermission(context.packageName, if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE)
            if (Build.VERSION.SDK_INT >= 33) ins.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
            for ((index, label) in listOf("A", "B", "C").withIndex()) {
                val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, "${session}_$label.mp3")
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/$session/")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                })!!
                owned += uri
                context.contentResolver.openOutputStream(uri)!!.use { it.write(taggedAudio(label, albums[index])) }
                context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            }
            val model = MusicViewModel(context.applicationContext as Application)
            val songs = model.queryForMusic(context.applicationContext as Application)!!.filter { song -> owned.any { ContentUris.parseId(it) == song.id } }.sortedBy { it.title }
            assertEquals(3, songs.size)
            assertEquals(albums, songs.map { it.album }) // The scanner read real embedded ID3 metadata.
            prefs.edit().remove("playback_mode").commit()
            scenario = RaptorDeviceMainSession.open()
            val preferences = GoPreferences.getPrefsInstance()
            oldContinue = preferences.continueOnEnd; oldEnd = preferences.onListEnded
            preferences.continueOnEnd = true; preferences.onListEnded = "1"
            scenario.onActivity { it.onPlaylistSelected(songs) }
            await("library playing first song") { holder.playbackSnapshot()?.let { it.song.id == songs[0].id && it.playing } == true }
            val monitor = ins.addMonitor(RaptorRadioActivity::class.java.name, null, false)
            scenario.onActivity { assertTrue(it.findViewById<View>(R.id.library_raptor_radio).performClick()) }
            activity = monitor.waitForActivityWithTimeout(5000) as RaptorRadioActivity
            ins.removeMonitor(monitor)
            val game = activity
            fun run() = game.findViewById<RaptorStageView>(R.id.raptor_game_stage).run
            fun title() = game.findViewById<TextView>(R.id.raptor_game_track).text.toString()
            fun button(id: Int) = game.findViewById<View>(id)
            fun bounds(): Rect { val p=IntArray(2); button(R.id.raptor_game_jump).getLocationOnScreen(p); return Rect(p[0],p[1],p[0]+button(R.id.raptor_game_jump).width,p[1]+button(R.id.raptor_game_jump).height) }
            await("default playback follows without pressing start") { title() == songs[0].title && run().phase == RaptorPhase.RUNNING }
            main { assertEquals(context.getString(R.string.raptor_mode_playback_button), game.findViewById<TextView>(R.id.raptor_game_mode).text.toString()) }
            val controls = main { bounds() }
            val beforeJump = main { holder.playbackSnapshot()!!.positionMs }
            main { button(R.id.raptor_game_jump).performClick(); assertEquals(1, run().jumpsUsed) }
            SystemClock.sleep(300)
            main {
                button(R.id.raptor_game_jump).performClick(); assertEquals(2, run().jumpsUsed)
                button(R.id.raptor_game_jump).performClick(); assertEquals(2, run().jumpsUsed)
                holder.skip(isNext = true)
            }
            await("airborne A to B updates title and keeps running") { title() == songs[1].title && run().phase == RaptorPhase.RUNNING }
            main { assertTrue(holder.playbackSnapshot()!!.playing); assertEquals(controls, bounds()) }
            await("collision countdown on B") { run().phase == RaptorPhase.OVER }
            val collisionPosition = main { holder.playbackSnapshot()!!.positionMs }
            await("B advances during collision countdown (from $collisionPosition)", 2000) {
                val current = holder.playbackSnapshot()!!
                assertTrue("A playback-mode collision must not pause music", current.playing)
                assertEquals(songs[1].id, current.song.id)
                current.positionMs > collisionPosition + 150
            }
            main { holder.skip(isNext = true) }
            await("countdown B to C cancels stale recovery") { title() == songs[2].title && run().phase == RaptorPhase.RUNNING }
            main { holder.skip(isNext = false); holder.skip(isNext = false) }
            await("rapid C to B to A never leaves stale B metadata") { title() == songs[0].title && run().phase == RaptorPhase.RUNNING }
            main { assertEquals(controls, bounds()); holder.seekTo((songs[0].duration - 1500).toInt(), true, true) }
            await("natural completion advances the library to B", 12000) { holder.playbackSnapshot()?.let { it.song.id == songs[1].id && it.playing } == true }
            await("natural completion updates game to B") { title() == songs[1].title && run().phase == RaptorPhase.RUNNING }
            main {
                assertEquals(controls, bounds())
                assertTrue(beforeJump >= 0)
                val strip = game.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos)
                assertEquals(View.INVISIBLE, strip.counter.visibility)
                assertTrue("Real album is shown", descendants(strip).filterIsInstance<TextView>().any { it.text.toString() == albums[1] })
            }
            SystemClock.sleep(200)
            File(context.getExternalFilesDir(null), "playlist-no-photos.png").outputStream().use { ins.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
            // Rename through the visible photo-frame action while following library playback.
            main { game.findViewById<View>(R.id.raptor_game_photos).performClick() }
            await("track actions") { game.supportFragmentManager.findFragmentByTag("raptor-track-actions")?.isAdded == true }
            main {
                val dialog = (game.supportFragmentManager.findFragmentByTag("raptor-track-actions") as RaptorTrackActionsDialog).dialog as androidx.appcompat.app.AlertDialog
                dialog.listView.performItemClick(dialog.listView.getChildAt(0), 0, 0)
            }
            await("rename dialog") { game.supportFragmentManager.findFragmentByTag("raptor-rename")?.isAdded == true }
            val renamePosition = main { holder.playbackSnapshot()!!.positionMs }
            main {
                val dialog = (game.supportFragmentManager.findFragmentByTag("raptor-rename") as RaptorRenameSongDialog).dialog as androidx.appcompat.app.AlertDialog
                descendants(dialog.window!!.decorView).filterIsInstance<android.widget.EditText>().single().setText("夜航的新名字")
                dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).performClick()
            }
            await("rename refreshes game and player labels") { title() == "夜航的新名字" && holder.currentSong?.title == "夜航的新名字" && run().phase == RaptorPhase.RUNNING }
            // Software decoders can return the same/stale position for several reads.
            // Observe advancement instead of assuming a single read after 400ms is fresh.
            await("B advances after rename (from $renamePosition)", 2000) {
                val current = holder.playbackSnapshot()!!
                assertTrue("Renaming must not pause music", current.playing)
                assertEquals(songs[1].id, current.song.id)
                current.positionMs > renamePosition + 150
            }
            assertEquals("夜航的新名字", model.queryForMusic(context.applicationContext as Application)!!.first { it.id == songs[1].id }.title)
            assertEquals(albums[1], model.queryForMusic(context.applicationContext as Application)!!.first { it.id == songs[1].id }.album)
            main { game.finish() }
            activity = null
            await("leaving playback mode keeps playlist alive") { holder.playbackSnapshot()?.playing == true }
        } finally {
            main { activity?.finish(); if (holder.playbackSnapshot()?.playing == true) holder.pauseMediaPlayer() }
            scenario?.close()
            oldContinue?.let { GoPreferences.getPrefsInstance().continueOnEnd = it }
            oldEnd?.let { GoPreferences.getPrefsInstance().onListEnded = it }
            prefs.edit().apply { if (hadMode) putBoolean("playback_mode", previousMode) else remove("playback_mode") }.commit()
            owned.forEach { context.contentResolver.delete(it, null, null) }
            context.getSharedPreferences("song_display_names", Context.MODE_PRIVATE).edit().apply {
                owned.forEach { remove(com.iven.musicplayergo.covers.CoverTarget.Track(it.toString()).id) }
            }.commit()
        }
    }
    private fun descendants(v: View): List<View> = listOf(v) + if (v is android.view.ViewGroup) (0 until v.childCount).flatMap { descendants(v.getChildAt(it)) } else emptyList()
}
