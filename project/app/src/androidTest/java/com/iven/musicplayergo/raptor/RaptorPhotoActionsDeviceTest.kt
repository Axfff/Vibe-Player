package com.iven.musicplayergo.raptor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.media.MediaPlayer
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.*
import androidx.core.widget.doAfterTextChanged
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.R
import com.iven.musicplayergo.covers.CoverTarget
import com.iven.musicplayergo.photos.*
import com.iven.musicplayergo.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/** No reset fixture: owned photos and one temporary display name are cleaned up by identity. */
class RaptorPhotoActionsDeviceTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val context = ins.targetContext
    private fun <T> main(block: () -> T): T {
        val result = AtomicReference<Result<T>>()
        ins.runOnMainSync { result.set(runCatching(block)) }
        return result.get().getOrThrow()
    }
    private fun await(label: String, timeout: Long = 30000, condition: () -> Boolean) {
        val end = SystemClock.elapsedRealtime() + timeout
        do { if (condition()) return; SystemClock.sleep(30) } while (SystemClock.elapsedRealtime() < end)
        PhotoSystemUi.diagnose(); shot("photo-actions-failure"); error(label)
    }
    private fun views(v: View): List<View> = listOf(v) + if(v is ViewGroup) (0 until v.childCount).flatMap { views(v.getChildAt(it)) } else emptyList()
    private fun texts() = WindowInspector.getGlobalWindowViews().flatMap(::views).filterIsInstance<TextView>()
    private fun click(label: String) {
        await("UI: $label") { main { texts().any { it.text.toString() == label } } }
        main {
            var row: View = texts().last { it.text.toString() == label }
            if (row is Button) assertTrue(row.performClick()) else {
                while(row.parent is View && row.parent !is AdapterView<*>) row = row.parent as View
                val list = row.parent as AdapterView<*>
                assertTrue(list.performItemClick(row, list.getPositionForView(row), 0))
            }
        }
    }
    private fun systemClick(label: String, scroll: Boolean = false) {
        ins.uiAutomation.waitForIdle(300, 5000)
        val bounds = Rect()
        var clickable: android.view.accessibility.AccessibilityNodeInfo? = null
        await("System picker: $label", 20000) {
            val nodes = PhotoSystemUi.nodes()
            val node = nodes.firstOrNull { it.text?.toString().equals(label, true) }
            node?.getBoundsInScreen(bounds)
            clickable = node?.takeIf { it.isClickable && it.isEnabled }
            val consent = Rect()
            nodes.firstOrNull { it.text?.toString() in listOf("USE THIS FOLDER", "使用此文件夹") }?.getBoundsInScreen(consent)
            val directory = nodes.firstOrNull { it.viewIdResourceName?.endsWith("/dir_list") == true }
            val viewport = Rect().also { directory?.getBoundsInScreen(it) }
            if (node != null && node.isVisibleToUser && !bounds.isEmpty && (!scroll ||
                    (!viewport.isEmpty && bounds.top >= viewport.top && !consent.isEmpty && bounds.bottom < consent.top))) true
            else {
                // DocumentsUI also has a scrollable breadcrumb/header. Scroll the
                // directory list itself when accumulated folders move ours offscreen.
                if (scroll) {
                    val direction = if (node != null && bounds.top < viewport.top)
                        android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                    else android.view.accessibility.AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                    directory?.performAction(direction)
                    ins.uiAutomation.waitForIdle(300, 5000)
                }
                false
            }
        }
        if (scroll || clickable?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) != true) {
            ins.uiAutomation.executeShellCommand("input tap ${bounds.centerX()} ${bounds.centerY()}").use {
                android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { stream -> stream.readBytes() }
            }
        }
        ins.uiAutomation.waitForIdle(200, 5000)
        if (scroll) await("owned folder opened before requesting consent", 10000) {
            PhotoSystemUi.nodes().any { it.text?.toString() == label && it.viewIdResourceName != "android:id/title" }
        }
    }
    private fun shot(name: String) {
        SystemClock.sleep(150)
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use { ins.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun playback(game: RaptorRadioActivity): RaptorPlayback {
        val track = RaptorRadioActivity::class.java.getDeclaredField("track").apply { isAccessible=true }.get(game)!!
        return track.javaClass.getDeclaredField("playback").apply { isAccessible=true }.get(track) as RaptorPlayback
    }
    private fun player(game: RaptorRadioActivity): MediaPlayer =
        RaptorPlayback::class.java.getDeclaredField("player").apply { isAccessible=true }.get(playback(game)) as MediaPlayer

    @Test fun photoFrameRenamesSelectsFivePhotosAndRecommendsWithoutInterruptingPlayback() {
        require(context.packageName.endsWith(".debug"))
        ins.uiAutomation.grantRuntimePermission(context.packageName, if (android.os.Build.VERSION.SDK_INT >= 33)
            android.Manifest.permission.READ_MEDIA_AUDIO else android.Manifest.permission.READ_EXTERNAL_STORAGE)
        if (android.os.Build.VERSION.SDK_INT >= 33)
            ins.uiAutomation.grantRuntimePermission(context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        val sourceUri = Uri.parse("android.resource://${context.packageName}/${R.raw.raptor_afterglow}")
        val target = CoverTarget.Track(sourceUri.toString())
        val repo = PhotoRepositories.get(context)
        val beforeSources = repo.snapshot(target).second.map { it.id }.toSet()
        check(beforeSources.isEmpty()) { "This isolated bundled preview already has personal photos; do not replace them" }
        val prefs = context.getSharedPreferences("raptor_radio", Context.MODE_PRIVATE)
        val hadMode = prefs.contains("playback_mode"); val oldMode = prefs.getBoolean("playback_mode",true)
        val names = context.getSharedPreferences("song_display_names", Context.MODE_PRIVATE)
        val oldName = names.getString(target.id, null)
        val folder = "RaptorPhotoQA_${System.nanoTime()}"
        val owned = mutableListOf<Uri>()
        val freshModels = InstrumentationRegistry.getArguments().getString("freshModels") == "true"
        val modelDirectory = File(context.noBackupFilesDir, "photo-models")
        val backup = File(context.noBackupFilesDir, "photo-models-qa-${System.nanoTime()}")
        if (freshModels) {
            require(android.os.Build.HARDWARE in setOf("ranchu", "goldfish")) { "Fresh-model tests use only the disposable emulator" }
            if (modelDirectory.exists()) check(modelDirectory.renameTo(backup))
        }
        var game: RaptorRadioActivity? = null
        var scenario: RaptorDeviceMainSession? = null
        try {
            prefs.edit().putBoolean("playback_mode", true).commit()
            for (i in 1..5) {
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME,"photo_$i.jpg")
                    put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/$folder/")
                })!!
                owned += uri
                context.contentResolver.openOutputStream(uri)!!.use { out -> ins.context.assets.open("raptor-photo-$i.jpg").use { it.copyTo(out) } }
            }
            scenario = RaptorDeviceMainSession.open()
            val monitor = ins.addMonitor(RaptorRadioActivity::class.java.name,null,false)
            scenario.onActivity { it.findViewById<View>(R.id.library_raptor_radio).performClick() }
            game = monitor.waitForActivityWithTimeout(15000) as RaptorRadioActivity
            ins.removeMonitor(monitor)
            val g = game
            fun button(id: Int) = g.findViewById<View>(id)
            val strip = g.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos)
            val run = g.findViewById<RaptorStageView>(R.id.raptor_game_stage).run
            await("ready") { main { button(R.id.raptor_game_primary).isEnabled } }
            main { button(R.id.raptor_game_primary).performClick(); strip.performClick() }
            click("为歌曲改名")
            main { assertTrue(player(g).isPlaying); texts().filterIsInstance<EditText>().single().setText("我的夜航电台") }
            val before = main { player(g).currentPosition }
            // MediaPlayer positions may be quantized/stale on the software emulator.
            // Observe an advancing clock while checking that playback never pauses.
            await("audio clock advances while rename remains open", 2000) { main {
                val audio = player(g)
                assertTrue("The rename dialog must not pause music (position=${audio.currentPosition}, duration=${audio.duration})", audio.isPlaying)
                audio.currentPosition > before + 200
            } }
            click("保存")
            await("renamed without changing album") { main { g.findViewById<TextView>(R.id.raptor_game_track).text.toString() == "我的夜航电台" && run.phase == RaptorPhase.RUNNING } }
            main { strip.performClick() }; click("选择歌曲照片"); click(context.getString(R.string.photo_choose_song_photos)); click(context.getString(R.string.photo_choose_folder)); click(context.getString(R.string.photo_select_folder))
            main { assertTrue("Opening the real system picker keeps the song playing", player(g).isPlaying) }
            // DocumentsUI remembers its location. If already in Pictures, go straight to our folder.
            if (PhotoSystemUi.nodes().none { it.text?.toString() == folder }) systemClick("Pictures")
            systemClick(folder, true)
            val chinese = PhotoSystemUi.nodes().any { it.text?.toString() == "使用此文件夹" }
            systemClick(if(chinese) "使用此文件夹" else "USE THIS FOLDER")
            await("consent names only our folder") { PhotoSystemUi.nodes().let { nodes ->
                nodes.any { it.text?.contains(folder) == true } &&
                    nodes.any { it.text?.toString() in listOf("允许", "ALLOW", "Allow") }
            } }
            systemClick(if(chinese) "允许" else "ALLOW")
            click(context.getString(R.string.photo_add_confirm))
            await("five photos saved") { repo.snapshot(target).second.size == 1 }
            main { (g.supportFragmentManager.findFragmentByTag("raptor-sources") as PhotoSourcesDialogFragment).dismiss() }
            await("first photo loaded") { main { strip.counter.text.toString() == "1/5" && run.phase == RaptorPhase.RUNNING } }
            shot("phone-photos-1-of-5")
            val seen = mutableSetOf("1/5")
            var autoJump = true
            main {
                strip.counter.doAfterTextChanged { seen += it.toString() }
                g.findViewById<TextView>(R.id.raptor_game_score).doAfterTextChanged {
                    val next = run.obstacles.firstOrNull { it.x + it.w >= run.player.x }
                    if (autoJump && next != null && next.x-run.player.x <= 55 && run.jumpsUsed == 0) button(R.id.raptor_game_jump).performClick()
                    if (autoJump && run.clearedCheckpoints >= 4) { autoJump=false; button(R.id.raptor_game_pause).performClick() }
                }
            }
            await("five checkpoints") { main { run.phase == RaptorPhase.PAUSED && strip.counter.text.toString() == "5/5" } }
            main { assertEquals((1..5).map { "$it/5" }.toSet(), seen) }
            shot("phone-photos-5-of-5")
            main { button(R.id.raptor_game_mode).performClick() }; click(context.getString(R.string.raptor_mode_game))
            main { button(R.id.raptor_game_primary).performClick() }
            await("game-mode collision keeps final photo") { main { run.phase == RaptorPhase.OVER } }
            main { assertEquals("5/5",strip.counter.text.toString()); button(R.id.raptor_game_primary).performClick() }
            await("retry resets first photo") { main { strip.counter.text.toString() == "1/5" } }
            shot("phone-photos-retry")
            main { button(R.id.raptor_game_mode).performClick() }; click(context.getString(R.string.raptor_mode_playback))
            val wasReady = runBlocking { PhotoModelStore(context).inspect().values.all { it == PhotoModelStatus.READY } }
            main { strip.performClick() }; click("AI 推荐照片")
            if (wasReady) click(context.getString(R.string.photo_analyze_current_song))
            var cancelledOnce = false
            var capturedPreparation = false
            var capturePreparation = false
            var meteredConfirmed = false
            var rewindSince = 0L
            var longestNativeTransition = 0L
            await("real ONNX recommendation after automatic preparation", 300000) {
                val finished = main {
                val audio = playback(g)
                val requested = RaptorPlayback::class.java.getDeclaredField("playbackRequested").apply { isAccessible=true }.getBoolean(audio)
                val rewinding = RaptorPlayback::class.java.getDeclaredField("seekingToStart").apply { isAccessible=true }.getBoolean(audio)
                assertTrue("Preparation must not pause playback: phase=${run.phase}, position=${player(g).currentPosition}, rewinding=$rewinding", requested)
                if (!player(g).isPlaying) {
                    // The native completion state can precede the main-thread seek callback.
                    // Reject app pauses immediately and native stalls after a bounded interval.
                    if (rewindSince == 0L) rewindSince = SystemClock.elapsedRealtime()
                    assertTrue("Native audio must resume promptly: position=${player(g).currentPosition}, rewinding=$rewinding", SystemClock.elapsedRealtime() - rewindSince < 2000)
                } else if (rewindSince != 0L) {
                    longestNativeTransition = maxOf(longestNativeTransition, SystemClock.elapsedRealtime() - rewindSince)
                    rewindSince = 0L
                }
                texts().filterIsInstance<Button>().firstOrNull { it.text.toString() == context.getString(R.string.photo_continue_download) }?.let {
                    it.performClick(); meteredConfirmed = true
                }
                if (freshModels && !cancelledOnce && texts().any { it.text.toString().startsWith(context.getString(R.string.photo_prepare_progress, PhotoModel.MUSIC.title.resolve(context), 0).substringBefore('0')) }) texts().filterIsInstance<Button>().firstOrNull {
                    it.text.toString() == context.getString(R.string.photo_cancel_operation) && it.visibility == View.VISIBLE
                }?.let { it.performClick(); cancelledOnce = true }
                if (cancelledOnce) texts().filterIsInstance<Button>().firstOrNull {
                    it.text.toString() == context.getString(R.string.photo_prepare_automatically) && it.isEnabled
                }?.performClick()
                capturePreparation = texts().any { it.text.toString().startsWith(context.getString(R.string.photo_prepare_progress, PhotoModel.PHOTO.title.resolve(context), 0).substringBefore('0')) }
                WindowInspector.getGlobalWindowViews().flatMap(::views).filterIsInstance<ImageView>().any { it.contentDescription == context.getString(R.string.photo_recommended_image) }
                }
                if (capturePreparation && !capturedPreparation) { shot("automatic-model-preparation"); capturedPreparation = true }
                finished
            }
            assertTrue(runBlocking { PhotoModelStore(context).inspect().values.all { it == PhotoModelStatus.READY } })
            main { assertTrue("Ready status follows the selected app language", texts().any {
                it.text.toString() == context.getString(R.string.photo_models_ready)
            }) }
            if (freshModels) assertTrue("Cancellation and retry were exercised", cancelledOnce)
            if (InstrumentationRegistry.getArguments().getString("expectMetered") == "true")
                assertTrue("Metered downloads require confirmation", meteredConfirmed)
            await("Music continues after AI inference", 2000) { main { player(g).isPlaying } }
            android.util.Log.i("RaptorPhotoQA", "Longest observed native loop transition: ${longestNativeTransition}ms")
            shot("phone-ai-recommendations")
            main {
                val image = WindowInspector.getGlobalWindowViews().flatMap(::views).filterIsInstance<ImageView>().first { it.contentDescription?.toString() == context.getString(R.string.photo_recommended_image) }
                image.performClick()
            }
            click(context.getString(R.string.photo_first_action))
            await("recommendation becomes the first photo") { repo.snapshot(target).first.featured != null }
            await("back to running") { main { run.phase == RaptorPhase.RUNNING } }
            shot("phone-photos-running")
        } finally {
            main { game?.finish() }
            scenario?.close()
            repo.snapshot(target).second.filter { it.id !in beforeSources }.forEach { repo.remove(target,it.id) }
            owned.forEach { context.contentResolver.delete(it,null,null) }
            names.edit().apply { if(oldName == null) remove(target.id) else putString(target.id,oldName) }.commit()
            prefs.edit().apply { if(hadMode) putBoolean("playback_mode",oldMode) else remove("playback_mode") }.commit()
            if (freshModels) {
                modelDirectory.deleteRecursively()
                if (backup.exists()) check(backup.renameTo(modelDirectory))
            }
        }
    }
}
