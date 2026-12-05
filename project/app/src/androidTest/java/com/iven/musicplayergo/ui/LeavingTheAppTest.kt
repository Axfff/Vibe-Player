package com.iven.musicplayergo.ui

import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.Button
import android.widget.ScrollView
import androidx.appcompat.widget.Toolbar
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iven.musicplayergo.GoConstants
import com.iven.musicplayergo.R
import com.iven.musicplayergo.regression.RegressionFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** How the app is left: Back on the first tab, never a stray tap. */
@RunWith(AndroidJUnit4::class)
class LeavingTheAppTest {

    @Test
    fun rootTabsHaveNoCloseButtonAndBackOnTheFirstTabLeaves() {
        RegressionFixture.open().use { fixture ->
            // Counted by name so a tab without a toolbar does not stall the wait.
            val toolbarTabs = setOf(GoConstants.ARTISTS_TAB, GoConstants.ALBUM_TAB, GoConstants.SONGS_TAB, GoConstants.FOLDERS_TAB, GoConstants.SETTINGS_TAB)
            val expected = fixture.preferences.activeTabs.count { it in toolbarTabs }
            fixture.await("every root tab laid out") { fixture.onMain { rootToolbars(fixture).size == expected } }
            fixture.onMain {
                rootToolbars(fixture).forEach { assertNull("Root tab ${it.title} shows no close button", it.navigationIcon) }
                assertFalse("Nothing is playing", fixture.holder.isPlaying)
            }
            fixture.onActivity {
                it.onBackPressedDispatcher.onBackPressed()
                assertTrue("Back on the first tab leaves the app", it.isFinishing)
            }
        }
    }

    @Test
    fun backWhilePlayingAsksBeforeLeaving() {
        RegressionFixture.open().use { fixture ->
            fixture.play("A", "B")
            fixture.expectPlaying("A")
            fixture.onActivity {
                it.onBackPressedDispatcher.onBackPressed()
                assertFalse("Playback is not cut off by Back", it.isFinishing)
            }
            fun cancel(): Button? = WindowInspector.getGlobalWindowViews().asReversed()
                .mapNotNull { it.findViewById<Button>(android.R.id.button3) }.firstOrNull { it.isShown }
            fixture.await("stop-playback question") { fixture.onMain { cancel() != null } }
            fixture.onMain { assertTrue(cancel()!!.performClick()) }
            fixture.await("question dismissed") { fixture.onMain { cancel() == null } }
            fixture.onActivity { assertFalse(it.isFinishing) }
            assertTrue("Cancel keeps the music playing", fixture.onMain { fixture.holder.isPlaying })
        }
    }

    @Test
    fun rootToolbarsHaveNoCloseButtonInEitherOrientation() {
        listOf(false, true).forEach { landscape ->
            themed(landscape = landscape) { context ->
                listOf(R.layout.fragment_music_containers, R.layout.fragment_all_music, R.layout.fragment_settings).forEach { layout ->
                    val toolbar = context.inflate(layout).findViewById<Toolbar>(R.id.search_toolbar)
                    assertNull("${context.resources.getResourceEntryName(layout)} landscape=$landscape", toolbar.navigationIcon)
                }
            }
        }
    }

    private fun rootToolbars(fixture: RegressionFixture): List<Toolbar> {
        var toolbars = emptyList<Toolbar>()
        fixture.onActivity { activity ->
            toolbars = activity.supportFragmentManager.fragments.mapNotNull { it.view?.findViewById<Toolbar>(R.id.search_toolbar) }
        }
        return toolbars
    }

    @Test
    fun emptyLibraryStateDoesNotQuitWhenTapped() {
        RegressionFixture.open().use { fixture ->
            fixture.tracks.keys.toList().forEach(fixture::deleteAudio)
            fixture.refreshLibrary()
            fun emptyState(): View? {
                var view: View? = null
                fixture.onActivity { view = it.supportFragmentManager.findFragmentByTag(GoConstants.ERROR_FRAGMENT_TAG)?.view }
                return view
            }
            fixture.await("empty state shown") { fixture.onMain { emptyState()?.isShown == true } }
            fixture.onMain {
                val root = emptyState() as ViewGroup
                val body = root.getChildAt(root.childCount - 1)
                assertFalse(root.hasOnClickListeners())
                assertFalse(body.hasOnClickListeners())
                assertFalse("A tap on the message does nothing", body.performClick())
                assertTrue("A long message scrolls", body is ScrollView)
                assertEquals(fixture.context.getString(R.string.content_close_app),
                    root.findViewById<Toolbar>(R.id.error_toolbar).navigationContentDescription?.toString())
            }
            fixture.onActivity { activity ->
                assertFalse(activity.isFinishing)
                assertTrue("Recovery shortcuts stay available", activity.findViewById<View>(R.id.library_scan_music).isShown)
            }
        }
    }
}
