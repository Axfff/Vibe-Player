package com.iven.musicplayergo.ui

import android.view.View
import android.view.ViewGroup
import androidx.core.view.children
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iven.musicplayergo.R
import com.iven.musicplayergo.regression.RegressionFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The always-visible library chrome: shortcut row, bottom tabs and mini player. */
@RunWith(AndroidJUnit4::class)
class LibraryChromeTest {

    @Test
    fun shortcutsShareOneCompactRowOfTouchableControls() {
        RegressionFixture.open().use { fixture ->
            fixture.onActivity { activity ->
                val minTouch = activity.dp(48)
                // Found through their row, so the check holds whichever shortcuts a branch keeps.
                val shortcuts = activity.findViewById<ViewGroup>(R.id.library_action_buttons).children.toList()
                assertTrue("Shortcuts present", shortcuts.size >= 3)
                assertEquals("One row of shortcuts", 1, shortcuts.map { it.top }.distinct().size)
                shortcuts.forEach {
                    assertTrue("Shortcut touch height", it.height >= minTouch)
                    assertTrue("Shortcut does something", it.hasOnClickListeners())
                }
                val header = activity.findViewById<View>(R.id.library_actions)
                assertTrue("Compact header: ${header.height}px", header.height <= activity.dp(56))
            }
        }
    }
}
