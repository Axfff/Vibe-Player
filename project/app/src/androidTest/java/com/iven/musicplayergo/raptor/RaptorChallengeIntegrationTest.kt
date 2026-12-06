package com.iven.musicplayergo.raptor

import android.content.Context
import android.os.SystemClock
import android.view.View
import android.view.MotionEvent
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.AdapterView
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.R
import com.iven.musicplayergo.game.RuleSet
import org.junit.Assert.*
import org.junit.Test

class RaptorChallengeIntegrationTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val context = ins.targetContext
    private fun views(v: View): List<View> = listOf(v) +
        if (v is ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()
    private fun await(label: String, predicate: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 30000
        do { if (predicate()) return; SystemClock.sleep(50) } while (SystemClock.elapsedRealtime() < deadline)
        throw AssertionError(label)
    }
    @Test fun modeAndRuleSelectionUseTheRealAudioClock() {
        val prefs = context.getSharedPreferences("raptor_radio", Context.MODE_PRIVATE)
        val had = prefs.contains("playback_mode")
        val old = prefs.getBoolean("playback_mode", true)
        prefs.edit().putBoolean("playback_mode", false).commit()
        try {
            ActivityScenario.launch<RaptorRadioActivity>(RaptorRadioActivity.intent(context)).use { scenario ->
                fun onUi(action: (RaptorRadioActivity) -> Unit) = scenario.onActivity { action(it) }
                await("track prepared") { var ready = false; onUi { ready = it.findViewById<View>(R.id.raptor_game_primary).isEnabled }; ready }
                onUi { it.findViewById<View>(R.id.raptor_game_mode).performClick() }
                await("challenge menu") {
                    var chosen = false
                    ins.runOnMainSync {
                        val label = WindowInspector.getGlobalWindowViews().flatMap(::views).filterIsInstance<TextView>()
                            .lastOrNull { it.text.toString() == context.getString(R.string.raptor_mode_challenge) }
                        if (label != null) {
                            var row: View = label
                            while (row.parent is View && row.parent !is AdapterView<*>) row = row.parent as View
                            val parent = row.parent as? AdapterView<*>
                            if (parent != null) chosen = parent.performItemClick(row, parent.getPositionForView(row), 0)
                        }
                    }
                    chosen
                }
                onUi { activity ->
                    assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.raptor_challenge_controls).visibility)
                    activity.findViewById<View>(R.id.raptor_challenge_rule).performClick()
                }
                await("rule dialog") {
                    var chosen = false
                    ins.runOnMainSync {
                        val label = WindowInspector.getGlobalWindowViews().flatMap(::views).filterIsInstance<TextView>()
                            .lastOrNull { it.text.toString() == "Score" }
                        if (label != null) {
                            var row: View = label
                            while (row.parent is View && row.parent !is AdapterView<*>) row = row.parent as View
                            val parent = row.parent as? AdapterView<*>
                            if (parent != null) chosen = parent.performItemClick(row, parent.getPositionForView(row), 0)
                            else chosen = label.performClick()
                        }
                    }
                    chosen
                }
                onUi { activity ->
                    activity.findViewById<View>(R.id.raptor_game_primary).performClick()
                    val run = activity.findViewById<RaptorStageView>(R.id.raptor_game_stage).run
                    assertNotNull(run.challenge)
                    assertEquals(RaptorPhase.RUNNING, run.phase)
                    assertEquals(RuleSet.SCORE, RaptorRadioActivity::class.java.getDeclaredField("challengeRule").apply { isAccessible = true }.get(activity))
                    val jump = activity.findViewById<View>(R.id.raptor_challenge_jump)
                    val now = SystemClock.uptimeMillis()
                    val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 10f, 10f, 0)
                    val up = MotionEvent.obtain(now, now + 50, MotionEvent.ACTION_UP, 10f, 10f, 0)
                    jump.dispatchTouchEvent(down)
                    assertTrue(run.challenge!!.jumping)
                    jump.dispatchTouchEvent(up)
                    down.recycle(); up.recycle()
                    activity.findViewById<View>(R.id.raptor_challenge_guard).performClick()
                    assertTrue(run.challenge!!.guarding)
                }
                await("audio advances game") { var advanced = false; onUi { advanced = it.findViewById<RaptorStageView>(R.id.raptor_game_stage).run.time > .2f }; advanced }
                var paused = 0f
                onUi { activity ->
                    activity.findViewById<View>(R.id.raptor_game_pause).performClick()
                    paused = activity.findViewById<RaptorStageView>(R.id.raptor_game_stage).run.time
                }
                SystemClock.sleep(300)
                onUi { activity ->
                    assertEquals(paused, activity.findViewById<RaptorStageView>(R.id.raptor_game_stage).run.time, .001f)
                    activity.findViewById<View>(R.id.raptor_game_primary).performClick()
                }
                await("audio resumes") { var advanced = false; onUi { advanced = it.findViewById<RaptorStageView>(R.id.raptor_game_stage).run.time > paused + .1f }; advanced }
            }
        } finally {
            prefs.edit().apply { if (had) putBoolean("playback_mode", old) else remove("playback_mode") }.commit()
        }
    }
}
