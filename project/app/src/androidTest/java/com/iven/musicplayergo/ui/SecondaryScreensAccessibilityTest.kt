package com.iven.musicplayergo.ui

import android.view.View
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.appbar.MaterialToolbar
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
}
