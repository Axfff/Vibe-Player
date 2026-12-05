package com.iven.musicplayergo.ui

import androidx.core.graphics.ColorUtils
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iven.musicplayergo.GoPreferences
import com.iven.musicplayergo.R
import com.iven.musicplayergo.utils.Theming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Accent-coloured text, outlines and icons stay readable with light accents such as yellow and lime. */
@RunWith(AndroidJUnit4::class)
class AccentTextTest {

    @Test
    fun accentTextReadsOnEveryThemeBackground() {
        // Light accents become darker text; dark and black themes keep their pastel accents.
        val accents = R.style::class.java.fields.map { it.name }
            .filter { it.startsWith("BaseTheme_") && it !in setOf("BaseTheme_Default", "BaseTheme_Transparent", "BaseTheme_Black") }
        assertEquals("19 accents in each of the two theme families", 38, accents.size)
        accents.forEach { name ->
            val theme = R.style::class.java.getField(name).getInt(null)
            listOf(false, true).filter { night -> night || !name.startsWith("BaseTheme_Black_") }.forEach { night ->
                themed(theme, night = night) { context ->
                    val background = Theming.resolveColorAttr(context, R.attr.main_bg)
                    val contrast = ColorUtils.calculateContrast(Theming.resolveAccentTextColor(context), background)
                    assertTrue("$name night=$night: $contrast", contrast >= 4.5)
                }
            }
        }
    }

    @Test
    fun accentTextFromResourcesMatchesTheTheme() {
        val preferences = GoPreferences.getPrefsInstance()
        val chosen = preferences.accent
        val styles = listOf(
            R.style.BaseTheme_Red, R.style.BaseTheme_Pink, R.style.BaseTheme_Purple, R.style.BaseTheme_DeepPurple,
            R.style.BaseTheme_Indigo, R.style.BaseTheme_Blue, R.style.BaseTheme_LightBlue, R.style.BaseTheme_Cyan,
            R.style.BaseTheme_Teal, R.style.BaseTheme_Green, R.style.BaseTheme_LightGreen, R.style.BaseTheme_Lime,
            R.style.BaseTheme_Yellow, R.style.BaseTheme_Amber, R.style.BaseTheme_Orange, R.style.BaseTheme_DeepOrange,
            R.style.BaseTheme_Brown, R.style.BaseTheme_Grey, R.style.BaseTheme_BlueGrey
        )
        try {
            styles.forEachIndexed { index, style ->
                preferences.accent = index
                listOf(false, true).forEach { night ->
                    themed(style, night = night) { context ->
                        assertEquals("Accent $index night=$night", Theming.resolveAccentTextColor(context),
                            Theming.resolveAccentTextColor(context.resources))
                    }
                }
            }
        } finally {
            preferences.accent = chosen
        }
    }
}
