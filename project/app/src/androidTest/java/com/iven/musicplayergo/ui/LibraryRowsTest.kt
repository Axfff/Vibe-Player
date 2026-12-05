package com.iven.musicplayergo.ui

import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.R
import com.iven.musicplayergo.extensions.toAlbumAndSongCount
import com.iven.musicplayergo.extensions.toSongCount
import com.iven.musicplayergo.regression.RegressionFixture
import org.junit.Assert.assertEquals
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
}
