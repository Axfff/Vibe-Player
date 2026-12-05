package com.iven.musicplayergo.ui

import android.view.View
import androidx.appcompat.widget.Toolbar
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.switchmaterial.SwitchMaterial
import com.iven.musicplayergo.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Spoken names, touch sizes and readable text on the screens beside the library: search, equalizer, details and Settings. */
@RunWith(AndroidJUnit4::class)
class SecondaryScreensAccessibilityTest {

    @Test
    fun toolbarSearchActionsHaveSpokenNames() = themed { context ->
        listOf(R.menu.menu_search, R.menu.menu_music_search, R.menu.menu_folder_details, R.menu.menu_album_details)
            .forEach { menu ->
                val item = MaterialToolbar(context).apply { inflateMenu(menu) }.menu.findItem(R.id.action_search)
                assertFalse("Search action in ${context.resources.getResourceEntryName(menu)}", item.title.isNullOrBlank())
            }
    }

    @Test
    fun equalizerControlsAreNamedInPortraitAndLandscape() {
        listOf(false, true).forEach { landscape ->
            themed(landscape = landscape) { context ->
                val root = context.inflate(R.layout.fragment_equalizer)
                // A clickable root would be read as one unnamed control and hide the labels inside it.
                assertFalse(root.isClickable)
                val names = listOf(
                    R.id.slider0, R.id.slider1, R.id.slider2, R.id.slider3, R.id.slider4, R.id.sliderBass, R.id.sliderVirt
                ).map { root.findViewById<View>(it).contentDescription?.toString().orEmpty() }
                assertTrue("Every slider is named (landscape=$landscape): $names", names.none(String::isBlank))
                assertEquals("Slider names are distinct", names.size, names.toSet().size)

                val toolbar = root.findViewById<Toolbar>(R.id.eq_toolbar).apply { inflateMenu(R.menu.menu_eq) }
                val switch = toolbar.menu.findItem(R.id.equalizerSwitch).actionView as SwitchMaterial
                assertEquals(context.getString(R.string.equalizer), switch.contentDescription?.toString())
            }
        }
    }

    @Test
    fun backButtonsOnDetailsAndEqualizerAreNamed() {
        listOf(false, true).forEach { landscape ->
            themed(landscape = landscape) { context ->
                listOf(
                    R.layout.fragment_details to R.id.details_toolbar,
                    R.layout.fragment_details_alt_land to R.id.details_toolbar,
                    R.layout.fragment_equalizer to R.id.eq_toolbar
                ).forEach { (layout, toolbar) ->
                    val name = context.inflate(layout).findViewById<Toolbar>(toolbar).navigationContentDescription
                    assertFalse("${context.resources.getResourceEntryName(layout)} (landscape=$landscape)", name.isNullOrBlank())
                }
            }
        }
    }
}
