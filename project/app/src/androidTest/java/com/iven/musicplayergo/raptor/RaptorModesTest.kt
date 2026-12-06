package com.iven.musicplayergo.raptor

import android.content.Context
import android.media.MediaPlayer
import android.os.SystemClock
import android.view.View
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.AdapterView
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.R
import org.junit.Assert.*
import org.junit.Test

class RaptorModesTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val context = ins.targetContext
    // onActivity waits for an idle display queue, which can miss whole countdowns
    // on a loaded software-rendered emulator. Sample the actual UI thread directly.
    private fun ActivityScenario<RaptorRadioActivity>.onFrame(action: (RaptorRadioActivity) -> Unit) {
        ins.runOnMainSync {
            val game = androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)
                .filterIsInstance<RaptorRadioActivity>().single()
            action(game)
        }
    }
    private fun run(a: RaptorRadioActivity) = a.findViewById<RaptorStageView>(R.id.raptor_game_stage).run
    private fun player(a: RaptorRadioActivity): MediaPlayer {
        val track = RaptorRadioActivity::class.java.getDeclaredField("track").apply { isAccessible = true }.get(a)!!
        val playback = track.javaClass.getDeclaredField("playback").apply { isAccessible = true }.get(track)
        return RaptorPlayback::class.java.getDeclaredField("player").apply { isAccessible = true }.get(playback) as MediaPlayer
    }
    private fun await(s: ActivityScenario<RaptorRadioActivity>, label: String, test: (RaptorRadioActivity) -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 20_000
        do {
            var passed = false
            s.onFrame { passed = test(it) }
            if (passed) return
            SystemClock.sleep(25)
        } while (SystemClock.elapsedRealtime() < deadline)
        throw AssertionError(label)
    }
    private fun mode(s: ActivityScenario<RaptorRadioActivity>, label: Int) {
        s.onFrame { it.findViewById<View>(R.id.raptor_game_mode).performClick() }
        fun views(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()
        await(s, "mode menu appeared") {
            val text = WindowInspector.getGlobalWindowViews().flatMap(::views).filterIsInstance<TextView>()
                .lastOrNull { it.text.toString() == context.getString(label) } ?: return@await false
            var row: View = text
            while (row.parent is View && row.parent !is AdapterView<*>) row = row.parent as View
            val list = row.parent as AdapterView<*>
            assertTrue(list.performItemClick(row, list.getPositionForView(row), 0))
            true
        }
        ins.waitForIdleSync()
    }
    private fun withGame(test: (ActivityScenario<RaptorRadioActivity>) -> Unit) {
        val prefs = context.getSharedPreferences("raptor_radio", Context.MODE_PRIVATE)
        val companionPrefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
        val hadCompanion = companionPrefs.contains(RaptorCompanion.ENABLED)
        val oldCompanion = companionPrefs.getBoolean(RaptorCompanion.ENABLED, false)
        companionPrefs.edit().putBoolean(RaptorCompanion.ENABLED, true).commit()
        val hadMode = prefs.contains("playback_mode")
        val previousMode = prefs.getBoolean("playback_mode", false)
        try {
            ActivityScenario.launch<RaptorRadioActivity>(RaptorRadioActivity.intent(context)).use { s ->
                await(s, "track and album prepared") { it.findViewById<View>(R.id.raptor_game_primary).isEnabled }
                test(s)
            }
        } finally {
            prefs.edit().apply { if (hadMode) putBoolean("playback_mode", previousMode) else remove("playback_mode") }.commit()
            companionPrefs.edit().apply {
                if (hadCompanion) putBoolean(RaptorCompanion.ENABLED, oldCompanion) else remove(RaptorCompanion.ENABLED)
            }.commit()
        }
    }

    @Test fun playbackModeKeepsAudioAndRestartsAtItsCurrentBeatAfterThreeSeconds() = withGame { s ->
        mode(s, R.string.raptor_mode_playback)
        s.recreate()
        await(s, "saved playback mode is restored") {
            it.findViewById<TextView>(R.id.raptor_game_mode).text.toString() == context.getString(R.string.raptor_mode_playback_button) &&
                it.findViewById<View>(R.id.raptor_game_primary).isEnabled
        }
        s.onFrame { it.findViewById<View>(R.id.raptor_game_primary).performClick() }
        await(s, "collision in playback mode") { run(it).phase == RaptorPhase.OVER }
        val collisionAt = SystemClock.elapsedRealtime()
        var position = 0
        s.onFrame { assertTrue(player(it).isPlaying); position = player(it).currentPosition }
        SystemClock.sleep(500)
        s.onFrame {
            assertEquals(RaptorPhase.OVER, run(it).phase)
            assertTrue("The soundtrack advances during recovery: $position -> ${player(it).currentPosition}", player(it).currentPosition > position + 200)
            assertTrue(player(it).isPlaying)
        }
        await(s, "automatic restart") { run(it).phase == RaptorPhase.RUNNING }
        assertTrue("The recovery waits about three seconds", SystemClock.elapsedRealtime() - collisionAt in 2700..4500)
        s.onFrame {
            assertTrue("The new attempt starts at local time zero", run(it).time < .3f)
            assertTrue("The music was not rewound: $position -> ${player(it).currentPosition}", player(it).currentPosition > position)
            assertTrue(player(it).isPlaying)
            it.findViewById<View>(R.id.raptor_game_pause).performClick()
        }
    }

    @Test fun gameModeWaitsForRetryAndRecoveryPauseOrModeSwitchCancelsAutomaticRestart() = withGame { s ->
        mode(s, R.string.raptor_mode_game)
        s.onFrame { it.findViewById<View>(R.id.raptor_game_primary).performClick() }
        await(s, "game-mode collision") { run(it).phase == RaptorPhase.OVER }
        var stoppedAt = 0
        s.onFrame { assertFalse(player(it).isPlaying); stoppedAt = player(it).currentPosition }
        SystemClock.sleep(3300)
        s.onFrame {
            assertEquals(RaptorPhase.OVER, run(it).phase)
            assertEquals(stoppedAt, player(it).currentPosition)
            it.findViewById<View>(R.id.raptor_game_primary).performClick()
            assertEquals(0, run(it).score)
        }
        mode(s, R.string.raptor_mode_playback)
        await(s, "playback-mode collision") { run(it).phase == RaptorPhase.OVER }
        s.onFrame {
            it.findViewById<View>(R.id.raptor_game_pause).performClick()
            assertFalse("Explicit pause stops even a fresh settlement animation",
                it.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos).companion.frameScheduled)
        }
        SystemClock.sleep(3300)
        s.onFrame { assertEquals(RaptorPhase.PAUSED, run(it).phase); assertFalse(player(it).isPlaying) }
        s.moveToState(Lifecycle.State.CREATED)
        s.moveToState(Lifecycle.State.RESUMED)
        await(s, "foreground ready") { it.findViewById<View>(R.id.raptor_game_primary).isEnabled }
        s.onFrame { assertEquals(RaptorPhase.PAUSED, run(it).phase); it.findViewById<View>(R.id.raptor_game_primary).performClick() }
        await(s, "another recovery countdown") { run(it).phase == RaptorPhase.OVER }
        mode(s, R.string.raptor_mode_game)
        SystemClock.sleep(3300)
        s.onFrame { assertEquals(RaptorPhase.OVER, run(it).phase); assertFalse(player(it).isPlaying) }
    }
}
