package com.iven.musicplayergo.ui

import android.view.View
import android.view.ViewGroup
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.tabs.TabLayout
import com.iven.musicplayergo.R
import com.iven.musicplayergo.regression.RegressionFixture
import com.iven.musicplayergo.utils.Theming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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

    @Test
    fun tabsNameTheirDestinationAndKeepFullTouchTargets() {
        RegressionFixture.open().use { fixture ->
            fixture.onActivity { activity ->
                val minTouch = activity.dp(48)
                val tabs = activity.findViewById<TabLayout>(R.id.tab_layout)
                val showLabels = activity.resources.getBoolean(R.bool.show_tab_labels) &&
                    activity.resources.configuration.fontScale <= 1.5f
                val activeTabs = fixture.preferences.activeTabs.toList()
                assertEquals(activeTabs.size, tabs.tabCount)
                activeTabs.forEachIndexed { index, tab ->
                    val name = activity.getString(Theming.getTabAccessibilityText(tab))
                    val item = tabs.getTabAt(index)!!
                    assertEquals(name, item.contentDescription.toString())
                    if (showLabels) assertEquals(name, item.text.toString())
                    assertTrue("Tab touch height", item.view.height >= minTouch)
                    assertTrue("Tab touch width ${item.view.width}px", item.view.width >= minTouch)
                }
                // The strip uses the state list from the layout, not a raw accent tint set in code.
                val expected = AppCompatResources.getColorStateList(activity, R.color.tab_item_tint)
                listOf(intArrayOf(android.R.attr.state_selected), intArrayOf()).forEach { state ->
                    assertEquals(expected.getColorForState(state, 0), tabs.tabIconTint!!.getColorForState(state, 0))
                    assertEquals(expected.getColorForState(state, 0), tabs.tabTextColors!!.getColorForState(state, 0))
                }
            }
        }
    }

    @Test
    fun tabColoursStayReadableWithLightAccents() {
        listOf(R.style.BaseTheme_Default, R.style.BaseTheme_Yellow, R.style.BaseTheme_Lime).forEach { theme ->
            themed(theme) { context ->
                val tint = AppCompatResources.getColorStateList(context, R.color.tab_item_tint)
                val background = Theming.resolveColorAttr(context, R.attr.main_bg)
                // The selected tab is drawn on a soft wash of the accent.
                val accent = Theming.resolveColorAttr(context, androidx.appcompat.R.attr.colorPrimary)
                val highlight = ColorUtils.compositeColors(ColorUtils.setAlphaComponent(accent, TAB_HIGHLIGHT_ALPHA), background)
                val selected = tint.getColorForState(intArrayOf(android.R.attr.state_selected), 0)
                val unselected = ColorUtils.compositeColors(tint.defaultColor, background)
                val name = context.resources.getResourceEntryName(theme)
                assertTrue("Selected tab on $name", ColorUtils.calculateContrast(selected, highlight) >= 4.5)
                assertTrue("Unselected tab on $name", ColorUtils.calculateContrast(unselected, background) >= 4.5)
                assertNotEquals("Selected and unselected tabs differ on $name", selected, unselected)
            }
        }
    }
}
