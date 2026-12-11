package com.iven.musicplayergo.photos

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.*
import androidx.core.graphics.drawable.toBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.R
import com.iven.musicplayergo.covers.*
import com.iven.musicplayergo.dialogs.NowPlaying
import com.iven.musicplayergo.extensions.toContentUri
import com.iven.musicplayergo.raptor.*
import com.iven.musicplayergo.regression.RegressionFixture
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Real picker authorization and playback; solid-color images make identity assertions exact. */
@RunWith(AndroidJUnit4::class)
class SharedSongPhotosDeviceTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private fun all(v: View): List<View> = listOf(v) +
        if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun texts() = WindowInspector.getGlobalWindowViews().flatMap(::all).filterIsInstance<TextView>()
    private fun click(f: RegressionFixture, label: String) {
        f.await("control " + label) { f.onMain { texts().any { it.text.toString() == label } } }
        f.onMain {
            var v: View = texts().last { it.text.toString() == label }
            if (v is Button) assertTrue(v.performClick()) else {
                while (v.parent is View && v.parent !is AdapterView<*>) v = v.parent as View
                val list = v.parent as AdapterView<*>
                assertTrue(list.performItemClick(v, list.getPositionForView(v), 0))
            }
        }
    }
    private fun systemClick(f: RegressionFixture, label: String, folder: Boolean = false) {
        ins.uiAutomation.waitForIdle(300, 5000)
        val bounds = Rect()
        f.await("picker " + label, 20000) {
            val nodes = PhotoSystemUi.nodes()
            val node = nodes.firstOrNull {
                it.packageName?.toString() == "com.google.android.documentsui" &&
                    it.text?.toString().equals(label, true)
            }
            node?.getBoundsInScreen(bounds)
            val consent = Rect()
            nodes.firstOrNull { it.text?.toString().equals("USE THIS FOLDER", true) }?.getBoundsInScreen(consent)
            if (node?.isVisibleToUser == true && !bounds.isEmpty &&
                (!folder || (!consent.isEmpty && bounds.bottom <= consent.top))) true
            else {
                if (folder) nodes.firstOrNull { it.isScrollable && it.viewIdResourceName?.endsWith("/dir_list") == true }
                    ?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                false
            }
        }
        ins.uiAutomation.executeShellCommand("input tap " + bounds.centerX() + " " + bounds.centerY()).use {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { stream -> stream.readBytes() }
        }
        ins.uiAutomation.waitForIdle(300, 5000)
    }
    private fun color(image: ImageView): Int? = image.drawable?.toBitmap(16, 16)?.getPixel(8, 8)
    private fun sameColor(actual: Int?, expected: Int): Boolean = actual != null &&
        listOf(Color.red(actual) - Color.red(expected), Color.green(actual) - Color.green(expected),
            Color.blue(actual) - Color.blue(expected)).all { kotlin.math.abs(it) <= 3 }
    private fun expectColor(f: RegressionFixture, image: ImageView, expected: Int, timeout: Long = 10000) {
        try { f.await("photo color " + expected, timeout) { f.onMain { sameColor(color(image), expected) } } }
        catch (failure: AssertionError) {
            screenshot("shared-photo-failure")
            throw AssertionError("Expected photo " + expected + ", actual " + f.onMain { color(image) } +
                ", audio position " + f.onMain { f.holder.playbackSnapshot()?.positionMs }, failure)
        }
    }
    private fun awaitDraw() {
        ins.waitForIdleSync()
        val drawn = java.util.concurrent.CountDownLatch(1)
        ins.runOnMainSync {
            android.view.Choreographer.getInstance().postFrameCallback {
                android.view.Choreographer.getInstance().postFrameCallback { drawn.countDown() }
            }
        }
        assertTrue("Photo updates are drawn before capture", drawn.await(5, java.util.concurrent.TimeUnit.SECONDS))
    }
    private fun screenshot(name: String) {
        awaitDraw()
        File(ins.targetContext.getExternalFilesDir(null), name + ".png").outputStream().use {
            ins.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
    private fun openPlayer(f: RegressionFixture): NowPlaying {
        f.onActivity { it.findViewById<View>(R.id.playing_song_container).performClick() }
        var sheet: NowPlaying? = null
        f.await("Now Playing") {
            f.onActivity { sheet = it.supportFragmentManager.findFragmentByTag(NowPlaying.TAG_MODAL) as? NowPlaying }
            sheet?.view != null
        }
        return sheet!!
    }

    @Test fun playerAndGameShareSongAlbumUnionRotationAndEditsWithoutRestartingMusic() {
        RegressionFixture.open(sharedAlbum = true).use { f ->
            val repo = PhotoRepositories.get(f.context)
            val song = f.tracks.getValue("A")
            val uri = song.id!!.toContentUri()
            val own = CoverTarget.Track(uri.toString())
            val album = CoverTarget.Album(song.albumId!!, song.artist, song.album)
            val songB = f.tracks.getValue("B")
            assertEquals("The fixtures really share an album", song.albumId, songB.albumId)
            val uriB = songB.id!!.toContentUri()
            val ownB = CoverTarget.Track(uriB.toString())
            val folder = "SharedSongPhotos_" + System.nanoTime()
            val images = mutableListOf<Uri>()
            val modes = f.context.getSharedPreferences("raptor_radio", 0)
            val previousMode = modes.all["playback_mode"] as? Boolean
            var game: RaptorRadioActivity? = null
            try {
                for ((index, shade) in listOf(Color.RED, Color.GREEN, Color.BLUE).withIndex()) {
                    val image = f.context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "shared_" + index + ".png")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/" + folder + "/")
                    })!!
                    images += image
                    val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(shade) }
                    try { f.context.contentResolver.openOutputStream(image)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
                    finally { bitmap.recycle() }
                }
                f.play("A")
                f.expectPlaying("A")
                val player = f.onMain { f.player.also { it.isLooping = true } }
                assertFalse("Stopping before the player sheet attaches must not access its child manager",
                    f.onMain { NowPlaying().isEditingPhotos })
                val sheet = openPlayer(f)
                val cover = sheet.requireView().findViewById<ImageView>(R.id.np_cover)
                assertEquals(View.IMPORTANT_FOR_ACCESSIBILITY_YES, cover.importantForAccessibility)
                f.onMain { assertTrue(cover.performClick()) }
                f.await("captured song photo target") { f.onMain {
                    (sheet.childFragmentManager.findFragmentByTag("player-song-photos") as? PhotoSourcesDialogFragment)
                        ?.arguments?.photoTarget() == own
                } }
                click(f, f.context.getString(R.string.photo_choose_song_photos))
                click(f, f.context.getString(R.string.photo_choose_folder))
                click(f, f.context.getString(R.string.photo_select_folder))
                f.onMain { assertTrue("System photo picker keeps music playing", player.isPlaying) }
                // Navigate out of any remembered folder before finding the owned directory.
                systemClick(f, "Pictures")
                systemClick(f, folder, true)
                systemClick(f, "USE THIS FOLDER")
                f.await("consent names owned folder") { PhotoSystemUi.nodes().any {
                    it.viewIdResourceName?.endsWith("alertTitle") == true && it.text?.contains(folder) == true
                } }
                systemClick(f, "ALLOW")
                click(f, f.context.getString(R.string.photo_add_confirm))
                f.await("source attached to the song") { repo.snapshot(own).second.isNotEmpty() }
                val source = repo.snapshot(own).second.single()
                val candidates = runBlocking { PhotoCandidateProvider(f.context).enumerate(source).photos.sortedBy { it.uri } }
                assertEquals(3, candidates.size)
                repo.attach(album, repo.request(album), source)
                repo.exclude(own, candidates[2].id) // Song: red, green.
                repo.exclude(album, candidates[0].id) // Album: green, blue.
                val shared = runBlocking { SongPhotos.open(f.context, uri) }!!
                assertEquals("Union removes the overlapping green photo", candidates.map { it.uri }, shared.photos.map { it.uri })
                assertTrue(shared.songSpecific)
                click(f, f.context.getString(R.string.photo_close))
                f.onMain { assertSame("Photo selection retains the actual player", player, f.player); assertTrue(player.isPlaying) }
                f.onMain { f.holder.pauseMediaPlayer(); f.holder.seekTo(0, false, false) }
                f.await("paused first-photo baseline") { f.onMain { !player.isPlaying && player.currentPosition < 500 } }
                expectColor(f, cover, Color.RED)
                lateinit var mini: ImageView
                f.onActivity { mini = it.findViewById(R.id.playing_cover) }
                expectColor(f, mini, Color.RED)
                screenshot("shared-player-song-photo")
                f.onMain { f.holder.resumeOrPause() }
                expectColor(f, cover, Color.GREEN, 12000) // Natural elapsed playback, not a test timer.
                f.onMain { f.holder.pauseMediaPlayer() }
                val pausedAt = f.onMain { player.currentPosition }
                val until = android.os.SystemClock.elapsedRealtime() + 1800
                while (android.os.SystemClock.elapsedRealtime() < until) {
                    f.onMain { assertFalse(player.isPlaying); assertEquals(Color.GREEN, color(cover)) }
                    android.os.SystemClock.sleep(100)
                }
                f.onMain { assertTrue(kotlin.math.abs(player.currentPosition - pausedAt) < 200); f.holder.seekTo(17000, false, false) }
                expectColor(f, cover, Color.BLUE)
                expectColor(f, mini, Color.BLUE)
                screenshot("shared-player-album-photo")
                f.onMain { f.holder.seekTo(25000, false, false) }
                expectColor(f, cover, Color.RED) // Three-image union loops after 24 seconds.
                repo.feature(own, repo.request(own), candidates[1].id)
                f.onMain { f.holder.seekTo(0, false, false) }
                expectColor(f, cover, Color.GREEN)
                assertEquals(candidates[1].uri, runBlocking { SongPhotos.open(f.context, uri) }!!.photos.first().uri)

                // Two actual MediaStore songs share the album; a song ID change still refreshes.
                f.context.contentResolver.query(uriB, arrayOf(MediaStore.Audio.Media.ALBUM_ID), null, null, null)!!.use {
                    assertTrue(it.moveToFirst())
                    assertEquals("The fixtures really share an album", song.albumId, it.getLong(0))
                }
                repo.attach(ownB, repo.request(ownB), source)
                repo.exclude(ownB, candidates[0].id)
                repo.exclude(ownB, candidates[1].id)
                f.onActivity { it.onPlaylistSelected(listOf(song, songB)) }
                f.expectPlaying("A")
                f.onMain { sheet.requireView().findViewById<View>(R.id.np_skip_next).performClick() }
                f.expectPlaying("B")
                expectColor(f, cover, Color.BLUE)
                f.onMain { sheet.requireView().findViewById<View>(R.id.np_skip_prev).performClick() }
                f.expectPlaying("A")
                expectColor(f, cover, Color.GREEN)
                f.onMain { sheet.dismiss() }
                f.await("sheet dismissed") { f.onMain { !sheet.isAdded } }
                modes.edit().putBoolean("playback_mode", true).commit()
                val beforeGame = f.onMain { f.player }
                val monitor = ins.addMonitor(RaptorRadioActivity::class.java.name, null, false)
                try {
                    f.onActivity { it.findViewById<View>(R.id.library_raptor_radio).performClick() }
                    game = monitor.waitForActivityWithTimeout(15000) as RaptorRadioActivity
                } finally { ins.removeMonitor(monitor) }
                val active = game!!
                val strip = active.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos)
                f.await("game uses same first photo and union") { f.onMain {
                    strip.counter.text.toString() == "1/3" && color(strip.image) == Color.GREEN
                } }
                f.onMain { assertSame(beforeGame, f.player); assertTrue(f.player.isPlaying) }
                f.await("game is ready before recording the shared photo", 20000) { f.onMain {
                    active.findViewById<View>(R.id.raptor_game_primary).isEnabled
                } }
                val jump = active.findViewById<View>(R.id.raptor_game_jump)
                awaitDraw()
                fun bounds(view: View): Rect {
                    val location = IntArray(2).also(view::getLocationOnScreen)
                    return Rect(location[0], location[1], location[0] + view.width, location[1] + view.height)
                }
                f.onMain {
                    // On a short screen the existing ScrollView exposes the controls;
                    // record that actual viewport, not a clipped initial layout.
                    val window = Rect().also(jump::getWindowVisibleDisplayFrame)
                    val delta = bounds(jump).bottom - window.bottom
                    if (delta > 0) {
                        val scroll = active.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ScrollView
                        scroll.scrollBy(0, delta + (8 * active.resources.displayMetrics.density).toInt())
                    }
                }
                awaitDraw()
                f.await("full Jump target and runway remain visible") { f.onMain {
                    val window = Rect().also(jump::getWindowVisibleDisplayFrame)
                    val stage = active.findViewById<View>(R.id.raptor_game_stage)
                    window.contains(bounds(jump)) && window.contains(bounds(stage))
                } }
                f.onMain {
                    val mute = active.findViewById<View>(R.id.raptor_game_mute)
                    val pause = active.findViewById<View>(R.id.raptor_game_pause)
                    assertTrue("Pause, Mute, Jump keep their order", pause.right <= mute.left && mute.right <= jump.left)
                    assertTrue("Jump stays the largest control", jump.width > mute.width && jump.width > pause.width)
                    assertTrue("Jump retains its 64dp height", jump.height >= 64 * active.resources.displayMetrics.density)
                }
                screenshot("shared-raptor-same-photos")
                f.onMain { strip.performClick() }
                click(f, "选择歌曲照片")
                f.await("game edits original shared target") { f.onMain {
                    active.supportFragmentManager.findFragmentByTag("raptor-sources")?.arguments?.photoTarget() == own
                } }
                val albumBefore = repo.snapshot(album)
                f.await("shared source row finishes loading") { f.onMain {
                    texts().filterIsInstance<Button>().any {
                        it.text.toString().startsWith(source.displayName().resolve(f.context) + "\n")
                    }
                } }
                f.onMain {
                    val sourceRow = texts().filterIsInstance<Button>().first {
                        it.text.toString().startsWith(source.displayName().resolve(f.context) + "\n")
                    }
                    assertTrue(sourceRow.performClick())
                }
                click(f, f.context.getString(R.string.photo_remove_here))
                f.await("game removes the shared song source") { repo.snapshot(own).second.isEmpty() }
                click(f, f.context.getString(R.string.photo_close))
                f.await("game falls back to remaining shared album collection") { f.onMain { strip.counter.text.toString() == "1/2" } }
                assertEquals("Removing song source leaves album ownership intact", albumBefore, repo.snapshot(album))
                f.onMain { active.finish() }
                game = null
                f.await("same player returns from game") { f.onMain { f.player === beforeGame && f.player.isPlaying } }
                f.onMain { f.holder.seekTo(0, true, true) }
                val reopened = openPlayer(f)
                expectColor(f, reopened.requireView().findViewById(R.id.np_cover), Color.GREEN)
                val persisted = runBlocking { SongPhotos.open(f.context, uri) }!!
                assertEquals(listOf(candidates[1].uri, candidates[2].uri), persisted.photos.map { it.uri })
                // Both consumers reject an already-open selection after a source revision changes.
                repo.exclude(album, candidates[1].id)
                try {
                    runBlocking { persisted.bitmap(persisted.photos.first()) }
                    fail("Stale photo snapshot must be rejected")
                } catch (_: PhotoScopeException) { }
                f.onMain { f.holder.seekTo(0, true, true) }
                expectColor(f, reopened.requireView().findViewById(R.id.np_cover), Color.BLUE)
                f.context.contentResolver.releasePersistableUriPermission(Uri.parse(source.uris.single()),
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                repo.refresh(album)
                assertNull("Revoked sources are unavailable to both views", runBlocking { SongPhotos.open(f.context, uri) })
                f.await("revoked photo clears from the player") { f.onMain {
                    !sameColor(color(reopened.requireView().findViewById(R.id.np_cover)), Color.BLUE)
                } }
                f.onMain { reopened.dismiss() }
            } finally {
                f.onMain { game?.finish() }
                listOf(own, ownB, album).forEach { repo.deleteTarget(it) }
                images.forEach { f.context.contentResolver.delete(it, null, null) }
                modes.edit().apply {
                    if (previousMode == null) remove("playback_mode") else putBoolean("playback_mode", previousMode)
                }.commit()
            }
        }
    }

    @Test fun sharedArtworkFallbackAndUnavailableCollectionDoNotRevealOldPhotos() {
        RegressionFixture.open().use { f ->
            val song = f.tracks.getValue("A")
            val uri = song.id!!.toContentUri()
            val own = CoverTarget.Track(uri.toString())
            val album = CoverTarget.Album(song.albumId!!, song.artist, song.album)
            val scopes = PhotoRepositories.get(f.context)
            val covers = CoverRepositories.get(f.context)
            val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
            try {
                assertTrue(covers.setCover(album, CoverImageInput.CroppedBitmap(bitmap), CoverSource.USER_SELECTED) is CoverResult.Success)
                f.preferences.isCovers = false
                val photos = runBlocking { SongPhotos.open(f.context, uri) }!!
                assertTrue("Legacy WebP artwork retains its color within compression rounding",
                    sameColor(runBlocking { photos.bitmap(photos.photos.single()) }!!.getPixel(0, 0), Color.MAGENTA))
                f.play("A")
                f.expectPlaying("A")
                val sheet = openPlayer(f)
                expectColor(f, sheet.requireView().findViewById(R.id.np_cover), Color.MAGENTA)
                val missing = "content://com.android.externalstorage.documents/tree/primary%3AMissingSharedPhotos"
                scopes.attach(own, scopes.request(own), PhotoSource("missing-shared", "Missing fixture",
                    PhotoSourceKind.DIRECTORY, listOf(missing), false))
                assertNull(runBlocking { SongPhotos.open(f.context, uri) })
                f.await("unavailable explicit collection clears existing artwork") { f.onMain {
                    !sameColor(color(sheet.requireView().findViewById(R.id.np_cover)), Color.MAGENTA)
                } }
                f.onMain { sheet.dismiss() }
            } finally {
                bitmap.recycle()
                scopes.deleteTarget(own)
                covers.removeCover(album)
            }
        }
    }
}
