package com.iven.musicplayergo.raptor

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.preference.PreferenceManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.R
import com.iven.musicplayergo.covers.CoverTarget
import com.iven.musicplayergo.dialogs.NowPlaying
import com.iven.musicplayergo.extensions.toContentUri
import com.iven.musicplayergo.regression.RegressionFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Cross-feature acceptance: use the refreshed player, visible shortcut and the same queue. */
@RunWith(AndroidJUnit4::class)
class RaptorRefreshedPlayerTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test fun refreshedPlayerAndVisibleRaptorShortcutSharePlaybackAndCompanion() {
        RegressionFixture.open().use { fixture ->
            val preferences = PreferenceManager.getDefaultSharedPreferences(fixture.context)
            val mode = fixture.context.getSharedPreferences("raptor_radio", 0)
            val originalMode = mode.all["playback_mode"] as? Boolean
            val names = fixture.context.getSharedPreferences("song_display_names", 0)
            val nameKey = CoverTarget.Track(fixture.tracks.getValue("B").id!!.toContentUri().toString()).id
            val originalName = names.getString(nameKey, null)
            var game: RaptorRadioActivity? = null
            try {
                preferences.edit().putBoolean(RaptorCompanion.ENABLED, true)
                    .putBoolean(RaptorCompanion.ALTERNATE, false).commit()
                mode.edit().remove("playback_mode").commit()
                fixture.play("A", "B")
                fixture.expectPlaying("A")
                val sheet = openNowPlaying(fixture)
                screenshot("integrated-now-playing")
                fixture.onMain { sheet.requireView().findViewById<View>(R.id.np_skip_next).performClick() }
                fixture.expectPlaying("B")
                fixture.onMain {
                    assertEquals(fixture.tracks.getValue("B").title,
                        sheet.requireView().findViewById<TextView>(R.id.np_song).text.toString())
                    sheet.dismiss()
                }
                fixture.await("sheet dismissed") { fixture.onMain { !sheet.isAdded } }
                val before = fixture.onMain { fixture.holder.playbackSnapshot()!! }
                val visible = Rect()
                fixture.onActivity { activity ->
                    val shortcut = activity.findViewById<View>(R.id.library_raptor_radio)
                    assertTrue("Raptor shortcut visible without horizontal scrolling", shortcut.getGlobalVisibleRect(visible))
                    assertEquals("Whole shortcut touch area visible", shortcut.width, visible.width())
                    assertTrue("48dp touch height", visible.height() >= 48 * activity.resources.displayMetrics.density)
                }
                screenshot("integrated-library")
                val monitor = instrumentation.addMonitor(RaptorRadioActivity::class.java.name, null, false)
                try {
                    val downTime = SystemClock.uptimeMillis()
                    for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                        val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action,
                            visible.exactCenterX(), visible.exactCenterY(), 0)
                        try { instrumentation.sendPointerSync(event) } finally { event.recycle() }
                    }
                    game = checkNotNull(monitor.waitForActivityWithTimeout(5000)) as RaptorRadioActivity
                } finally { instrumentation.removeMonitor(monitor) }
                val active = game!!
                fixture.await("Raptor running on library track", 30000) { fixture.onMain {
                    active.findViewById<RaptorStageView>(R.id.raptor_game_stage).run.phase == RaptorPhase.RUNNING &&
                        active.findViewById<TextView>(R.id.raptor_game_track).text.toString() == before.song.title
                } }
                fixture.onMain {
                    val after = fixture.holder.playbackSnapshot()!!
                    assertTrue("Library audio remains playing", after.playing)
                    assertEquals(before.song.id, after.song.id)
                    assertTrue("Player position advances across entry", after.positionMs > before.positionMs)
                    val strip = active.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos)
                    assertEquals("Song photos and rename. Tap to open.", strip.contentDescription.toString())
                    assertEquals(CompanionPlacement.FULL, strip.companionPlacement)
                    assertEquals(before.song.album, strip.album.text.toString())
                    assertTrue(mode.getBoolean("playback_mode", true))
                    val jump = active.findViewById<View>(R.id.raptor_game_jump)
                    assertTrue(jump.left > active.findViewById<View>(R.id.raptor_game_mute).left)
                    assertTrue(jump.left > active.findViewById<View>(R.id.raptor_game_pause).left)
                }
                screenshot("integrated-raptor-companion")
                val originalPlayer = fixture.onMain { fixture.player }
                val renamePosition = fixture.onMain { originalPlayer.currentPosition }
                fixture.onMain { active.findViewById<View>(R.id.raptor_game_photos).performClick() }
                fixture.await("track actions visible") { fixture.onMain {
                    active.supportFragmentManager.findFragmentByTag("raptor-track-actions")?.isAdded == true
                } }
                fixture.onMain {
                    val actions = active.supportFragmentManager.findFragmentByTag("raptor-track-actions") as RaptorTrackActionsDialog
                    val dialog = actions.requireDialog() as AlertDialog
                    assertEquals("Rename song", dialog.listView.adapter.getItem(0).toString())
                    assertEquals("Choose song photos", dialog.listView.adapter.getItem(1).toString())
                    assertEquals("AI photo recommendations", dialog.listView.adapter.getItem(2).toString())
                    dialog.listView.performItemClick(null, 0, 0)
                }
                fixture.await("rename dialog visible") { fixture.onMain {
                    active.supportFragmentManager.findFragmentByTag("raptor-rename")?.isAdded == true
                } }
                fixture.await("music advances while rename dialog is open") { fixture.onMain {
                    assertTrue("Opening rename keeps playback running", originalPlayer.isPlaying)
                    originalPlayer.currentPosition > renamePosition + 100
                } }
                val renamed = "Integration renamed B"
                fixture.onMain {
                    val dialog = (active.supportFragmentManager.findFragmentByTag("raptor-rename") as RaptorRenameSongDialog)
                        .requireDialog() as AlertDialog
                    val inputs = arrayListOf<View>()
                    dialog.window!!.decorView.findViewsWithText(inputs, before.song.title, View.FIND_VIEWS_WITH_TEXT)
                    val input = inputs.filterIsInstance<EditText>().single()
                    assertEquals("Save", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
                    input.setText("")
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
                    assertEquals("Enter a song name", input.error.toString())
                    input.setText(renamed)
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()
                }
                fixture.expectPlaying("B")
                fixture.onMain {
                    assertEquals(renamed, fixture.holder.currentSong?.title)
                    assertEquals(before.song.album, fixture.holder.currentSong?.album)
                }
                fixture.onMain { active.finish() }
                game = null
                fixture.expectPlaying("B")
                fixture.onMain {
                    assertSame("Renaming retains the active player", originalPlayer, fixture.player)
                    assertTrue("Renaming must not restart the song", fixture.player.currentPosition >= renamePosition)
                }
                fixture.onActivity {
                    assertEquals("The mini player reflects the name saved in Raptor", renamed,
                        it.findViewById<TextView>(R.id.playing_song).text.toString())
                }
                val returned = openNowPlaying(fixture)
                fixture.onMain {
                    assertEquals(renamed, returned.requireView().findViewById<TextView>(R.id.np_song).text.toString())
                    assertTrue(fixture.holder.isPlaying)
                    assertTrue(preferences.getBoolean(RaptorCompanion.ENABLED, false))
                }
                screenshot("integrated-return-to-player")
            } finally {
                game?.let { active -> fixture.onMain { active.finish() } }
                preferences.edit().remove(RaptorCompanion.ENABLED).remove(RaptorCompanion.ALTERNATE).commit()
                names.edit().apply {
                    if (originalName == null) remove(nameKey) else putString(nameKey, originalName)
                }.commit()
                mode.edit().apply {
                    if (originalMode == null) remove("playback_mode") else putBoolean("playback_mode", originalMode)
                }.commit()
            }
        }
    }

    private fun openNowPlaying(fixture: RegressionFixture): NowPlaying {
        SystemClock.sleep(550) // MainActivity's existing shared control debounce.
        fixture.onActivity { assertTrue(it.findViewById<View>(R.id.playing_song_container).performClick()) }
        var sheet: NowPlaying? = null
        fixture.await("refreshed Now Playing visible") {
            fixture.onActivity { sheet = it.supportFragmentManager.findFragmentByTag(NowPlaying.TAG_MODAL) as? NowPlaying }
            fixture.onMain { (sheet?.view?.findViewById<View>(R.id.np_play)?.height ?: 0) > 0 }
        }
        return sheet!!
    }

    private fun screenshot(name: String) {
        instrumentation.waitForIdleSync()
        // Fragment removal can precede the compositor presenting the uncovered library.
        SystemClock.sleep(250)
        val bitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            val directory = File(instrumentation.targetContext.getExternalFilesDir(null), "ui-raptor-integration").apply { mkdirs() }
            File(directory, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally { bitmap.recycle() }
    }
}
