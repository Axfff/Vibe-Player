package com.iven.musicplayergo.ui

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.graphics.ColorUtils
import androidx.core.widget.ImageViewCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.R
import com.iven.musicplayergo.dialogs.NowPlaying
import com.iven.musicplayergo.regression.RegressionFixture
import com.iven.musicplayergo.utils.Theming
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real widget interaction catches colors applied by playback callbacks, beyond XML defaults. */
@RunWith(AndroidJUnit4::class)
class NowPlayingActionContrastTest {
    @Test fun selectedFavoritesAndRepeatRemainVisible() = withYellowPlayer { fixture, root, surface ->
        fixture.onMain {
            listOf(R.id.np_love, R.id.np_repeat).forEach { id ->
                val button = root.findViewById<ImageView>(id)
                assertTrue(button.performClick())
                val tint = ImageViewCompat.getImageTintList(button)!!.getColorForState(button.drawableState, 0)
                val contrast = ColorUtils.calculateContrast(ColorUtils.compositeColors(tint, surface), surface)
                assertTrue("${root.resources.getResourceEntryName(id)} selected contrast $contrast", contrast >= 3.0)
            }
            assertTrue("Repeat was actually enabled", fixture.holder.isRepeat1X || fixture.holder.isLooping)
        }
    }

    @Test fun draggingPlaybackPositionKeepsTheTimeReadable() = verifyDrag(R.id.np_seek_bar, R.id.np_seek)
    @Test fun draggingVolumeKeepsItsValueReadable() = verifyDrag(R.id.np_volume_seek, R.id.np_volume_value)

    private fun verifyDrag(sliderId: Int, valueId: Int) = withYellowPlayer { fixture, root, surface ->
        fixture.onMain {
            val slider = root.findViewById<SeekBar>(sliderId)
            val label = root.findViewById<TextView>(valueId)
            val initialColor = label.currentTextColor
            val start = SystemClock.uptimeMillis()
            fun touch(action: Int, x: Float, delay: Long) {
                val event = MotionEvent.obtain(start, start + delay, action, x, slider.height / 2f, 0)
                try { assertTrue(slider.dispatchTouchEvent(event)) } finally { event.recycle() }
            }
            touch(MotionEvent.ACTION_DOWN, slider.width * .2f, 0)
            touch(MotionEvent.ACTION_MOVE, slider.width * .7f, 30)
            try {
                assertNotEquals("The actual drag listener changed the label", initialColor, label.currentTextColor)
                val contrast = ColorUtils.calculateContrast(ColorUtils.compositeColors(label.currentTextColor, surface), surface)
                assertTrue("${root.resources.getResourceEntryName(valueId)} during drag contrast $contrast", contrast >= 4.5)
            } finally { touch(MotionEvent.ACTION_UP, slider.width * .7f, 60) }
            assertEquals("Stopping the drag restores its text state", initialColor, label.currentTextColor)
        }
    }

    private fun withYellowPlayer(block: (RegressionFixture, View, Int) -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val prior = AppCompatDelegate.getDefaultNightMode()
        instrumentation.runOnMainSync { AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO) }
        try {
            RegressionFixture.open().use { fixture ->
                fixture.preferences.accent = 12
                fixture.scenario.recreate()
                fixture.await("library ready after accent change") {
                    fixture.onMain { fixture.viewModel.playlistLibraryState.value?.isLoading == false }
                }
                fixture.play("A", "B")
                fixture.expectPlaying("A")
                fixture.onMain { fixture.holder.pauseMediaPlayer() }
                SystemClock.sleep(550) // The existing activity control debounce is 500ms.
                fixture.onActivity { assertTrue(it.findViewById<View>(R.id.playing_song_container).performClick()) }
                var sheet: NowPlaying? = null
                fixture.await("Now Playing controls laid out") {
                    fixture.onActivity { sheet = it.supportFragmentManager.findFragmentByTag(NowPlaying.TAG_MODAL) as? NowPlaying }
                    fixture.onMain { (sheet?.view?.findViewById<View>(R.id.np_play)?.height ?: 0) > 0 }
                }
                val root = sheet!!.requireView()
                block(fixture, root, Theming.resolveColorAttr(root.context, R.attr.main_bg))
            }
        } finally {
            instrumentation.runOnMainSync { AppCompatDelegate.setDefaultNightMode(prior) }
        }
    }
}
