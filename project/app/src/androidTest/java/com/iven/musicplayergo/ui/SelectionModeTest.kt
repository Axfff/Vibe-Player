package com.iven.musicplayergo.ui

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.viewpager2.widget.ViewPager2
import com.iven.musicplayergo.GoConstants
import com.iven.musicplayergo.R
import com.iven.musicplayergo.fragments.MusicContainersFragment
import com.iven.musicplayergo.regression.RegressionFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Long-press selection on the Artists, Albums and Folders tabs. */
@RunWith(AndroidJUnit4::class)
class SelectionModeTest {

    @Test
    fun selectionBarTakesTheToolbarsPlace() {
        RegressionFixture.open().use { fixture ->
            val selection = Selection(fixture)
            selection.select(GoConstants.ALBUM_TAB)
            selection.start()
            // The bar's own close button finishes the mode without going through stopActionMode().
            fixture.onMain { assertTrue(selection.closeButton()!!.performClick()) }
            selection.expectEnded("shortcuts return after closing the bar")
        }
    }

    /** Drives selection on the Albums tab; the three fixture tracks are three albums. */
    private class Selection(private val fixture: RegressionFixture) {
        private fun albums(): View? {
            var page: View? = null
            fixture.onActivity { activity ->
                page = activity.supportFragmentManager.fragments.filterIsInstance<MusicContainersFragment>()
                    .firstOrNull { it.arguments?.getString("SELECTED_FRAGMENT") == GoConstants.ALBUM_VIEW }?.view
            }
            return page
        }

        private fun rows() = albums()?.findViewById<RecyclerView>(R.id.artists_folders_rv)

        fun toolbar(): View? = albums()?.findViewById(R.id.search_toolbar)

        fun bar(): View? = fixture.activityView(androidx.appcompat.R.id.action_mode_bar)

        fun closeButton(): View? = fixture.activityView(androidx.appcompat.R.id.action_mode_close_button)

        fun shortcutsShown() = fixture.activityView<View>(R.id.library_actions)!!.isShown

        fun select(tab: String) = fixture.onActivity {
            it.findViewById<ViewPager2>(R.id.view_pager2).setCurrentItem(fixture.preferences.activeTabs.indexOf(tab), false)
        }

        fun start(expectShortcutsHidden: Boolean = true) {
            // The adapter never lets every row be selected, so one row needs a neighbour.
            fixture.await("two album rows") {
                fixture.onMain { (rows()?.adapter?.itemCount ?: 0) >= 2 && rows()?.findViewHolderForAdapterPosition(0) != null }
            }
            fixture.onMain { assertTrue(rows()!!.findViewHolderForAdapterPosition(0)!!.itemView.performLongClick()) }
            fixture.await("selection bar shown") {
                fixture.onMain {
                    bar()?.isShown == true && shortcutsShown() != expectShortcutsHidden &&
                        (!expectShortcutsHidden || (bar()!!.screenTop() == toolbar()!!.screenTop() && bar()!!.height == toolbar()!!.height))
                }
            }
        }

        fun expectEnded(label: String) = fixture.await(label) { fixture.onMain { shortcutsShown() && bar()?.isShown != true } }
    }

    @Test
    fun leavingTheTabOrOpeningDetailsEndsASelection() {
        RegressionFixture.open().use { fixture ->
            val selection = Selection(fixture)
            selection.select(GoConstants.ALBUM_TAB)
            selection.start()
            selection.select(GoConstants.ARTISTS_TAB)
            selection.expectEnded("leaving the Albums tab ends its selection")

            // After a recreation the activity no longer holds its tab fragments in fields. The recreated
            // activity rescans the library, which ends selections by itself, so wait for that first.
            val before = fixture.onMain { fixture.viewModel.playlistLibraryState.value }
            fixture.scenario.recreate()
            fixture.await("rescan after recreation", 20_000) {
                fixture.onMain { fixture.viewModel.playlistLibraryState.value.let { it !== before && it?.isLoading == false } }
            }
            selection.select(GoConstants.ALBUM_TAB)
            selection.start()
            selection.select(GoConstants.ARTISTS_TAB)
            selection.expectEnded("leaving the tab ends a selection after recreation too")

            // Details would otherwise open under the selection bar.
            selection.select(GoConstants.ALBUM_TAB)
            selection.start()
            fixture.onActivity { it.onArtistOrFolderSelected(fixture.tracks.getValue("A").album!!, GoConstants.ALBUM_VIEW) }
            selection.expectEnded("opening details ends the selection")
        }
    }

    @Test
    fun aScanKeepsItsFeedbackDuringASelection() {
        RegressionFixture.open().use { fixture ->
            val selection = Selection(fixture)
            selection.select(GoConstants.ALBUM_TAB)
            // While a scan reports progress the shortcut row stays, and the bar covers only the pills.
            fixture.onActivity { it.findViewById<View>(R.id.library_scan_progress).visibility = View.VISIBLE }
            try {
                selection.start(expectShortcutsHidden = false)
                fixture.onMain { assertTrue(fixture.activityView<View>(R.id.library_scan_progress)!!.isShown) }
                // The pills grow to the bar's height, so the bar ends above the progress.
                fixture.await("progress below the selection bar") {
                    fixture.onMain {
                        val progress = fixture.activityView<View>(R.id.library_scan_progress)!!
                        progress.screenTop() >= selection.bar()!!.screenTop() + selection.bar()!!.height
                    }
                }
            } finally {
                fixture.onActivity { it.findViewById<View>(R.id.library_scan_progress).visibility = View.GONE }
            }
            fixture.onMain { assertTrue(selection.closeButton()!!.performClick()) }
            selection.expectEnded("selection closed during a scan")
        }
    }

    @Test
    fun selectionBarCountsTheSelection() {
        RegressionFixture.open().use { fixture ->
            val selection = Selection(fixture)
            selection.select(GoConstants.ALBUM_TAB)
            selection.start()
            fixture.onMain {
                val expected = fixture.context.resources.getQuantityString(R.plurals.library_selected_count, 1, 1)
                assertTrue("Bar title: ${texts(selection.bar()!!)}", expected in texts(selection.bar()!!))
            }
        }
    }

    private fun texts(root: View): List<String> = when (root) {
        is TextView -> listOf(root.text.toString())
        is ViewGroup -> (0 until root.childCount).flatMap { texts(root.getChildAt(it)) }
        else -> emptyList()
    }

    @Test
    fun toolbarUnderTheBarIsHiddenFromScreenReaders() {
        RegressionFixture.open().use { fixture ->
            val selection = Selection(fixture)
            selection.select(GoConstants.ALBUM_TAB)
            selection.start()
            fixture.onMain { assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS, selection.toolbar()!!.importantForAccessibility) }
            fixture.onMain { assertTrue(selection.closeButton()!!.performClick()) }
            selection.expectEnded("selection closed")
            fixture.onMain { assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO, selection.toolbar()!!.importantForAccessibility) }

            // During a scan the bar covers the shortcut pills instead, and the toolbar stays reachable.
            fixture.onActivity { it.findViewById<View>(R.id.library_scan_progress).visibility = View.VISIBLE }
            try {
                selection.start(expectShortcutsHidden = false)
                fixture.onMain { assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO, selection.toolbar()!!.importantForAccessibility) }
            } finally {
                fixture.onActivity { it.findViewById<View>(R.id.library_scan_progress).visibility = View.GONE }
            }
            fixture.onMain { assertTrue(selection.closeButton()!!.performClick()) }
            selection.expectEnded("selection closed during a scan")
        }
    }
}
