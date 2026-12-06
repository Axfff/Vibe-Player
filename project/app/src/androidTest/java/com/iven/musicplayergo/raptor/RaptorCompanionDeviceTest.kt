package com.iven.musicplayergo.raptor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.AdapterView
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.preference.PreferenceManager
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.R
import com.iven.musicplayergo.regression.RegressionFixture
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class RaptorCompanionDeviceTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val context = ins.targetContext
    private fun views(view: View): List<View> = listOf(view) + if (view is ViewGroup)
        (0 until view.childCount).flatMap { views(view.getChildAt(it)) } else emptyList()

    private fun openSettings(f: RegressionFixture, game: RaptorRadioActivity) {
        f.onMain { game.findViewById<View>(R.id.raptor_game_mode).performClick() }
        f.await("companion menu") { f.onMain {
            val text = WindowInspector.getGlobalWindowViews().flatMap(::views).filterIsInstance<TextView>()
                .lastOrNull { it.text == context.getString(R.string.raptor_companion_title) } ?: return@onMain false
            var row: View = text
            while (row.parent is View && row.parent !is AdapterView<*>) row = row.parent as View
            val list = row.parent as AdapterView<*>
            list.performItemClick(row, list.getPositionForView(row), 0)
        } }
        f.await("companion dialog") { f.onMain {
            game.supportFragmentManager.findFragmentByTag("raptor-companion-settings")?.isResumed == true
        } }
    }

    private fun shot(name: String) {
        SystemClock.sleep(300)
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            ins.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test fun appSettingsExposeDependentOptInSwitchesWithoutStoppingMusic() {
        RegressionFixture.open().use { f ->
            val preferences = PreferenceManager.getDefaultSharedPreferences(context)
            try {
                f.onActivity { activity ->
                    activity.onPlaylistSelected(f.songs)
                    val index = f.preferences.activeTabs.toList().indexOf(com.iven.musicplayergo.GoConstants.SETTINGS_TAB)
                    activity.findViewById<com.google.android.material.tabs.TabLayout>(R.id.tab_layout).getTabAt(index)!!.select()
                }
                var settings: com.iven.musicplayergo.preferences.PreferencesFragment? = null
                f.await("app settings loaded") {
                    f.onActivity { activity ->
                        settings = activity.supportFragmentManager.fragments.filterIsInstance<com.iven.musicplayergo.preferences.SettingsFragment>()
                            .firstOrNull()?.getPreferencesFragment()
                    }
                    f.onMain { settings?.findPreference<androidx.preference.SwitchPreferenceCompat>(RaptorCompanion.ENABLED) != null }
                }
                f.onMain {
                    val enabled = settings!!.findPreference<androidx.preference.SwitchPreferenceCompat>(RaptorCompanion.ENABLED)!!
                    val alternate = settings!!.findPreference<androidx.preference.SwitchPreferenceCompat>(RaptorCompanion.ALTERNATE)!!
                    assertFalse(enabled.isChecked)
                    assertFalse(alternate.isChecked)
                    assertFalse(alternate.isEnabled)
                    enabled.isChecked = true
                    assertTrue(alternate.isEnabled)
                    alternate.isChecked = true
                    assertTrue(preferences.getBoolean(RaptorCompanion.ENABLED, false))
                    assertTrue(preferences.getBoolean(RaptorCompanion.ALTERNATE, false))
                    assertTrue(f.holder.isPlaying)
                    enabled.isChecked = false
                    assertFalse(alternate.isEnabled)
                    assertTrue(f.holder.isPlaying)
                }
            } finally {
                preferences.edit().remove(RaptorCompanion.ENABLED).remove(RaptorCompanion.ALTERNATE).commit()
            }
        }
    }

    @Test fun normalLibraryEntrySettingsPersistAndNeverInterruptPlaylistPlayback() {
        RegressionFixture.open().use { f ->
            val preferences = PreferenceManager.getDefaultSharedPreferences(context)
            val mode = context.getSharedPreferences("raptor_radio", 0)
            val oldMode = mode.getBoolean("playback_mode", true)
            val oldBest = mode.getInt("best_score", 0)
            mode.edit().putBoolean("playback_mode", true).putInt("best_score", 0).commit()
            var game: RaptorRadioActivity? = null
            try {
                f.onActivity { it.onPlaylistSelected(f.songs) }
                f.await("library playing") { f.onMain { f.holder.playbackSnapshot()?.playing == true } }
                val monitor = ins.addMonitor(RaptorRadioActivity::class.java.name, null, false)
                try {
                    f.onActivity { it.findViewById<View>(R.id.library_raptor_radio).performClick() }
                    game = monitor.waitForActivityWithTimeout(5000) as RaptorRadioActivity
                } finally { ins.removeMonitor(monitor) }
                val g = game!!
                val strip = g.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos)
                f.await("analysis prepared") { f.onMain { g.findViewById<RaptorStageView>(R.id.raptor_game_stage).run.phase == RaptorPhase.RUNNING } }
                assertFalse(preferences.getBoolean(RaptorCompanion.ENABLED, false))
                assertFalse(preferences.getBoolean(RaptorCompanion.ALTERNATE, false))
                val initial = f.onMain { f.holder.playbackSnapshot()!! }
                openSettings(f, g)
                f.onMain {
                    val dialog = (g.supportFragmentManager.findFragmentByTag("raptor-companion-settings") as RaptorCompanionSettingsDialog).requireDialog()
                    val enabled = dialog.findViewById<SwitchCompat>(R.id.raptor_companion_enabled)
                    val alternate = dialog.findViewById<SwitchCompat>(R.id.raptor_companion_alternate)
                    assertFalse(alternate.isEnabled)
                    enabled.performClick()
                    assertTrue(alternate.isEnabled)
                    assertFalse(alternate.isChecked)
                    alternate.performClick()
                    assertTrue(preferences.getBoolean(RaptorCompanion.ALTERNATE, false))
                    alternate.performClick()
                    (dialog as androidx.appcompat.app.AlertDialog).getButton(-1).performClick()
                }
                f.await("full companion without photos") { f.onMain { strip.companionPlacement == CompanionPlacement.FULL } }
                // UI changes can finish before MediaPlayer publishes another clock sample.
                // Require observed progress within a bounded interval; never tolerate a pause or skip.
                f.await("same song advances after companion settings (from ${initial.positionMs})", 2000) { f.onMain {
                    val current = f.holder.playbackSnapshot()!!
                    assertTrue("Companion settings must not pause playback", current.playing)
                    assertEquals(initial.song.id, current.song.id)
                    current.positionMs > initial.positionMs
                } }
                f.onMain {
                    val current = f.holder.playbackSnapshot()!!
                    assertTrue(current.playing)
                    assertEquals(initial.song.id, current.song.id)
                    assertEquals(initial.song.album, strip.album.text.toString())
                    assertEquals(View.INVISIBLE, strip.counter.visibility)
                    assertEquals(View.INVISIBLE, strip.progress.visibility)
                    assertTrue(g.findViewById<View>(R.id.raptor_game_jump).left > g.findViewById<View>(R.id.raptor_game_mute).left)
                }
                shot("companion-no-photos")
                f.await("actual collision and new record", 15000) { f.onMain {
                    g.findViewById<RaptorStageView>(R.id.raptor_game_stage).run.phase == RaptorPhase.OVER &&
                        strip.companion.pose == CompanionPose.CELEBRATE
                } }
                shot("companion-new-record")
                f.await("automatic retry clears result pose", 8000) { f.onMain {
                    g.findViewById<RaptorStageView>(R.id.raptor_game_stage).run.phase == RaptorPhase.RUNNING &&
                        strip.companion.pose !in listOf(CompanionPose.CELEBRATE, CompanionPose.ENCOURAGE)
                } }
                f.onMain { g.findViewById<View>(R.id.raptor_game_pause).performClick() }
                f.await("pause stops companion callbacks") { f.onMain { !strip.companion.frameScheduled && !f.holder.isPlaying } }
                f.onMain { g.findViewById<View>(R.id.raptor_game_primary).performClick() }
                // Track changes use the existing player, retaining the companion preference.
                f.onMain { f.holder.skip(true) }
                f.await("next track in the same playlist", 30000) { f.onMain {
                    f.holder.playbackSnapshot()?.song?.id != initial.song.id &&
                        g.findViewById<TextView>(R.id.raptor_game_track).text.toString() == f.holder.playbackSnapshot()?.song?.title
                } }
                f.onMain { assertTrue(f.holder.isPlaying); assertEquals(CompanionPlacement.FULL, strip.companionPlacement) }
                f.onMain { g.finish() }; game = null
                f.await("detached companion stops callbacks") { f.onMain { !strip.companion.frameScheduled } }
                mode.edit().putInt("best_score", Int.MAX_VALUE).commit()
                val reopened = ins.addMonitor(RaptorRadioActivity::class.java.name, null, false)
                val second = try {
                    f.onActivity { it.findViewById<View>(R.id.library_raptor_radio).performClick() }
                    reopened.waitForActivityWithTimeout(5000) as RaptorRadioActivity
                } finally { ins.removeMonitor(reopened) }
                game = second
                f.await("persisted after reopening") { f.onMain {
                    second.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos).companionPlacement == CompanionPlacement.FULL
                } }
                f.await("actual collision encourages without claiming a record", 20000) { f.onMain {
                    second.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos).companion.pose == CompanionPose.ENCOURAGE
                } }
                shot("companion-encouragement")
                openSettings(f, second)
                f.onMain {
                    val dialog = (second.supportFragmentManager.findFragmentByTag("raptor-companion-settings") as RaptorCompanionSettingsDialog).requireDialog()
                    assertTrue(dialog.findViewById<SwitchCompat>(R.id.raptor_companion_enabled).isChecked)
                    dialog.findViewById<SwitchCompat>(R.id.raptor_companion_enabled).performClick()
                    (dialog as androidx.appcompat.app.AlertDialog).getButton(-1).performClick()
                }
                f.await("off restores album") { f.onMain {
                    second.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos).companionPlacement == CompanionPlacement.OFF
                } }
                f.onMain { assertTrue(f.holder.isPlaying) }
            } finally {
                f.onMain { game?.finish() }
                preferences.edit().remove(RaptorCompanion.ENABLED).remove(RaptorCompanion.ALTERNATE).commit()
                mode.edit().putBoolean("playback_mode", oldMode).putInt("best_score", oldBest).commit()
            }
        }
    }

    @Test fun photoLayersAllScenesAlternationReducedMotionAndLazyFallbackKeepGeometryAndColors() = ins.runOnMainSync {
        val strip = RaptorPhotoStrip(context)
        val photo = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFFED4567.toInt()) }
        val photos = List(5) { photo }
        fun layout() {
            strip.measure(View.MeasureSpec.makeMeasureSpec(984, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(576, View.MeasureSpec.EXACTLY))
            strip.layout(0, 0, 984, 576)
            val bitmap = Bitmap.createBitmap(984, 576, Bitmap.Config.ARGB_8888)
            strip.draw(Canvas(bitmap)); bitmap.recycle()
        }
        fun companion(time: Double, scene: String = "neutral", alternate: Boolean = false, motion: Boolean = true,
                      enabled: Boolean = true, result: CompanionPose? = null) {
            strip.presentCompanion(enabled, alternate, RaptorSignal(scene, .8f), time, true, motion, result, true)
            layout()
        }
        strip.bind(photos, "Actual album")
        for ((index, scene) in listOf("drift", "groove", "surge", "neutral").withIndex()) {
            strip.present(index, scene, false)
            companion(index.toDouble(), scene)
            assertEquals(CompanionPlacement.CORNER, strip.companionPlacement)
            assertEquals(CompanionPose.values()[index], strip.companion.pose)
            assertEquals("${index + 1}/5", strip.counter.text.toString())
            assertNull(strip.image.colorFilter)
            assertEquals(0xFFED4567.toInt(), (strip.image.drawable as android.graphics.drawable.BitmapDrawable).bitmap.getPixel(0, 0))
        }
        strip.present(4, "neutral", false)
        val frameHeight = (strip.image.parent as View).height
        companion(7.9, alternate = true)
        assertEquals(CompanionPlacement.PHOTO, strip.companionPlacement)
        companion(8.0, alternate = true)
        assertEquals(CompanionPlacement.FULL, strip.companionPlacement)
        assertEquals("5/5", strip.counter.text.toString())
        assertEquals(View.GONE, strip.image.visibility)
        assertEquals("Actual album", strip.album.text.toString())
        companion(9.0, alternate = true, motion = false)
        assertEquals(CompanionPlacement.CORNER, strip.companionPlacement)
        assertFalse(strip.companion.frameScheduled)
        for (pose in listOf(CompanionPose.CELEBRATE, CompanionPose.ENCOURAGE)) {
            companion(9.0, alternate = true, result = pose)
            assertEquals(pose, strip.companion.pose)
            assertEquals(CompanionPlacement.CORNER, strip.companionPlacement)
        }
        companion(12.0, enabled = false)
        assertEquals(CompanionPlacement.OFF, strip.companionPlacement)
        assertEquals(View.VISIBLE, strip.image.visibility)
        assertEquals(frameHeight, (strip.image.parent as View).height)
        strip.bind(emptyList(), "Actual album")
        companion(0.0)
        assertEquals(CompanionPlacement.FULL, strip.companionPlacement)
        assertEquals(View.INVISIBLE, strip.counter.visibility)
        // Lazy session photos are available even when the eager bitmap list is empty.
        strip.showPhoto(photo, 0, 5, false)
        assertEquals(CompanionPlacement.CORNER, strip.companionPlacement)
        assertEquals("1/5", strip.counter.text.toString())
        strip.bind(emptyList(), null)
        companion(0.0)
        assertEquals(context.getString(R.string.raptor_unknown_album), strip.album.text.toString())
        companion(0.0, enabled = false)
        assertEquals(View.VISIBLE, strip.album.visibility)
        strip.suspendCompanion()
        assertFalse(strip.companion.frameScheduled)
        photo.recycle()
    }
}
