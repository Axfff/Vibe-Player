package com.iven.musicplayergo.ui

import androidx.preference.PreferenceManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.GoConstants
import com.iven.musicplayergo.GoPreferences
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
}
