package com.iven.musicplayergo.ui

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iven.musicplayergo.R
import com.iven.musicplayergo.regression.RegressionFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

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
}
