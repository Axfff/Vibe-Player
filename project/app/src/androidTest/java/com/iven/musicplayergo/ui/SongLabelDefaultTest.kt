package com.iven.musicplayergo.ui

import android.content.Context
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.Menu
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.GoConstants
import com.iven.musicplayergo.GoPreferences
import com.iven.musicplayergo.R
import com.iven.musicplayergo.fragments.DetailsFragment
import com.iven.musicplayergo.regression.RegressionFixture
import com.iven.musicplayergo.utils.Lists
import com.iven.musicplayergo.utils.Theming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Songs are labelled by title by default; folder pages keep file names. */
@RunWith(AndroidJUnit4::class)
class SongLabelDefaultTest {

    @Test
    fun songLabelDefaultsToTitleWhenNothingIsStored() {
        val stored = PreferenceManager.getDefaultSharedPreferences(InstrumentationRegistry.getInstrumentation().targetContext)
        val previous = stored.getString("song_visual_pref", null)
        try {
            check(stored.edit().remove("song_visual_pref").commit())
            assertEquals(GoConstants.TITLE, GoPreferences.getPrefsInstance().songsVisualization)
            assertEquals(GoConstants.TRACK_SORTING, Lists.getDefSortingMode())
        } finally {
            check(stored.edit().apply {
                if (previous == null) remove("song_visual_pref") else putString("song_visual_pref", previous)
            }.commit())
        }
    }

    private fun detail(fixture: RegressionFixture): DetailsFragment? {
        var fragment: DetailsFragment? = null
        fixture.onActivity { fragment = it.supportFragmentManager.findFragmentByTag(GoConstants.DETAILS_FRAGMENT_TAG) as? DetailsFragment }
        return fragment
    }

    private fun detailRows(fixture: RegressionFixture): RecyclerView? = detail(fixture)?.view?.findViewById(R.id.songs_rv)

    private fun openPage(fixture: RegressionFixture, name: String, launchedBy: String) {
        fixture.onActivity { it.onArtistOrFolderSelected(name, launchedBy) }
        fixture.await("$launchedBy page rows") { fixture.onMain { detailRows(fixture)?.findViewHolderForAdapterPosition(0) != null } }
    }

    private fun firstRowTitle(fixture: RegressionFixture) =
        detailRows(fixture)!!.findViewHolderForAdapterPosition(0)!!.itemView.findViewById<TextView>(R.id.title).text.toString()

    @Test
    fun albumRowsShowTheTitleAndOmitAMissingTrackNumber() {
        RegressionFixture.open().use { fixture ->
            assertEquals("Settings persists the title default", GoConstants.TITLE, fixture.preferences.songsVisualization)
            val song = fixture.tracks.getValue("B")
            assertEquals("Fixture has no track tag", 0, song.track)
            openPage(fixture, song.album!!, GoConstants.ALBUM_VIEW)
            fixture.onMain { assertEquals(song.title, firstRowTitle(fixture)) }
        }
    }

    @Test
    fun folderPagesShowAndSearchTheirFileNames() {
        RegressionFixture.open(taggedAudio = true).use { fixture ->
            val song = fixture.tracks.getValue("A")
            val fileStem = song.displayName!!.substringBeforeLast('.')
            val folder = fixture.onMain {
                fixture.viewModel.deviceMusicByFolder!!.entries.first { entry -> entry.value.any { it.id == song.id } }.key
            }
            assertFalse("Fixture title and file name must differ", song.title!!.contains(fileStem.take(14)))
            openPage(fixture, folder, GoConstants.FOLDER_VIEW)
            fixture.onMain {
                assertEquals("Folder rows show file names", fileStem, firstRowTitle(fixture))
                val detail = detail(fixture)!!
                detail.onQueryTextChange(fileStem.take(14))
                assertEquals("A visible file-name fragment keeps the row", 1, detailRows(fixture)!!.adapter!!.itemCount)
                detail.onQueryTextChange("display title")
                assertEquals("A hidden tag title does not match", 0, detailRows(fixture)!!.adapter!!.itemCount)
            }
        }
    }

    @Test
    fun albumPagesSearchTheTitlesTheyShow() {
        RegressionFixture.open().use { fixture ->
            val song = fixture.tracks.getValue("A")
            openPage(fixture, song.album!!, GoConstants.ALBUM_VIEW)
            fixture.onMain {
                val detail = detail(fixture)!!
                detail.onQueryTextChange(song.title!!.takeLast(3))
                assertEquals("A title fragment keeps the row", 1, detailRows(fixture)!!.adapter!!.itemCount)
                detail.onQueryTextChange("no-song-has-this-title")
                assertEquals(0, detailRows(fixture)!!.adapter!!.itemCount)
            }
        }
    }

    @Test
    fun pagesHighlightTheSortOrderTheyApply() {
        RegressionFixture.open().use { fixture ->
            val song = fixture.tracks.getValue("A")
            openPage(fixture, song.album!!, GoConstants.ALBUM_VIEW)
            fixture.onMain {
                val toolbar = detail(fixture)!!.requireView().findViewById<Toolbar>(R.id.details_toolbar)
                assertEquals("Album pages apply and highlight track order", R.id.track_sorting, highlighted(toolbar.menu, toolbar.context))
                fixture.preferences.isSetDefSorting = false
                assertTrue(toolbar.menu.performIdentifierAction(R.id.track_sorting_inv, 0))
                assertEquals(R.id.track_sorting_inv, highlighted(toolbar.menu, toolbar.context))
            }
            fixture.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            fixture.await("album page closed") { fixture.onMain { detail(fixture) == null } }
            val folder = fixture.onMain {
                fixture.viewModel.deviceMusicByFolder!!.entries.first { entry -> entry.value.any { it.id == song.id } }.key
            }
            openPage(fixture, folder, GoConstants.FOLDER_VIEW)
            fixture.onMain {
                val toolbar = detail(fixture)!!.requireView().findViewById<Toolbar>(R.id.details_toolbar)
                assertEquals("Folders highlight the file-name order they apply", R.id.ascending_sorting, highlighted(toolbar.menu, toolbar.context))
            }
        }
    }

    /** The sort option drawn in a colour other than plain menu text. */
    private fun highlighted(menu: Menu, context: Context): Int? {
        val plain = Theming.resolveColorAttr(context, android.R.attr.textColorPrimary)
        return listOf(R.id.default_sorting, R.id.ascending_sorting, R.id.descending_sorting, R.id.track_sorting, R.id.track_sorting_inv)
            .mapNotNull { menu.findItem(it) }
            .firstOrNull { item ->
                // setTitleColor adds a span over the previous one, so the last span is the colour drawn.
                val drawn = (item.title as? Spanned)?.let { title -> title.getSpans(0, title.length, ForegroundColorSpan::class.java).lastOrNull() }
                drawn != null && drawn.foregroundColor != plain
            }?.itemId
    }
}
