package com.iven.musicplayergo.raptor

import android.graphics.Bitmap
import android.graphics.Rect
import android.content.ContentValues
import android.net.Uri
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.*
import androidx.core.widget.doAfterTextChanged
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.GoConstants
import com.iven.musicplayergo.R
import com.iven.musicplayergo.covers.CoverTarget
import com.iven.musicplayergo.photos.*
import com.iven.musicplayergo.regression.RegressionFixture
import com.iven.musicplayergo.utils.Popups
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class RaptorFinalUiTest {
    @get:org.junit.Rule val playMode = RaptorPlayModeRule()
    private val ins=InstrumentationRegistry.getInstrumentation()
    private fun children(v:View):List<View> = listOf(v) + if(v is ViewGroup) (0 until v.childCount).flatMap { children(v.getChildAt(it)) } else emptyList()
    private fun texts()=WindowInspector.getGlobalWindowViews().flatMap(::children).filterIsInstance<TextView>()
    private fun click(text:String) {
        val v=texts().last { it.text.toString()==text }
        if(v is Button) v.performClick() else (v.parent as ListView).let { it.performItemClick(v,it.getPositionForView(v),0) }
    }
    private fun systemClick(f:RegressionFixture,text:String, scrollToFolder:Boolean = false) {
        ins.uiAutomation.waitForIdle(300, 5000)
        if (scrollToFolder) {
            // DocumentsUI retains its scroll position between picker visits. A new
            // owned folder may sort above it, so a forward-only search can miss it.
            f.await("folder list starts at its beginning", 15000) {
                val folders = PhotoSystemUi.nodes().firstOrNull {
                    it.viewIdResourceName?.endsWith("/dir_list") == true
                } ?: return@await false
                val moved = folders.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                if (moved) ins.uiAutomation.waitForIdle(300, 5000)
                !moved
            }
        }
        val bounds = Rect()
        f.await("system $text", 15000) {
            val nodes = PhotoSystemUi.nodes()
            val node = nodes.firstOrNull {
                it.packageName?.toString() == "com.google.android.documentsui" &&
                    it.text?.toString().equals(text, true)
            }
            if (node?.refresh() == true) {
                node.getBoundsInScreen(bounds)
                val consentBounds = Rect()
                nodes.firstOrNull { it.text?.toString().equals("USE THIS FOLDER", true) }?.getBoundsInScreen(consentBounds)
                val toolbarBounds = Rect()
                nodes.firstOrNull { it.viewIdResourceName == "com.google.android.documentsui:id/toolbar" }
                    ?.getBoundsInScreen(toolbarBounds)
                if (node.isVisibleToUser && !bounds.isEmpty && (!scrollToFolder ||
                        (bounds.top >= toolbarBounds.bottom && !consentBounds.isEmpty && bounds.bottom <= consentBounds.top))) return@await true
                if (scrollToFolder && !bounds.isEmpty && bounds.top < toolbarBounds.bottom && !consentBounds.isEmpty) {
                    // RecyclerView may report a folder behind the collapsing toolbar
                    // as visible. Move it below that overlay before tapping. A whole
                    // page backwards can oscillate at the same page boundary.
                    val start = (toolbarBounds.bottom + consentBounds.top) / 2
                    val distance = (toolbarBounds.bottom - bounds.top + 48)
                        .coerceAtMost((consentBounds.top - start) / 2)
                    ins.uiAutomation.executeShellCommand(
                        "input swipe ${consentBounds.centerX()} $start ${consentBounds.centerX()} ${start + distance} 250"
                    ).use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { stream -> stream.readBytes() } }
                    ins.uiAutomation.waitForIdle(300, 5000)
                    return@await false
                }
            }
            // DocumentsUI exposes off-screen folder nodes. Scroll them above the
            // pinned consent button before tapping, never tap their off-screen bounds.
            if (scrollToFolder) {
                // Narrow layouts expose a scrollable outer shell before the folder grid.
                // Scroll the actual directory list so folders below the consent bar become visible.
                val folders = nodes.firstOrNull { it.isScrollable && it.viewIdResourceName?.endsWith("/dir_list") == true }
                    ?: nodes.firstOrNull { it.isScrollable }
                folders?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                ins.uiAutomation.waitForIdle(300, 5000)
            }
            false
        }
        ins.uiAutomation.executeShellCommand("input tap ${bounds.centerX()} ${bounds.centerY()}").use {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { stream -> stream.readBytes() }
        }
        ins.uiAutomation.waitForIdle(300,5000)
    }
    private fun shot(name:String) {
        ins.waitForIdleSync()
        val drawn = java.util.concurrent.CountDownLatch(1)
        ins.runOnMainSync {
            android.view.Choreographer.getInstance().postFrameCallback {
                android.view.Choreographer.getInstance().postFrameCallback { drawn.countDown() }
            }
        }
        assertTrue("The updated view was drawn before capture", drawn.await(5, java.util.concurrent.TimeUnit.SECONDS))
        File(ins.targetContext.getExternalFilesDir(null),"$name.png").outputStream().use { ins.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG,100,it) }
    }
    private fun screenBounds(view: View): Rect {
        val position = IntArray(2)
        view.getLocationOnScreen(position)
        return Rect(position[0], position[1], position[0] + view.width, position[1] + view.height)
    }
    private fun fixedGeometry(game: RaptorRadioActivity): Map<String, Rect> {
        val bounds = listOf(R.id.raptor_game_stage, R.id.raptor_game_photos,
            R.id.raptor_game_pause, R.id.raptor_game_mute, R.id.raptor_game_jump).associate {
            game.resources.getResourceEntryName(it) to screenBounds(game.findViewById(it))
        }
        val strip = game.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos)
        return bounds + ("photo_frame" to screenBounds(strip.image.parent as View))
    }
    @Test fun normalEntryPhotosRetryAndMetadataFallback() {
        RegressionFixture.open().use { f ->
            val song=f.tracks.getValue("A")
            val target=f.context.contentResolver.query(android.content.ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, requireNotNull(song.id)),arrayOf(MediaStore.Audio.Media.ALBUM_ID,MediaStore.Audio.Media.ARTIST,MediaStore.Audio.Media.ALBUM),null,null,null)!!.use {
                it.moveToFirst(); CoverTarget.Album(it.getLong(0),it.getString(1),it.getString(2))
            }
            assertTrue("Album exists: $target",targetExists(f.context,target))
            val repo=PhotoRepositories.get(f.context)
            val folder="RaptorPhotos_${System.nanoTime()}"
            val owned=mutableListOf<Uri>()
            var game:RaptorRadioActivity?=null
            fun openGame():RaptorRadioActivity {
                val monitor=ins.addMonitor(RaptorRadioActivity::class.java.name,null,false)
                f.onActivity { a ->
                    val popup=Popups.createSongPopup(a,a.findViewById(android.R.id.content),song,GoConstants.ARTIST_VIEW)
                    popup.show(); assertTrue(popup.menu.performIdentifierAction(R.id.raptor_play_song,0)); popup.dismiss()
                }
                val g=monitor.waitForActivityWithTimeout(5000) as RaptorRadioActivity
                ins.removeMonitor(monitor)
                f.await("track ready",20000) { f.onMain { g.findViewById<View>(R.id.raptor_game_primary).isEnabled } }
                ins.waitForIdleSync()
                return g
            }
            try {
                for(i in 1..5) {
                    val uri=f.context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME,"photo_$i.jpg"); put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg"); put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/$folder/")
                    })!!
                    owned+=uri
                    f.context.contentResolver.openOutputStream(uri)!!.use { out -> ins.context.assets.open("raptor-photo-$i.jpg").use { it.copyTo(out) } }
                }
                f.onActivity { PhotoSourcesDialogFragment.newInstance(target,song.album ?: "Album").showNow(it.supportFragmentManager,"raptor-source") }
                f.await("add photos") { f.onMain { texts().any { it.text.toString()==ins.targetContext.getString(R.string.photo_add) } } }; f.onMain { click(ins.targetContext.getString(R.string.photo_add)) }
                f.await("folder menu") { f.onMain { texts().any { it.text.toString()==ins.targetContext.getString(R.string.photo_choose_folder) } } }; f.onMain { click(ins.targetContext.getString(R.string.photo_choose_folder)) }
                f.await("choose folder") { f.onMain { texts().any { it.text.toString()==ins.targetContext.getString(R.string.photo_select_folder) } } }; f.onMain { click(ins.targetContext.getString(R.string.photo_select_folder)) }
                systemClick(f,"Pictures"); systemClick(f,folder, scrollToFolder = true)
                f.await("owned folder opened") { PhotoSystemUi.nodes().any { it.text?.toString() == "Files in $folder" } }
                systemClick(f,"USE THIS FOLDER")
                f.await("consent is restricted to the owned folder") {
                    PhotoSystemUi.nodes().any { it.viewIdResourceName?.endsWith("alertTitle") == true && it.text?.contains(folder) == true }
                }
                systemClick(f,"ALLOW")
                f.await("confirmation") { f.onMain { texts().any { it.text.toString()==ins.targetContext.getString(R.string.photo_add_confirm) } } }
                f.onMain { click(ins.targetContext.getString(R.string.photo_add_confirm)) }
                f.await("source saved") { repo.snapshot(target).second.isNotEmpty() }
                f.onActivity { (it.supportFragmentManager.findFragmentByTag("raptor-source") as PhotoSourcesDialogFragment).dismiss() }
                game=openGame(); val g=game!!
                val strip=g.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos)
                val stage=g.findViewById<RaptorStageView>(R.id.raptor_game_stage)
                f.onMain {
                    assertEquals("1/5",strip.counter.text.toString())
                    val pause=g.findViewById<View>(R.id.raptor_game_pause);val mute=g.findViewById<View>(R.id.raptor_game_mute);val jump=g.findViewById<View>(R.id.raptor_game_jump)
                    assertTrue(pause.left<mute.left && mute.left<jump.left)
                    assertEquals(pause.width*2f,jump.width.toFloat(),2f)
                    val density=g.resources.displayMetrics.density
                    val screenWidth = g.resources.displayMetrics.widthPixels / density
                    assertEquals(64f, jump.height / density, 1f)
                    assertEquals("The runway retains 16dp margins", screenWidth - 32f, stage.width / density, 1f)
                    assertEquals("The runway retains the design aspect ratio", stage.width * 152f / 328f, stage.height.toFloat(), 2f)
                    assertEquals(136f, strip.image.height / density, 1f)
                    assertEquals(6f, (mute.left - pause.right) / density, 1f)
                    assertEquals(6f, (jump.left - mute.right) / density, 1f)
                }
                val geometry = f.onMain { fixedGeometry(g) }
                val counterBounds = f.onMain { screenBounds(strip.counter) }
                shot("photos-1-of-5")
                val companionPrefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(f.context)
                companionPrefs.edit().putBoolean(RaptorCompanion.ENABLED, true).commit()
                f.await("corner companion with real photos") { f.onMain { strip.companionPlacement == CompanionPlacement.CORNER } }
                shot("companion-photos-corner")
                val observed=linkedSetOf("1/5")
                var autoJump=true
                f.onMain {
                    strip.counter.doAfterTextChanged { observed += it.toString() }
                    g.findViewById<TextView>(R.id.raptor_game_score).doAfterTextChanged {
                        val run=stage.run
                        if(autoJump && RaptorPhotoJumpDriver.shouldJump(run)) g.findViewById<View>(R.id.raptor_game_jump).performClick()
                        if(autoJump && run.clearedCheckpoints>=4) { autoJump=false;g.findViewById<View>(R.id.raptor_game_pause).performClick() }
                    }
                    g.findViewById<View>(R.id.raptor_game_primary).performClick()
                }
                // Capture only outside auto-play: synchronous screenshots can delay a
                // frame past the audio-clock jump window before the score observer runs.
                f.await("five photos",20000) { f.onMain {
                    assertNotEquals("Auto-play ended at checkpoint ${stage.run.clearedCheckpoints}, photo ${strip.counter.text}",
                        RaptorPhase.OVER, stage.run.phase)
                    strip.counter.text.toString()=="5/5" && stage.run.phase==RaptorPhase.PAUSED
                } }
                assertEquals(listOf("1/5","2/5","3/5","4/5","5/5"),observed.toList())
                f.onMain {
                    assertEquals("Photo changes keep the frame, stage and controls fixed on screen", geometry, fixedGeometry(g))
                    assertEquals("Photo changes keep the counter fixed", counterBounds, screenBounds(strip.counter))
                }
                shot("photos-5-of-5")
                shot("companion-photos-5-of-5")
                f.onMain { assertEquals(0f,strip.image.translationX,0f);g.findViewById<View>(R.id.raptor_game_primary).performClick() }
                f.await("collision",10000) { f.onMain { stage.run.phase==RaptorPhase.OVER } }
                f.onMain { assertEquals("5/5",strip.counter.text.toString());g.findViewById<View>(R.id.raptor_game_primary).performClick() }
                f.await("retry reloads first photo") { f.onMain { strip.image.visibility == View.VISIBLE && strip.counter.text.toString() == "1/5" } }
                f.onMain { g.findViewById<View>(R.id.raptor_game_pause).performClick() }
                shot("photos-retry")
                f.onMain { g.finish() };game=null
                // A bound source can contain no decodable photos. It must use the same
                // metadata fallback as an album with no source, without showing 0/5.
                owned.forEach { uri ->
                    f.context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(byteArrayOf(1, 2, 3)) }
                }
                assertTrue("The unreadable-photo case still has a bound source", repo.snapshot(target).second.isNotEmpty())
                game=openGame()
                fun assertAlbumFallback() {
                    f.onMain {
                        assertEquals("Album fallback must not move the frame, stage or controls", geometry, fixedGeometry(game!!))
                        val fallback=game!!.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos)
                        assertEquals(target.albumTitleSnapshot,fallback.album.text.toString());assertEquals(View.INVISIBLE,fallback.counter.visibility);assertEquals(View.INVISIBLE,fallback.progress.visibility);assertEquals(View.GONE,fallback.image.visibility)
                    }
                }
                assertAlbumFallback()
                f.await("unreadable photos show companion") { f.onMain {
                    game!!.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos).companionPlacement == CompanionPlacement.FULL
                } }
                shot("unreadable-photos-real-album")
                f.onMain { game!!.finish() };game=null
                repo.snapshot(target).second.forEach { repo.remove(target,it.id) }
                game=openGame()
                assertAlbumFallback()
                shot("no-photos-real-album")
            } finally {
                f.onMain { game?.finish() }
                androidx.preference.PreferenceManager.getDefaultSharedPreferences(f.context).edit()
                    .remove(RaptorCompanion.ENABLED).remove(RaptorCompanion.ALTERNATE).commit()
                repo.snapshot(target).second.forEach { repo.remove(target,it.id) }
                owned.forEach { f.context.contentResolver.delete(it,null,null) }
            }
        }
    }
    @Test fun themesKeepOriginalColorsAndMissingAlbumIsUnknown() = ins.runOnMainSync {
        val strip=RaptorPhotoStrip(ins.targetContext)
        val photos=(1..5).map { Bitmap.createBitmap(10,10,Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.RED) } }
        strip.bind(photos,"Real album")
        for(theme in listOf("drift","groove","surge","neutral")) {
            strip.present(4,theme,false);assertEquals("5/5",strip.counter.text.toString());assertNull(strip.image.colorFilter)
            assertEquals(android.graphics.Color.RED,(strip.image.drawable as android.graphics.drawable.BitmapDrawable).bitmap.getPixel(5,5))
        }
        strip.present(99,"neutral",false);assertEquals("5/5",strip.counter.text.toString())
        strip.bind(photos + photos.first(), "More than five photos")
        strip.present(5, "groove", false)
        assertEquals("6/6", strip.counter.text.toString())
        assertEquals("The progress row stays bounded on a narrow screen", 5, strip.progress.childCount)
        assertEquals("6", (strip.progress.getChildAt(4) as TextView).text.toString())
        for (missingName in listOf(null, "", "   ", "<unknown>")) {
            strip.bind(emptyList(), missingName)
            assertEquals(ins.targetContext.getString(R.string.raptor_unknown_album), strip.album.text.toString())
            assertEquals(View.INVISIBLE, strip.counter.visibility)
            assertEquals(View.INVISIBLE, strip.progress.visibility)
            assertEquals(View.GONE, strip.image.visibility)
            assertEquals(View.VISIBLE, strip.album.visibility)
        }
        strip.bind(emptyList(), "  Actual album title  ")
        for (theme in listOf("drift", "groove", "surge", "neutral")) {
            strip.present(99, theme, false)
            assertEquals("Actual album title", strip.album.text.toString())
            assertEquals(View.INVISIBLE, strip.counter.visibility)
            assertEquals(View.INVISIBLE, strip.progress.visibility)
        }
    }
}




