package com.iven.musicplayergo.ui

import android.graphics.Color
import android.os.SystemClock
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.ContextThemeWrapper
import android.view.KeyEvent
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import androidx.appcompat.widget.Toolbar
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.drawable.toBitmap
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.iven.musicplayergo.GoConstants
import com.iven.musicplayergo.GoPreferences
import com.iven.musicplayergo.R
import com.iven.musicplayergo.dialogs.RecyclerSheet
import com.iven.musicplayergo.fragments.DetailsFragment
import com.iven.musicplayergo.regression.RegressionFixture
import com.iven.musicplayergo.utils.Theming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Accent-coloured text, outlines and icons stay readable with light accents such as yellow and lime. */
@RunWith(AndroidJUnit4::class)
class AccentTextTest {

    @Test
    fun photoActionButtonsStayReadableAndDistinctAcrossThemes() {
        for (night in listOf(false, true)) {
            for (style in listOf(R.style.BaseTheme_Yellow, R.style.BaseTheme_Lime, R.style.BaseTheme_Purple)) {
                themed(style, night = night) { context ->
                    val button = com.iven.musicplayergo.photos.photoActionButton(context)
                    val background = Theming.resolveColorAttr(context, R.attr.main_bg)
                    val contrast = ColorUtils.calculateContrast(button.currentTextColor, background)
                    assertTrue("Photo action text style=$style night=$night contrast=$contrast", contrast >= 4.5)
                    val stroke = button.strokeColor!!.getColorForState(button.drawableState, 0)
                    assertTrue("Photo action outline must be visible", ColorUtils.calculateContrast(
                        ColorUtils.compositeColors(stroke, background), background) >= 3.0)
                    assertTrue("Photo actions retain a 48dp target", button.minimumHeight >= 48 * context.resources.displayMetrics.density)
                    val enabledText = button.currentTextColor
                    button.isEnabled = false
                    assertNotEquals("Disabled photo action is distinct", enabledText, button.currentTextColor)
                }
            }
        }
    }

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

    @Test
    fun currentQueueRowAndSleepTimerChoiceUseTheReadableAccent() {
        RegressionFixture.open().use { fixture ->
            useYellowAccent(fixture)
            fixture.play("A")
            fixture.expectPlaying("A")
            fixture.onMain {
                fixture.holder.pauseMediaPlayer()
                val current = checkNotNull(fixture.holder.currentSong)
                fixture.holder.queueSongs.clear()
                fixture.holder.queueSongs.addAll(listOf(current, fixture.tracks.getValue("B")))
                fixture.holder.isQueue = current
                fixture.holder.isQueueStarted = true
            }
            try {
                // The activity's controls share a 500 ms click debounce.
                SystemClock.sleep(550)
                fixture.onActivity { assertTrue(it.findViewById<View>(R.id.queue_button).performClick()) }
                expectFirstSheetRowColour(fixture, RecyclerSheet.QUEUE_TYPE) { row -> row.findViewById(R.id.title) }
            } finally {
                fixture.onMain {
                    fixture.holder.isQueueStarted = false
                    fixture.holder.isQueue = null
                    fixture.holder.queueSongs.clear()
                }
            }
            fixture.onActivity { it.onOpenSleepTimerDialog() }
            expectFirstSheetRowColour(fixture, RecyclerSheet.SLEEPTIMER_TYPE) { row -> row as TextView }

            // The playing song on its album page.
            fixture.onActivity { it.onArtistOrFolderSelected(fixture.tracks.getValue("A").album!!, GoConstants.ALBUM_VIEW) }
            fixture.await("album page row") { fixture.onMain { albumRow(fixture) != null } }
            fixture.onMain {
                val title = albumRow(fixture)!!.findViewById<TextView>(R.id.title)
                assertEquals(Theming.resolveAccentTextColor(title.context), title.currentTextColor)
            }
        }
    }

    private fun expectFirstSheetRowColour(fixture: RegressionFixture, type: String, text: (View) -> TextView) {
        fun sheet(): RecyclerSheet? {
            var found: RecyclerSheet? = null
            fixture.onActivity { found = it.supportFragmentManager.findFragmentByTag(RecyclerSheet.TAG_MODAL_RV) as? RecyclerSheet }
            return found
        }
        fun rows() = sheet()?.view?.findViewById<RecyclerView>(R.id.modal_rv)
        fixture.await("$type sheet row") {
            fixture.onMain { sheet()?.sheetType == type && rows()?.findViewHolderForAdapterPosition(0) != null }
        }
        fixture.onMain {
            val label = text(rows()!!.findViewHolderForAdapterPosition(0)!!.itemView)
            assertEquals(Theming.resolveAccentTextColor(label.context), label.currentTextColor)
            sheet()!!.dismiss()
        }
        fixture.await("$type sheet closed") { fixture.onMain { sheet() == null } }
    }

    /** Yellow's readable variant differs from the raw accent, so the checks can tell the two apart. */
    private fun useYellowAccent(fixture: RegressionFixture) {
        fixture.preferences.accent = 12 // Yellow, in the order of R.array.colors
        val before = fixture.onMain { fixture.viewModel.playlistLibraryState.value }
        fixture.scenario.recreate()
        fixture.await("library after recreation", 20_000) {
            fixture.onMain { fixture.viewModel.playlistLibraryState.value.let { it !== before && it?.isLoading == false } }
        }
        fixture.onActivity {
            assertNotEquals("Needs the light theme", Theming.resolveThemeColor(it.resources), Theming.resolveAccentTextColor(it))
        }
    }

    private fun albumPage(fixture: RegressionFixture): DetailsFragment? {
        var page: DetailsFragment? = null
        fixture.onActivity { page = it.supportFragmentManager.findFragmentByTag(GoConstants.DETAILS_FRAGMENT_TAG) as? DetailsFragment }
        return page
    }

    private fun albumRow(fixture: RegressionFixture): View? =
        albumPage(fixture)?.view?.findViewById<RecyclerView>(R.id.songs_rv)?.findViewHolderForAdapterPosition(0)?.itemView

    @Test
    fun songPopupHeaderUsesTheReadableAccent() {
        RegressionFixture.open().use { fixture ->
            useYellowAccent(fixture)
            fixture.onActivity {
                it.findViewById<ViewPager2>(R.id.view_pager2)
                    .setCurrentItem(fixture.preferences.activeTabs.indexOf(GoConstants.SONGS_TAB), false)
            }
            fun songs(): RecyclerView? {
                var rows: RecyclerView? = null
                fixture.onActivity { rows = it.findViewById(R.id.all_music_rv) }
                return rows
            }
            fixture.await("song rows") { fixture.onMain { songs()?.findViewHolderForAdapterPosition(0) != null } }
            fixture.onMain { assertTrue(songs()!!.findViewHolderForAdapterPosition(0)!!.itemView.performLongClick()) }
            fun popup(): ListView? = WindowInspector.getGlobalWindowViews().flatMap(::descendants)
                .filterIsInstance<ListView>().firstOrNull { list ->
                    list.isAttachedToWindow && (0 until list.count).map { list.adapter.getItem(it) }
                        .filterIsInstance<MenuItem>().any { it.itemId == R.id.song_title }
                }
            fun header(): MenuItem? = popup()?.let { list ->
                (0 until list.count).map { list.adapter.getItem(it) }.filterIsInstance<MenuItem>().first { it.itemId == R.id.song_title }
            }
            fixture.await("song popup") { fixture.onMain { header() != null } }
            fixture.onMain {
                assertEquals(Theming.resolveAccentTextColor(fixture.context.resources), titleColour(header()!!))
                // Back sent to the popup's own window, so it closes whatever window has focus.
                val window = popup()!!.rootView
                window.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
                window.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK))
            }
            fixture.await("song popup closed") { fixture.onMain { popup() == null } }

            // The sort order an album page applies.
            fixture.onActivity { it.onArtistOrFolderSelected(fixture.tracks.getValue("A").album!!, GoConstants.ALBUM_VIEW) }
            fixture.await("album page row") { fixture.onMain { albumRow(fixture) != null } }
            fixture.onMain {
                val page = albumPage(fixture)!!
                val sort = page.requireView().findViewById<Toolbar>(R.id.details_toolbar).menu.findItem(R.id.track_sorting)
                assertEquals(Theming.resolveAccentTextColor(page.requireContext()), titleColour(sort))
            }
        }
    }

    private fun descendants(view: View): List<View> = listOf(view) +
        if (view is ViewGroup) (0 until view.childCount).flatMap { descendants(view.getChildAt(it)) } else emptyList()

    // setTitleColor adds a span over the previous one, so the last span is the colour drawn.
    private fun titleColour(item: MenuItem): Int? = (item.title as? Spanned)
        ?.let { it.getSpans(0, it.length, ForegroundColorSpan::class.java).lastOrNull()?.foregroundColor }

    @Test
    fun selectedTabUsesTheReadableAccent() {
        listOf(R.style.BaseTheme_Default, R.style.BaseTheme_Yellow, R.style.BaseTheme_Lime).forEach { theme ->
            themed(theme) { context ->
                val tint = AppCompatResources.getColorStateList(context, R.color.tab_item_tint)
                assertEquals(context.resources.getResourceEntryName(theme), Theming.resolveAccentTextColor(context),
                    tint.getColorForState(intArrayOf(android.R.attr.state_selected), 0))
            }
        }
    }

    @Test
    fun helpPillAndDialogButtonsUseTheReadableAccent() = themed(R.style.BaseTheme_Yellow) { context ->
        val accentText = Theming.resolveAccentTextColor(context)
        val help = context.inflate(R.layout.library_actions).findViewById<Button>(R.id.library_import_help)
        assertEquals("Help pill", accentText, help.currentTextColor)
        assertEquals("Help pill icon", accentText, (help as MaterialButton).iconTint!!.getColorForState(help.drawableState, 0))
        val sheet = context.inflate(R.layout.modal_rv)
        listOf(R.id.btnNegative, R.id.btnPositive).forEach {
            assertEquals("Sheet button", accentText, sheet.findViewById<Button>(it).currentTextColor)
        }
        // A disabled action must not look like an enabled one.
        val disabled = sheet.findViewById<Button>(R.id.btnPositive).apply { isEnabled = false }
        assertNotEquals("Disabled sheet button", accentText, disabled.currentTextColor)
        // Alert dialogs build their buttons from the dialog theme's button styles.
        listOf(R.style.ThemeOverlay_App_MaterialAlertDialog, R.style.Options_DialogsStyle).forEach { overlay ->
            val button = MaterialButton(ContextThemeWrapper(context, overlay), null, androidx.appcompat.R.attr.buttonBarPositiveButtonStyle)
            assertEquals(context.resources.getResourceEntryName(overlay), accentText, button.currentTextColor)
        }
    }

    @Test
    fun albumOutlinesAndPlaceholderArtUseTheReadableAccent() = themed(R.style.BaseTheme_Yellow) { context ->
        val accentText = Theming.resolveAccentTextColor(context)
        val card = context.inflate(R.layout.album_item) as MaterialCardView
        assertEquals("Album outline", accentText, card.strokeColorStateList!!.defaultColor)
        listOf(R.drawable.ic_artist_tile, R.drawable.ic_folder_tile, R.drawable.ic_music_note_cover, R.drawable.ic_music_note_cover_alt)
            .forEach { icon ->
                val bitmap = AppCompatResources.getDrawable(context, icon)!!.toBitmap(96, 96)
                // Fully opaque pixels are inside the shape, away from anti-aliased edges.
                val fill = (0 until bitmap.width * bitmap.height).map { bitmap.getPixel(it % bitmap.width, it / bitmap.width) }
                    .filter { Color.alpha(it) == 255 }.toSet()
                assertEquals(context.resources.getResourceEntryName(icon), setOf(accentText), fill)
            }
    }

    @Test
    fun settingsSectionHeadersStayReadableWithEveryAccent() {
        // Category rows are always bound disabled, so the colour must not have a faint disabled state.
        listOf(R.style.BaseTheme_Default, R.style.BaseTheme_Yellow, R.style.BaseTheme_Lime).forEach { theme ->
            themed(theme) { context ->
                val header = context.inflate(R.layout.custom_preference_category) as TextView
                header.isEnabled = false
                val background = Theming.resolveColorAttr(context, R.attr.main_bg)
                val contrast = ColorUtils.calculateContrast(
                    ColorUtils.compositeColors(header.currentTextColor, background), background
                )
                assertTrue("Header contrast $contrast with ${context.resources.getResourceEntryName(theme)}", contrast >= 4.5)
            }
        }
    }
}
