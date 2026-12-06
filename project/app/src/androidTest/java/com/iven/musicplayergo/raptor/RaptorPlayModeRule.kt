package com.iven.musicplayergo.raptor

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.ExternalResource

/** Legacy collision/retry tests explicitly exercise play mode; restore only this key. */
class RaptorPlayModeRule : ExternalResource() {
    private val prefs = InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("raptor_radio", Context.MODE_PRIVATE)
    private var had = false
    private var previous = false
    override fun before() {
        had = prefs.contains("playback_mode")
        previous = prefs.getBoolean("playback_mode", true)
        prefs.edit().putBoolean("playback_mode", false).commit()
    }
    override fun after() {
        prefs.edit().apply { if (had) putBoolean("playback_mode", previous) else remove("playback_mode") }.commit()
    }
}
