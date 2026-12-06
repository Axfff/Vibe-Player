package com.iven.musicplayergo.photos

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.*
import androidx.core.widget.doAfterTextChanged
import androidx.test.core.app.ActivityScenario
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.R
import com.iven.musicplayergo.covers.*
import com.iven.musicplayergo.regression.RegressionFixture
import com.iven.musicplayergo.extensions.toContentUri
import com.iven.musicplayergo.raptor.RaptorRadioActivity
import com.iven.musicplayergo.raptor.RaptorPhotoStrip
import com.iven.musicplayergo.raptor.RaptorStageView
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.security.MessageDigest

/** Real DocumentsUI consent and provider I/O. Synthetic colored images test mechanics,
 * not model quality; the optional licensed four-case inference test is separate. */
@RunWith(AndroidJUnit4::class)
class PhotoAuthorizedFlowTest {
    @get:org.junit.Rule val playMode = com.iven.musicplayergo.raptor.RaptorPlayModeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun descendants(view: View): List<View> = listOf(view) +
        if (view is ViewGroup) (0 until view.childCount).flatMap { descendants(view.getChildAt(it)) } else emptyList()
    private fun views() = WindowInspector.getGlobalWindowViews().flatMap(::descendants)
    private fun texts() = views().filterIsInstance<TextView>().map { it.text.toString() }
    private fun click(label: String) = clickMatching { it == label }
    private fun clickMatching(match: (String) -> Boolean) {
        val view = views().filterIsInstance<TextView>().last { match(it.text.toString()) }
        if (view is Button) assertTrue(view.performClick()) else {
            val parent = view.parent as ListView
            assertTrue(parent.performItemClick(view, parent.getPositionForView(view), 0))
        }
    }
    private fun systemClick(f: RegressionFixture, label: String, scrollToFolder: Boolean = false) {
        val bounds = android.graphics.Rect()
        instrumentation.uiAutomation.waitForIdle(300, 5_000)
        try { f.await("system control $label", 20_000) {
            val nodes = PhotoSystemUi.nodes()
            val node = nodes.firstOrNull { it.text?.toString().equals(label, ignoreCase = true) }
            val consent = android.graphics.Rect()
            nodes.firstOrNull { it.text?.toString().equals("USE THIS FOLDER", true) }?.getBoundsInScreen(consent)
            node?.getBoundsInScreen(bounds)
            if (node != null && node.isVisibleToUser && !bounds.isEmpty && (!scrollToFolder ||
                    (bounds.top >= 0 && !consent.isEmpty && bounds.bottom <= consent.top))) return@await true
            // Repeated runs leave empty test directories. Bring the actual folder row
            // above DocumentsUI's fixed consent button before using its screen bounds.
            if (scrollToFolder) {
                val folders = nodes.firstOrNull { it.isScrollable && it.viewIdResourceName?.endsWith("/dir_list") == true }
                    ?: nodes.firstOrNull { it.isScrollable }
                folders?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                instrumentation.uiAutomation.waitForIdle(300, 5_000)
            }
            false
        } } catch (e: AssertionError) { PhotoSystemUi.diagnose(); throw e }
        // Tap bounds read from the actual accessibility node, including breadcrumb links
        // whose text node does not implement ACTION_CLICK itself.
        instrumentation.uiAutomation.executeShellCommand("input tap ${bounds.centerX()} ${bounds.centerY()}").use {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { stream -> stream.readBytes() }
        }
        instrumentation.waitForIdleSync()
        instrumentation.uiAutomation.waitForIdle(300, 5_000)
    }
    @Test fun runnerRevealsFiveAuthorizedAlbumPhotosInOrder() {
        RegressionFixture.open().use { f ->
            val song = f.tracks.getValue("A")
            val target = f.context.contentResolver.query(checkNotNull(song.id).toContentUri(),
                arrayOf(MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM),
                null, null, null)!!.use {
                check(it.moveToFirst()); CoverTarget.Album(it.getLong(0), it.getString(1), it.getString(2))
            }
            val folder = "RaptorPhotos_${System.nanoTime()}"
            val colors = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW, Color.CYAN)
            val owned = mutableListOf<Uri>()
            val resolver = f.context.contentResolver
            try {
                colors.forEachIndexed { index, color ->
                    val uri = checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "photo_$index.png")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/$folder/")
                    }))
                    owned += uri
                    val image = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
                    image.eraseColor(color)
                    checkNotNull(resolver.openOutputStream(uri)).use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    image.recycle()
                }
                f.onActivity {
                    PhotoSourcesDialogFragment.newInstance(target, folder).showNow(it.supportFragmentManager, "runner-sources")
                }
                f.onMain { click(f.context.getString(R.string.photo_add)) }
                f.await("folder menu") { f.onMain { f.context.getString(R.string.photo_choose_folder) in texts() } }
                f.onMain { click(f.context.getString(R.string.photo_choose_folder)); click(f.context.getString(R.string.photo_select_folder)) }
                systemClick(f, "Pictures")
                systemClick(f, folder, scrollToFolder = true)
                f.await("owned folder opened") { PhotoSystemUi.nodes().any { it.text?.toString() == "Files in $folder" } }
                systemClick(f, "USE THIS FOLDER")
                systemClick(f, "ALLOW")
                f.await("confirm album") { f.onMain { texts().contains(f.context.getString(
                    R.string.photo_add_summary, folder, 1, f.context.getString(R.string.photo_folders_unit))) } }
                f.onMain { click(f.context.getString(R.string.photo_add_confirm)) }
                f.await("five readable pictures") { f.onMain { texts().any { it.contains(f.context.getString(R.string.photo_available_count, 5)) } } }

                val intent = RaptorRadioActivity.intent(f.context, checkNotNull(song.id).toContentUri(), song.title)
                ActivityScenario.launch<RaptorRadioActivity>(intent).use { game ->
                    fun awaitGame(label: String, test: (RaptorRadioActivity) -> Boolean) {
                        f.await(label, 30_000) {
                            var passed = false
                            game.onActivity { passed = test(it) }
                            passed
                        }
                    }
                    fun pixel(activity: RaptorRadioActivity): Int? =
                        (activity.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos).image.drawable as? BitmapDrawable)
                            ?.bitmap?.getPixel(0, 0)
                    awaitGame("first album photo") { pixel(it) == colors.first() }
                    val repository = PhotoRepositories.get(f.context)
                    val attached = repository.snapshot(target).second
                    game.moveToState(Lifecycle.State.CREATED)
                    attached.forEach { repository.remove(target, it.id) }
                    game.moveToState(Lifecycle.State.RESUMED)
                    awaitGame("foreground rechecks the album source") {
                        val strip = it.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos)
                        strip.image.visibility == View.GONE && strip.album.text.toString() == target.albumTitleSnapshot &&
                            it.findViewById<View>(R.id.raptor_game_primary).isEnabled
                    }
                    game.moveToState(Lifecycle.State.CREATED)
                    attached.forEach { repository.attach(target, repository.request(target), it) }
                    game.moveToState(Lifecycle.State.RESUMED)
                    awaitGame("restored album source shows its first photo") { pixel(it) == colors.first() }
                    val seen = mutableListOf(colors.first())
                    game.onActivity { activity ->
                        val position = activity.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos).counter
                        position.doAfterTextChanged { pixel(activity)?.let(seen::add) }
                        activity.findViewById<TextView>(R.id.raptor_game_score).doAfterTextChanged {
                            val run = activity.findViewById<RaptorStageView>(R.id.raptor_game_stage).run
                            val next = run.obstacles.firstOrNull { it.x + it.w >= run.player.x }
                            // Use the supported second jump over the obstacle. A single
                            // scripted jump can land on the tall third obstacle at 29 ms
                            // display intervals, even though the 16/33 ms runs succeed.
                            val gap = next?.let { it.x - run.player.x }
                            val shouldJump = gap != null && ((gap <= 55f && run.jumpsUsed == 0) ||
                                (gap <= 10f && run.jumpsUsed == 1))
                            if (run.clearedCheckpoints < 4 && shouldJump) {
                                activity.findViewById<View>(R.id.raptor_game_jump).performClick()
                            }
                        }
                        activity.findViewById<View>(R.id.raptor_game_primary).performClick()
                    }
                    // The physics caps elapsed time per frame. An unaccelerated emulator may
                    // need more wall time for six obstacles; require progress at each checkpoint.
                    for (count in 2..colors.size) {
                        awaitGame("album photo $count/5") { seen.size >= count }
                    }
                    awaitGame("collision after all five jumps") {
                        it.findViewById<TextView>(R.id.raptor_game_primary).text == it.getString(R.string.raptor_game_retry)
                    }
                    game.onActivity {
                        assertEquals(colors, seen)
                        assertEquals(it.getString(R.string.raptor_photo_count, 5, 5),
                            it.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos).counter.text.toString())
                        it.findViewById<View>(R.id.raptor_game_primary).performClick()
                    }
                    awaitGame("retry returns to first photo") { pixel(it) == colors.first() }
                    game.onActivity { it.findViewById<View>(R.id.raptor_game_afterglow).performClick() }
                    awaitGame("bundled music has no album photos") {
                        val strip = it.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos)
                        strip.visibility == View.VISIBLE && strip.image.visibility == View.GONE &&
                            strip.album.visibility == View.VISIBLE && strip.counter.visibility == View.INVISIBLE &&
                            strip.progress.visibility == View.INVISIBLE &&
                            strip.album.text.toString() == it.getString(R.string.raptor_unknown_album)
                    }
                }
            } finally {
                PhotoRepositories.get(f.context).deleteTarget(target)
                owned.forEach { resolver.delete(it, null, null) }
            }
        }
    }

    @Test fun realTreeGrantBoundsScopeAndCropRechecksRevocation() {
        RegressionFixture.open().use { f ->
            val folder = "PhotoGrant_${System.nanoTime()}"
            val owned = mutableListOf<Uri>()
            val resolver = f.context.contentResolver
            val bitmap = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.CYAN) }
            val a = CoverTarget.Playlist(f.createPlaylist("Source A", "A").id)
            val b = CoverTarget.Playlist(f.createPlaylist("Source B", "B").id)
            val repo = PhotoRepositories.get(f.context)
            val covers = CoverRepositories.get(f.context)
            fun show(target: CoverTarget) = f.onActivity {
                PhotoSourcesDialogFragment.newInstance(target, if(target == a) "Source A" else "Source B")
                    .showNow(it.supportFragmentManager, "authorized-source")
            }
            try {
                // Two direct images and one nested image establish the recursion boundary.
                for (index in 0..2) {
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "sample_$index.png")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/$folder/" + if(index == 2) "nested/" else "")
                    })!!
                    owned += uri
                    resolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
                show(a)
                f.onMain { click("Add photos") }
            f.await("menu item Choose a photo folder is visible") { f.onMain { texts().contains("Choose a photo folder") } }
            f.onMain { click("Choose a photo folder"); click("Choose folder") }
                systemClick(f, "Pictures")
                systemClick(f, folder, scrollToFolder = true)
                f.await("DocumentsUI entered owned directory") {
                    PhotoSystemUi.nodes().any { it.text?.toString() == "Files in $folder" }
                }
                systemClick(f, "USE THIS FOLDER")
                systemClick(f, "ALLOW")
                f.await("target-specific confirmation") { f.onMain { texts().any { it.contains("For: Source A") } } }
                f.onMain { click("Add") }
                f.await("two direct photos") { f.onMain { texts().any { it.contains("2 photos available") } } }
                val source = repo.snapshot(a).second.single()
                assertTrue(PhotoAccessManager(f.context).hasGrant(Uri.parse(source.uris.single())))
                assertTrue(repo.snapshot(b).second.isEmpty())
                val provider = PhotoCandidateProvider(f.context)
                val direct = runBlocking { provider.enumerate(source) }
                assertEquals(2, direct.photos.size)
                assertEquals(3, runBlocking { provider.enumerate(source.copy(recursive = true)) }.photos.size)
                assertEquals(PhotoReadState.BUDGET_REACHED, runBlocking { provider.enumerate(source, limit = 1) }.state)
                assertEquals(PhotoReadState.BUDGET_REACHED, runBlocking { provider.enumerate(source, budgetMs = 0) }.state)
                assertEquals(1, runBlocking { provider.enumerate(source, setOf(direct.photos.first().id)) }.photos.size)
                f.scenario.recreate()
                f.await("real grant survives recreation") { f.onMain { texts().any { it.contains("2 photos available") } } }
                f.onMain { clickMatching { it.startsWith("Photo folder\n") } }
                f.await("candidate action menu") { f.onMain { texts().any { it == "View photos" } } }
                f.onMain { clickMatching { it == "View photos" } }
                f.await("readable thumbnails") { f.onMain { views().filterIsInstance<ImageView>().count { it.contentDescription?.startsWith("Photo ") == true } == 2 } }
                f.onMain { views().filterIsInstance<ImageView>().first { it.contentDescription?.startsWith("Photo ") == true }.performClick(); click("Remove") }
                f.await("one excluded candidate") { f.onMain { texts().any { it.contains("1 photos available") } } }
                f.onMain { click("More") }
            f.await("menu item Restore removed photos is visible") { f.onMain { texts().contains("Restore removed photos") } }
            f.onMain { click("Restore removed photos") }
                f.await("exclusion restored") { f.onMain { texts().any { it.contains("2 photos available") } } }
                f.onMain { click("Close") }
                show(b)
                f.onMain { click("Add photos") }
            f.await("menu item Use photos already added is visible") { f.onMain { texts().contains("Use photos already added") } }
            f.onMain { click("Use photos already added") }
                f.await("share source list") { f.onMain { texts().any { it.endsWith(source.id.take(6)) } } }
                f.onMain { clickMatching { it.endsWith(source.id.take(6)) } }
                f.await("sharing consent") { f.onMain { texts().contains("Use") } }
                f.onMain { click("Use") }
                f.await("shared source bound") { repo.snapshot(b).second == listOf(source) }
                f.onMain { click("Close") }
                show(a)
                f.await("source row") { f.onMain { texts().any { it.startsWith("Photo folder\n") } } }
                f.onMain { clickMatching { it.startsWith("Photo folder\n") } }
                f.await("removal action menu") { f.onMain { texts().contains("Remove from here") } }
                f.onMain { click("Remove from here") }
                f.await("A detached only") { repo.snapshot(a).second.isEmpty() }
                assertEquals(listOf(source), repo.snapshot(b).second)
                assertEquals(2, runBlocking { provider.enumerate(source) }.photos.size)
                f.onMain { click("Close") }
                val photo = direct.photos.first()
                val bytes = SafePhotoDecoder(f.context).bytes(Uri.parse(photo.uri))
                val fingerprint = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
                // A provider can change between verification and preview decoding.
                // Decode the returned verified snapshot, then reject the new content.
                val requestBeforeChange = repo.request(b)
                val verified = runBlocking { verifyCandidate(f.context,b,requestBeforeChange,photo.uri,fingerprint) }
                assertArrayEquals(bytes,verified)
                bitmap.eraseColor(Color.MAGENTA)
                owned.forEach { uri -> resolver.openOutputStream(uri,"wt")!!.use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) } }
                val preview = SafePhotoDecoder(f.context).decode(verified,2048)
                try { assertEquals(Color.CYAN,preview.getPixel(0,0)) } finally { preview.recycle() }
                assertThrows(IllegalStateException::class.java) {
                    runBlocking { verifyCandidate(f.context,b,requestBeforeChange,photo.uri,fingerprint) }
                }
                bitmap.eraseColor(Color.CYAN)
                owned.forEach { uri -> resolver.openOutputStream(uri,"wt")!!.use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) } }
                fun crop() {
                    val request = repo.request(b)
                    f.onActivity { CoverCropDialogFragment.forCandidate(b, photo.uri, request, fingerprint).showNow(it.supportFragmentManager, "guarded-crop") }
                    f.await("candidate preview ready") { f.onMain { texts().contains(f.context.getString(R.string.cover_crop_help)) } }
                }
                crop()
                f.scenario.recreate()
                f.await("crop restored with fixed target") { f.onMain { texts().contains(f.context.getString(R.string.cover_crop_help)) } }
                f.onMain { click(f.context.getString(android.R.string.cancel)) }
                assertFalse(covers.hasCover(b))
                crop()
                f.onMain { click(f.context.getString(R.string.cover_save)) }
                f.await("confirmed recommended cover saved") { covers.hasCover(b) }
                val saved = (covers.getCover(b) as CoverResult.Success).value!!
                assertEquals(CoverSource.RECOMMENDED, saved.source)
                assertFalse(covers.hasCover(a))
                crop()
                repo.remove(b, source.id)
                f.onMain { click(f.context.getString(R.string.cover_save)) }
                f.await("revoked preview cannot save") { f.onMain { texts().contains(f.context.getString(R.string.cover_error_source)) } }
                assertEquals(saved, (covers.getCover(b) as CoverResult.Success).value)
                f.onMain { click(f.context.getString(android.R.string.cancel)) }
                show(b)
                f.onMain { click("More") }
            f.await("menu item Restore default cover is visible") { f.onMain { texts().contains("Restore default cover") } }
            f.onMain { click("Restore default cover"); click("Restore") }
                f.await("default cover restored") { !covers.hasCover(b) }
                f.onMain { click("Close") }
                assertTrue(PhotoAccessManager(f.context).hasGrant(Uri.parse(source.uris.single())))
            } finally {
                repo.deleteTarget(a); repo.deleteTarget(b)
                covers.removeCover(a); covers.removeCover(b)
                owned.forEach { resolver.delete(it, null, null) }
                bitmap.recycle()
            }
        }
    }
}
