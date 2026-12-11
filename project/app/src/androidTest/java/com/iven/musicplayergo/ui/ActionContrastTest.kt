package com.iven.musicplayergo.ui

import android.content.Context
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.widget.CompoundButton
import androidx.appcompat.app.AlertDialog
import androidx.core.graphics.ColorUtils
import androidx.core.widget.CompoundButtonCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.iven.musicplayergo.R
import com.iven.musicplayergo.photos.photoActionButton
import com.iven.musicplayergo.utils.Theming
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Actual inflated action colors, including the bright accents missed by the default theme. */
@RunWith(AndroidJUnit4::class)
class ActionContrastTest {
    private val themes = listOf(
        R.style.BaseTheme_Yellow, R.style.BaseTheme_Lime, R.style.BaseTheme_Red,
        R.style.BaseTheme_Pink, R.style.BaseTheme_Purple, R.style.BaseTheme_DeepPurple,
        R.style.BaseTheme_Indigo, R.style.BaseTheme_Blue, R.style.BaseTheme_LightBlue,
        R.style.BaseTheme_Cyan, R.style.BaseTheme_Teal, R.style.BaseTheme_Green,
        R.style.BaseTheme_LightGreen, R.style.BaseTheme_Amber, R.style.BaseTheme_Orange,
        R.style.BaseTheme_DeepOrange, R.style.BaseTheme_Brown, R.style.BaseTheme_Grey,
        R.style.BaseTheme_BlueGrey
    )

    @Test fun filledPlaylistAndDiscoveryActionsKeepReadableLabelsAndIcons() = eachTheme { context ->
        listOf(
            context.inflate(R.layout.playlist_sheet).findViewById<MaterialButton>(R.id.playlist_primary),
            context.inflate(R.layout.activity_discovery).findViewById(R.id.discovery_search),
            context.inflate(R.layout.discovery_track).findViewById(R.id.discovery_track_open)
        ).forEach { checkAction(it, filled = true) }
    }

    @Test fun outlinedDiscoveryActionsKeepReadableLabelsIconsAndEdges() = eachTheme { context ->
        val form = context.inflate(R.layout.activity_discovery)
        listOf(
            form.findViewById<MaterialButton>(R.id.discovery_pick_photo),
            form.findViewById(R.id.discovery_edit),
            context.inflate(R.layout.discovery_track).findViewById(R.id.discovery_track_save)
        ).forEach { checkAction(it, outlined = true) }
    }

    @Test fun textDiscoveryActionsKeepReadableLabelsAndIcons() = eachTheme { context ->
        val form = context.inflate(R.layout.activity_discovery)
        val track = context.inflate(R.layout.discovery_track)
        listOf(R.id.discovery_collection, R.id.discovery_options_toggle, R.id.discovery_about)
            .map { form.findViewById<MaterialButton>(it) }
            .plus(listOf(R.id.discovery_track_details, R.id.discovery_track_exclude)
                .map { track.findViewById<MaterialButton>(it) })
            .forEach { checkAction(it) }
    }

    @Test fun selectedPlaybackAndDiscoveryControlsRemainVisible() = eachTheme { context ->
        listOf(
            context.inflate(R.layout.now_playing).findViewById<CompoundButton>(R.id.np_pause_on_end),
            context.inflate(R.layout.activity_discovery).findViewById(R.id.discovery_confirm),
            context.inflate(R.layout.activity_discovery).findViewById(R.id.discovery_custom_service)
        ).forEach { toggle ->
            toggle.isChecked = true
            val surface = Theming.resolveColorAttr(context, R.attr.main_bg)
            val tint = requireNotNull(CompoundButtonCompat.getButtonTintList(toggle)) {
                "${context.resources.getResourceEntryName(toggle.id)} must define a state-aware tint"
            }
                .getColorForState(toggle.drawableState, 0)
            val contrast = ColorUtils.calculateContrast(ColorUtils.compositeColors(tint, surface), surface)
            assertTrue("${context.resources.getResourceEntryName(toggle.id)} checked contrast $contrast", contrast >= 3.0)
        }
    }

    @Test fun disabledRaptorPauseAndJumpLookDifferentFromPlayableControls() = themed(R.style.Theme_RaptorRadio) { context ->
        val root = context.inflate(R.layout.raptor_radio_activity)
        listOf(R.id.raptor_game_pause, R.id.raptor_game_jump).forEach { id ->
            val button = root.findViewById<MaterialButton>(id)
            button.isEnabled = true
            val text = button.currentTextColor
            val fill = button.backgroundTintList?.getColorForState(button.drawableState, 0)
            button.isEnabled = false
            assertNotEquals("${context.resources.getResourceEntryName(id)} disabled text", text, button.currentTextColor)
            if (id == R.id.raptor_game_jump) {
                assertNotEquals("Disabled Jump fill", fill,
                    button.backgroundTintList?.getColorForState(button.drawableState, 0))
            }
        }
    }

    @Test fun standaloneRaptorPhotoActionsResolveReadableDialogColors() = themed(R.style.Theme_RaptorRadio) { context ->
        // Raptor has its own manifest theme. Do not let the test application's
        // BaseTheme supply an attribute missing from the standalone activity.
        context.theme.setTo(context.resources.newTheme().apply {
            applyStyle(R.style.Theme_RaptorRadio, true)
        })
        assertTrue("Raptor must supply the photo actions' readable accent",
            context.theme.resolveAttribute(R.attr.accentTextColor, TypedValue(), true))
        val dialog = AlertDialog.Builder(context).create()
        val surface = MaterialColors.getColor(dialog.context, android.R.attr.colorBackgroundFloating, "Photo dialog")
        val button = photoActionButton(context)
        listOf(false, true).forEach { pressed ->
            button.isPressed = pressed
            val text = ColorUtils.compositeColors(button.currentTextColor, surface)
            val edge = ColorUtils.compositeColors(
                button.strokeColor!!.getColorForState(button.drawableState, 0), surface)
            assertTrue("Raptor photo action text contrast", ColorUtils.calculateContrast(text, surface) >= 4.5)
            assertTrue("Raptor photo action outline contrast", ColorUtils.calculateContrast(edge, surface) >= 3.0)
        }
        button.isPressed = false
        val enabledText = button.currentTextColor
        button.isEnabled = false
        assertNotEquals("Raptor photo action disabled state", enabledText, button.currentTextColor)
    }

    private fun eachTheme(block: (Context) -> Unit) {
        themes.forEach { style -> listOf(false, true).forEach { night ->
            themed(style, night = night, block = block)
        } }
    }

    private fun checkAction(button: MaterialButton, filled: Boolean = false, outlined: Boolean = false) {
        val name = button.resources.getResourceEntryName(button.id)
        val surface = Theming.resolveColorAttr(button.context, R.attr.main_bg)
        button.isEnabled = true
        listOf(false, true).forEach { pressed ->
            button.isPressed = pressed
            val background = if (filled) ColorUtils.compositeColors(
                button.backgroundTintList!!.getColorForState(button.drawableState, 0), surface
            ) else surface
            val contrast = ColorUtils.calculateContrast(
                ColorUtils.compositeColors(button.currentTextColor, background), background
            )
            Log.i("ActionAudit", "$name pressed=$pressed textContrast=$contrast")
            assertTrue("$name pressed=$pressed text contrast $contrast", contrast >= 4.5)
            if (button.icon != null) {
                val icon = button.iconTint!!.getColorForState(button.drawableState, 0)
                assertTrue("$name icon contrast", ColorUtils.calculateContrast(
                    ColorUtils.compositeColors(icon, background), background) >= 3.0)
            }
            if (outlined) {
                val edge = button.strokeColor!!.getColorForState(button.drawableState, 0)
                assertTrue("$name outline contrast", ColorUtils.calculateContrast(
                    ColorUtils.compositeColors(edge, surface), surface) >= 3.0)
            }
        }
        button.isPressed = false
        val enabledText = button.currentTextColor
        button.isEnabled = false
        assertNotEquals("$name disabled state is distinct", enabledText, button.currentTextColor)
        assertTrue("$name keeps a 48dp target", button.minimumHeight >= button.context.dp(48))
    }
}
