package com.iven.musicplayergo.ui

import android.content.res.Configuration
import android.os.SystemClock
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.CompoundButton
import android.widget.ImageButton
import android.widget.ImageView
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.widget.CompoundButtonCompat
import androidx.core.widget.ImageViewCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.R
import com.iven.musicplayergo.dialogs.NowPlaying
import com.iven.musicplayergo.regression.RegressionFixture
import com.iven.musicplayergo.ui.themed
import com.iven.musicplayergo.utils.Theming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Now Playing: reading order, touch targets and what screen readers hear. */
@RunWith(AndroidJUnit4::class)
class NowPlayingLayoutTest {

    @Test
    fun nowPlayingReadsCoverTitleProgressTransportThenActions() {
        RegressionFixture.open().use { fixture ->
            val sheet = openNowPlaying(fixture)
            fixture.onMain {
                fun view(id: Int) = sheet.requireView().findViewById<View>(id)
                val minTouch = fixture.context.dp(48)
                assertNotEquals("Rewind and fast-forward are announced differently",
                    view(R.id.np_fast_rewind).contentDescription.toString(), view(R.id.np_fast_forward).contentDescription.toString())
                listOf(
                    R.id.np_fast_rewind, R.id.np_skip_prev, R.id.np_play, R.id.np_skip_next, R.id.np_fast_forward,
                    R.id.np_playback_speed, R.id.np_save_time, R.id.np_equalizer, R.id.np_love, R.id.np_repeat, R.id.np_pause_on_end
                ).map(::view).forEach { control ->
                    assertTrue("Labelled control", !control.contentDescription.isNullOrBlank())
                    assertTrue("Touch height ${control.height}px", control.height >= minTouch)
                    assertTrue("Touch width ${control.width}px", control.width >= minTouch)
                }
                if (!Theming.isDeviceLand(fixture.context.resources)) {
                    val order = listOf(R.id.np_cover, R.id.np_song, R.id.np_seek_bar, R.id.np_play, R.id.np_love).map { view(it).screenTop() }
                    assertEquals("Cover, title, progress, transport, actions from top to bottom", order.sorted(), order)
                    listOf(R.id.np_fast_rewind, R.id.np_skip_prev, R.id.np_skip_next, R.id.np_fast_forward).forEach {
                        assertTrue("Play is the largest transport control", view(R.id.np_play).height > view(it).height)
                    }
                }
            }
        }
    }

    @Test
    fun tabletPortraitKeepsALargeCover() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val tablet = Configuration(target.resources.configuration).apply {
            screenLayout = (screenLayout and Configuration.SCREENLAYOUT_SIZE_MASK.inv()) or Configuration.SCREENLAYOUT_SIZE_XLARGE
            orientation = Configuration.ORIENTATION_PORTRAIT
            screenWidthDp = 800
            screenHeightDp = 1232
            smallestScreenWidthDp = 800
        }
        val resources = target.createConfigurationContext(tablet).resources
        // NowPlaying multiplies the laid-out base size by cover_ratio at runtime.
        val coverDp = resources.getDimension(R.dimen.np_cover_base) / resources.displayMetrics.density *
            ResourcesCompat.getFloat(resources, R.dimen.cover_ratio)
        assertTrue("Tablet portrait cover is ${coverDp}dp", coverDp >= 240f)
    }

    private fun openNowPlaying(fixture: RegressionFixture): NowPlaying {
        fixture.play("A", "B")
        fixture.expectPlaying("A")
        // The activity's controls share a 500 ms click debounce.
        SystemClock.sleep(550)
        fixture.onActivity { assertTrue(it.findViewById<View>(R.id.playing_song_container).performClick()) }
        fixture.await("Now Playing laid out") {
            fixture.onMain { nowPlaying(fixture)?.view?.findViewById<View>(R.id.np_play)?.height ?: 0 > 0 }
        }
        return nowPlaying(fixture)!!
    }

    private fun nowPlaying(fixture: RegressionFixture): NowPlaying? {
        var sheet: NowPlaying? = null
        fixture.onActivity { sheet = it.supportFragmentManager.findFragmentByTag(NowPlaying.TAG_MODAL) as? NowPlaying }
        return sheet
    }

    @Test
    fun landscapeControlsAreNamedAndTouchable() = themed(landscape = true) { context ->
        val sheet = context.inflate(R.layout.now_playing)
        fun view(id: Int) = sheet.findViewById<View>(id)
        listOf(R.id.np_playback_speed, R.id.np_save_time, R.id.np_equalizer, R.id.np_love, R.id.np_repeat).forEach {
            assertTrue("48dp action", view(it).minimumWidth >= context.dp(48) && view(it).minimumHeight >= context.dp(48))
        }
        assertTrue("Rewind is as tall as the other transport buttons", view(R.id.np_fast_rewind).paddingTop >= context.dp(12))
        assertNotEquals(view(R.id.np_fast_rewind).contentDescription, view(R.id.np_fast_forward).contentDescription)
        assertTrue("Progress has a name", !view(R.id.np_seek_bar).contentDescription.isNullOrBlank())
        assertTrue("Volume has a name", !view(R.id.np_volume_seek).contentDescription.isNullOrBlank())
        listOf(R.id.np_seek_bar, R.id.np_volume_seek).forEach {
            assertTrue("48dp slider", view(it).minimumHeight >= context.dp(48))
        }
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, view(R.id.np_volume).importantForAccessibility)
        assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, view(R.id.np_cover).importantForAccessibility)
    }

    @Test
    fun titleBlockReadsTheTrackAndOpensDetails() {
        RegressionFixture.open().use { fixture ->
            val sheet = openNowPlaying(fixture)
            fixture.onMain {
                val title = sheet.requireView().findViewById<View>(R.id.np_playing_song_container)
                assertTrue("Track text is spoken", title.contentDescription.isNullOrEmpty())
                @Suppress("DEPRECATION") val info = AccessibilityNodeInfo.obtain()
                title.onInitializeAccessibilityNodeInfo(info)
                assertEquals(fixture.context.getString(R.string.open_details_fragment),
                    info.actionList.first { it.id == AccessibilityNodeInfo.ACTION_CLICK }.label?.toString())
            }
        }
    }

    @Test
    fun togglesThatAreOffStayVisible() {
        RegressionFixture.open().use { fixture ->
            val sheet = openNowPlaying(fixture)
            fixture.onMain {
                val root = sheet.requireView()
                val background = Theming.resolveColorAttr(root.context, R.attr.main_bg)
                // Favourite and repeat start off; controls need 3:1 against the sheet.
                listOf(R.id.np_love, R.id.np_repeat).forEach { id ->
                    val tint = ImageViewCompat.getImageTintList(root.findViewById<ImageView>(id))!!.defaultColor
                    assertTrue("Off toggle contrast", ColorUtils.calculateContrast(ColorUtils.compositeColors(tint, background), background) >= 3.0)
                }
                // Continue on end is a check box: its tint list's unchecked colour is the one drawn.
                val pauseOnEnd = root.findViewById<CompoundButton>(R.id.np_pause_on_end)
                val off = CompoundButtonCompat.getButtonTintList(pauseOnEnd)!!.getColorForState(intArrayOf(android.R.attr.state_enabled), 0)
                assertTrue("Off continue-on-end contrast", ColorUtils.calculateContrast(ColorUtils.compositeColors(off, background), background) >= 3.0)
            }
        }
    }
}
