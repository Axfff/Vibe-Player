package com.iven.musicplayergo.discovery

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.preference.PreferenceManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.R
import com.iven.musicplayergo.dialogs.NowPlaying
import com.iven.musicplayergo.raptor.RaptorCompanion
import com.iven.musicplayergo.raptor.RaptorRadioActivity
import com.iven.musicplayergo.regression.RegressionFixture
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Normal library entry and real local playback; catalog rows are controlled HTTP fixtures. */
@RunWith(AndroidJUnit4::class)
class DiscoveryRefreshedPlayerTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    @Test fun discoverySearchSaveAndReturnKeepTheRefreshedPlayerAndCompanion() {
        DiscoveryFixtureServer().use { server -> RegressionFixture.open().use { f ->
            val settings = f.context.getSharedPreferences("discovery-settings", 0)
            val previousSettings = settings.all
            val collection = File(f.context.noBackupFilesDir, "discovery-collection-v1.json")
            val previousCollection = collection.takeIf { it.exists() }?.readBytes()
            val preferences = PreferenceManager.getDefaultSharedPreferences(f.context)
            val mode = f.context.getSharedPreferences("raptor_radio", 0)
            val previousMode = mode.all["playback_mode"] as? Boolean
            var discovery: DiscoveryActivity? = null
            var raptor: RaptorRadioActivity? = null
            try {
                collection.delete()
                settings.edit().clear().putString("endpoint", server.endpoint).putBoolean("custom_service", true).commit()
                preferences.edit().putBoolean(RaptorCompanion.ENABLED, true).commit()
                mode.edit().remove("playback_mode").commit()
                f.play("A", "B")
                f.expectPlaying("A")
                f.await("natural playback before navigation", 15_000) { f.onMain { f.player.currentPosition >= 5_000 } }
                val player = f.player
                val before = f.onMain { player.currentPosition }
                val monitor = instrumentation.addMonitor(DiscoveryActivity::class.java.name, null, false)
                try {
                    touchShortcut(f, R.id.library_discovery)
                    discovery = instrumentation.waitForMonitorWithTimeout(monitor, 5_000) as? DiscoveryActivity
                } finally { instrumentation.removeMonitor(monitor) }
                val activity = checkNotNull(discovery)
                f.onMain {
                    activity.window.setLayout((360 * activity.resources.displayMetrics.density).toInt(),
                        (640 * activity.resources.displayMetrics.density).toInt())
                }
                f.await("mobile Discovery form laid out") { f.onMain {
                    activity.findViewById<View>(R.id.discovery_search).height > 0 && !activity.model.busy
                } }
                screenshot("discovery-form")
                f.onMain {
                    val search = activity.findViewById<View>(R.id.discovery_search)
                    val rect = Rect()
                    assertTrue(search.getGlobalVisibleRect(rect))
                    assertEquals("Search stays fully visible at 360x640dp", search.height, rect.height())
                    assertFalse(activity.findViewById<View>(R.id.discovery_options).isShown)
                    activity.findViewById<EditText>(R.id.discovery_query).setText("piano")
                    activity.findViewById<CheckBox>(R.id.discovery_confirm).isChecked = true
                    assertTrue(search.isEnabled)
                    search.performClick()
                }
                f.await("Discovery results shown") { f.onMain {
                    activity.findViewById<LinearLayout>(R.id.discovery_results).childCount > 0 && !activity.model.busy
                } }
                f.onMain {
                    val row = activity.findViewById<LinearLayout>(R.id.discovery_results).getChildAt(0)
                    assertTrue(row.findViewById<View>(R.id.discovery_track_save).performClick())
                    assertEquals("123", activity.model.collection.saved.single().track.ref.id)
                    assertSame(player, f.player)
                    assertTrue(player.isPlaying)
                    assertEquals(f.tracks.getValue("A").id, f.holder.currentSong?.id)
                    assertTrue("Discovery cannot rewind local music", player.currentPosition >= before - 300)
                }
                screenshot("discovery-results")
                val onDiscovery = f.onMain { player.currentPosition }
                f.await("music advances while results are visible", 2_000) { f.onMain {
                    assertTrue(player.isPlaying)
                    player.currentPosition > onDiscovery + 100
                } }
                f.onMain { activity.onBackPressedDispatcher.onBackPressed(); activity.onBackPressedDispatcher.onBackPressed() }
                f.await("Discovery finished through Back") { f.onMain { activity.isDestroyed } }
                discovery = null
                f.onActivity { it.findViewById<View>(R.id.playing_song_container).performClick() }
                var sheet: NowPlaying? = null
                f.await("refreshed Now Playing restored") {
                    f.onActivity { sheet = it.supportFragmentManager.findFragmentByTag(NowPlaying.TAG_MODAL) as? NowPlaying }
                    f.onMain { sheet?.view?.findViewById<TextView>(R.id.np_song)?.text?.toString() == f.tracks.getValue("A").title }
                }
                screenshot("discovery-return-player")
                f.onMain { assertSame(player, f.player); sheet!!.dismiss() }
                f.await("player sheet closed") { f.onMain { !sheet!!.isAdded } }
                val gameMonitor = instrumentation.addMonitor(RaptorRadioActivity::class.java.name, null, false)
                try {
                    touchShortcut(f, R.id.library_raptor_radio)
                    raptor = instrumentation.waitForMonitorWithTimeout(gameMonitor, 5_000) as? RaptorRadioActivity
                } finally { instrumentation.removeMonitor(gameMonitor) }
                val game = checkNotNull(raptor)
                f.await("Raptor uses same active song") { f.onMain {
                    game.findViewById<TextView>(R.id.raptor_game_track).text.toString() == f.holder.currentSong?.title
                } }
                f.onMain {
                    assertSame(player, f.player)
                    assertTrue(player.isPlaying)
                    assertTrue(preferences.getBoolean(RaptorCompanion.ENABLED, false))
                    assertEquals(game.getString(R.string.raptor_mode_playback_button), game.findViewById<TextView>(R.id.raptor_game_mode).text.toString())
                }
            } finally {
                f.onMain { discovery?.finish(); raptor?.finish() }
                settings.edit().clear().apply {
                    previousSettings.forEach { (key, value) -> when(value) { is String -> putString(key, value); is Boolean -> putBoolean(key, value) } }
                }.commit()
                if (previousCollection == null) collection.delete() else collection.writeBytes(previousCollection)
                preferences.edit().remove(RaptorCompanion.ENABLED).commit()
                mode.edit().apply { if (previousMode == null) remove("playback_mode") else putBoolean("playback_mode", previousMode) }.commit()
            }
        } }
    }

    private fun touchShortcut(f: RegressionFixture, id: Int) {
        val rect = Rect()
        f.onActivity { activity -> activity.findViewById<View>(id).let {
            it.requestRectangleOnScreen(Rect(0, 0, it.width, it.height), true)
        } }
        f.await("entire library shortcut visible") {
            var visible = false
            f.onActivity { activity -> activity.findViewById<View>(id).let {
                visible = it.getGlobalVisibleRect(rect) && rect.width() == it.width && rect.height() == it.height
            } }
            visible
        }
        val now = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            MotionEvent.obtain(now, SystemClock.uptimeMillis(), action, rect.exactCenterX(), rect.exactCenterY(), 0).let {
                try { instrumentation.sendPointerSync(it) } finally { it.recycle() }
            }
        }
    }

    private fun screenshot(name: String) {
        instrumentation.waitForIdleSync()
        SystemClock.sleep(250)
        val image = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            val directory = File(instrumentation.targetContext.getExternalFilesDir(null), "discovery-ui-integration").apply { mkdirs() }
            File(directory, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally { image.recycle() }
    }
}
