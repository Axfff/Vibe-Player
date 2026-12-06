package com.iven.musicplayergo.ui

import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.GoConstants
import com.iven.musicplayergo.R
import com.iven.musicplayergo.extensions.toAlbumAndSongCount
import com.iven.musicplayergo.extensions.toShuffleDescription
import com.iven.musicplayergo.extensions.toShuffleLabel
import com.iven.musicplayergo.extensions.toSongCount
import com.iven.musicplayergo.fragments.DetailsFragment
import com.iven.musicplayergo.regression.RegressionFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/** Library rows, counts and the copy around them. */
@RunWith(AndroidJUnit4::class)
class LibraryRowsTest {

    @Test
    fun artistRowsLeadWithATileAndAFullHeightTarget() {
        RegressionFixture.open().use { fixture ->
            fixture.await("artist rows") { fixture.onMain { artistRows(fixture)?.findViewHolderForAdapterPosition(0) != null } }
            fixture.onMain {
                val row = artistRows(fixture)!!.findViewHolderForAdapterPosition(0)!!.itemView
                assertTrue("Leading tile", row.findViewById<View>(R.id.album_cover).isShown)
                assertTrue("Row height ${row.height}px", row.height >= row.resources.getDimensionPixelSize(R.dimen.list_item_min_height))
            }
        }
    }

    private fun artistRows(fixture: RegressionFixture): RecyclerView? = fixture.activityView(R.id.artists_folders_rv)

    private val nbsp = '\u00A0'

    @Test
    fun countsUseSingularAndPluralFormsInEnglishAndChinese() {
        val english = localized(Locale.ENGLISH).resources
        assertEquals("1 song", english.toSongCount(1))
        assertEquals("0 songs", english.toSongCount(0))
        assertEquals("0 songs", english.toSongCount(null))
        assertEquals("12 songs", english.toSongCount(12))
        assertEquals("1 album$nbsp·${nbsp}1 song", english.toAlbumAndSongCount(1, 1))
        assertEquals("2 albums$nbsp·${nbsp}3 songs", english.toAlbumAndSongCount(2, 3))
        assertEquals("0 albums$nbsp·${nbsp}0 songs", english.toAlbumAndSongCount(null, null))

        val chinese = localized(Locale.SIMPLIFIED_CHINESE).resources
        assertEquals("3 首歌曲", chinese.toSongCount(3))
        assertEquals("1 张专辑$nbsp·${nbsp}3 首歌曲", chinese.toAlbumAndSongCount(1, 3))
    }

    @Test
    fun otherLanguagesKeepTheirOwnSingleForm() {
        // Their own plural rules would otherwise pick the English singular ("0 song", "1 albums").
        assertEquals("0${nbsp}titres", localized(Locale.FRENCH).resources.toSongCount(0))
        assertEquals("1 專輯$nbsp·${nbsp}1 曲目", localized(Locale.TRADITIONAL_CHINESE).resources.toAlbumAndSongCount(1, 1))
    }

    @Test
    fun artistRowsShowTheirAlbumAndSongCounts() {
        RegressionFixture.open().use { fixture ->
            fixture.await("artist rows") { fixture.onMain { artistRows(fixture)?.findViewHolderForAdapterPosition(0) != null } }
            fixture.onMain {
                val row = artistRows(fixture)!!.findViewHolderForAdapterPosition(0)!!.itemView
                // Built from the activity's own resources, so the expectation follows the device language.
                val artist = row.findViewById<TextView>(R.id.title).text.toString()
                val model = fixture.viewModel
                assertEquals(
                    row.resources.toAlbumAndSongCount(model.deviceAlbumsByArtist?.get(artist)?.size, model.deviceSongsByArtist?.get(artist)?.size),
                    row.findViewById<TextView>(R.id.subtitle).text.toString()
                )
            }
        }
    }

    private fun localized(locale: Locale): Context {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(locale) })
    }

    @Test
    fun shuffleButtonNamesItsActionAndSongCount() {
        val english = localized(Locale.ENGLISH).resources
        assertEquals("Shuffle$nbsp·${nbsp}1 song", english.toShuffleLabel(1))
        assertEquals("Shuffle$nbsp·${nbsp}12 songs", english.toShuffleLabel(12))
        assertEquals("Shuffle$nbsp·${nbsp}0 songs", english.toShuffleLabel(null))
        assertEquals("随机播放$nbsp·${nbsp}3 首歌曲", localized(Locale.SIMPLIFIED_CHINESE).resources.toShuffleLabel(3))
        // Most translations label the button with the count alone; their spoken name adds the action.
        assertNull(english.toShuffleDescription(3))
        assertEquals("Alle Lieder zufällig wiedergeben, 3 Lieder", localized(Locale.GERMAN).resources.toShuffleDescription(3))
        RegressionFixture.open().use { fixture ->
            fixture.onActivity { activity ->
                val songs = activity.findViewById<RecyclerView>(R.id.all_music_rv).adapter!!.itemCount
                val shuffle = activity.findViewById<TextView>(R.id.shuffle_fab)
                assertEquals(activity.resources.toShuffleLabel(songs), shuffle.text.toString())
                // Follows the device language: no description where the label names the action, else action and count.
                assertEquals(activity.resources.toShuffleDescription(songs), shuffle.contentDescription?.toString())
            }
        }
    }

    @Test
    fun artistPageHeaderShowsCountsAndOmitsAnUnknownYear() {
        RegressionFixture.open().use { fixture ->
            val artist = fixture.tracks.getValue("A").artist!!
            fixture.onActivity { it.onArtistOrFolderSelected(artist, GoConstants.ARTIST_VIEW) }
            fixture.await("artist page rows") { fixture.onMain { detailRows(fixture)?.findViewHolderForAdapterPosition(0) != null } }
            fixture.onMain {
                val root = detail(fixture)!!.requireView()
                val model = fixture.viewModel
                assertEquals(
                    root.resources.toAlbumAndSongCount(model.deviceAlbumsByArtist?.get(artist)?.size, model.deviceSongsByArtist?.get(artist)?.size),
                    root.findViewById<Toolbar>(R.id.details_toolbar).subtitle.toString()
                )
                // The fixtures have no year: the album line shows only the duration.
                val yearDuration = root.findViewById<TextView>(R.id.album_year_duration).text.toString()
                assertFalse("No placeholder year: $yearDuration", yearDuration.contains(root.resources.getString(R.string.unknown_year)))
                assertFalse("No separator without a year: $yearDuration", yearDuration.contains('·'))
            }
        }
    }

    private fun detail(fixture: RegressionFixture): DetailsFragment? {
        var fragment: DetailsFragment? = null
        fixture.onActivity { fragment = it.supportFragmentManager.findFragmentByTag(GoConstants.DETAILS_FRAGMENT_TAG) as? DetailsFragment }
        return fragment
    }

    private fun detailRows(fixture: RegressionFixture): RecyclerView? = detail(fixture)?.view?.findViewById(R.id.songs_rv)
}
