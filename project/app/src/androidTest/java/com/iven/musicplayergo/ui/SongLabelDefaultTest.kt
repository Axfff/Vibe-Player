package com.iven.musicplayergo.ui

import android.widget.TextView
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
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Songs are labelled by title by default. */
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
}
