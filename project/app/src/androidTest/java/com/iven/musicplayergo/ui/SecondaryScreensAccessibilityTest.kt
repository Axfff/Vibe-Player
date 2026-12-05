package com.iven.musicplayergo.ui

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RadioButton
import android.widget.TextView
import androidx.appcompat.widget.AppCompatImageView
import androidx.appcompat.widget.Toolbar
import androidx.core.graphics.ColorUtils
import androidx.core.view.children
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.switchmaterial.SwitchMaterial
import com.iven.musicplayergo.GoConstants
import com.iven.musicplayergo.GoPreferences
import com.iven.musicplayergo.R
import com.iven.musicplayergo.preferences.AccentsAdapter
import com.iven.musicplayergo.preferences.ActiveTabsAdapter
import com.iven.musicplayergo.preferences.NotificationActionsAdapter
import com.iven.musicplayergo.regression.RegressionFixture
import com.iven.musicplayergo.utils.Theming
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

    @Test
    fun screenReadersStayOnTheDetailsPage() {
        RegressionFixture.open().use { fixture ->
            fun pager() = fixture.activityView<View>(R.id.view_pager2)!!
            fun page(): View? {
                var view: View? = null
                fixture.onActivity { view = it.supportFragmentManager.findFragmentByTag(GoConstants.DETAILS_FRAGMENT_TAG)?.view }
                return view
            }
            fixture.onActivity { it.onArtistOrFolderSelected(fixture.tracks.getValue("A").album!!, GoConstants.ALBUM_VIEW) }
            fixture.await("album page shown") { fixture.onMain { page()?.isShown == true } }
            fixture.onMain {
                // The library stays under the page and is hidden from screen readers while it is covered.
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, pager().importantForAccessibility)
                assertFalse("The page is not one big focus stop", page()!!.isFocusable)
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, page()!!.importantForAccessibility)
            }
            fixture.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            fixture.await("album page closed") { fixture.onMain { page() == null } }
            fixture.onMain { assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO, pager().importantForAccessibility) }
        }
    }

    @Test
    fun coverArtIsNotAnnounced() {
        listOf(false, true).forEach { landscape ->
            themed(landscape = landscape) { context ->
                val covers = listOf(R.layout.fragment_details, R.layout.fragment_details_alt_land)
                    .map { context.inflate(it).findViewById<View>(R.id.album_view_art) } +
                    context.inflate(R.layout.album_item).findViewById<View>(R.id.image)
                covers.forEach { assertEquals("landscape=$landscape", View.IMPORTANT_FOR_ACCESSIBILITY_NO, it.importantForAccessibility) }
            }
        }
    }

    @Test
    fun addToQueueButtonSaysWhatItDoes() {
        listOf(false, true).forEach { landscape ->
            themed(landscape = landscape) { context ->
                listOf(R.layout.fragment_details, R.layout.fragment_details_alt_land).forEach { layout ->
                    assertEquals("landscape=$landscape", context.getString(R.string.queue_add),
                        context.inflate(layout).findViewById<View>(R.id.queue_add_button).contentDescription?.toString())
                }
            }
        }
    }

    @Test
    fun accentSwatchesAndSleepTimerOptionsAre48dpTargets() = themed { context ->
        val swatch = context.inflate(R.layout.accent_item).layoutParams
        assertTrue("Accent swatch is a 48dp target", swatch.width >= context.dp(48) && swatch.height >= context.dp(48))
        val option = context.inflate(R.layout.sleeptimer_item)
        assertTrue("Sleep timer option is a 48dp target", option.minimumWidth >= context.dp(48) && option.minimumHeight >= context.dp(48))
    }

    @Test
    fun settingsRowsAreOneFocusStopEach() = themed { context ->
        val tab = context.inflate(R.layout.active_tab_item)
        listOf(R.id.tab_image, R.id.tab_drag_handle).forEach {
            assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, tab.findViewById<View>(it).importantForAccessibility)
        }
        assertFalse(context.inflate(R.layout.filter_item).findViewById<View>(R.id.filter).isFocusable)
        // The action previews are decoration; the row is read by the name of the action pair.
        val actions = (context.inflate(R.layout.notification_actions_item) as ViewGroup).children.filterIsInstance<ImageView>().toList()
        assertEquals(5, actions.size)
        actions.forEach { assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO, it.importantForAccessibility) }
    }

    @Test
    fun settingsPickersMarkTheChosenOption() = themed { context ->
        val accents = laidOut(context, AccentsAdapter(context.resources.getIntArray(R.array.colors)))
        val chosen = GoPreferences.getPrefsInstance().accent
        (0 until accents.adapter!!.itemCount).forEach { position ->
            accents.findViewHolderForAdapterPosition(position)?.let {
                assertEquals("Accent $position", position == chosen, it.itemView.isSelected)
            }
        }

        val tabs = laidOut(context, ActiveTabsAdapter())
        val active = tabs.findViewHolderForAdapterPosition(0)!!.itemView
        assertTrue("An active tab row is marked selected", active.isSelected)
        assertTrue(active.performClick())
        assertFalse("Turning a tab off clears the mark", active.isSelected)
        val label = active.findViewById<TextView>(R.id.tab_text)
        val background = Theming.resolveColorAttr(context, R.attr.main_bg)
        assertTrue("An off tab stays readable", ColorUtils.calculateContrast(label.currentTextColor, background) >= 4.5)

        val actions = laidOut(context, NotificationActionsAdapter(GoPreferences.getPrefsInstance().notificationActions))
        val rows = (0 until actions.adapter!!.itemCount).mapNotNull { actions.findViewHolderForAdapterPosition(it)?.itemView }
        assertEquals("One notification action pair is chosen", 1, rows.count { it.findViewById<RadioButton>(R.id.radio).isChecked })
        rows.forEach { assertEquals(it.findViewById<RadioButton>(R.id.radio).isChecked, it.isSelected) }
    }

    private fun laidOut(context: Context, adapter: RecyclerView.Adapter<*>) = RecyclerView(context).apply {
        layoutManager = LinearLayoutManager(context)
        this.adapter = adapter
        measure(
            View.MeasureSpec.makeMeasureSpec(context.dp(400), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(context.dp(2000), View.MeasureSpec.EXACTLY)
        )
        layout(0, 0, measuredWidth, measuredHeight)
    }

    @Test
    fun sheetAndSettingsTextIsReadable() = themed { context ->
        val background = Theming.resolveColorAttr(context, R.attr.main_bg)
        val sheet = context.inflate(R.layout.modal_rv)
        mapOf(
            "sleep timer option" to context.inflate(R.layout.sleeptimer_item) as TextView,
            "filter row" to context.inflate(R.layout.filter_item).findViewById(R.id.title),
            "tab row" to context.inflate(R.layout.active_tab_item).findViewById(R.id.tab_text),
            "sheet title" to sheet.findViewById(R.id.title),
            "sleep timer countdown" to sheet.findViewById<TextView>(R.id.sleep_timer_elapsed)
        ).forEach { (name, text) ->
            val contrast = ColorUtils.calculateContrast(text.currentTextColor, background)
            assertTrue("$name: $contrast", contrast >= 4.5)
        }
    }

    @Test
    fun toolbarOverflowButtonIsA48dpTarget() = themed { context ->
        // The toolbar builds its "More options" button from this style.
        val overflow = AppCompatImageView(ContextThemeWrapper(context, R.style.ToolbarStyle), null,
            androidx.appcompat.R.attr.actionOverflowButtonStyle)
        assertTrue("Overflow width ${overflow.minimumWidth}", overflow.minimumWidth >= context.dp(48))
    }
}
