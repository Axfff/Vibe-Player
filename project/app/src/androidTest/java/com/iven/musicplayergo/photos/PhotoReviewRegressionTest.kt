package com.iven.musicplayergo.photos

import android.content.ContentValues
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import android.provider.MediaStore
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.*
import androidx.lifecycle.lifecycleScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.R
import com.iven.musicplayergo.preferences.UiText
import com.iven.musicplayergo.covers.*
import com.iven.musicplayergo.regression.RegressionFixture
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/** Disposable-emulator UI/permission mechanics. Colored photos and controlled ranking
 * outputs are test fixtures, not real model inference or relevance-quality evidence. */
@RunWith(AndroidJUnit4::class)
class PhotoReviewRegressionTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private fun all(view: View): List<View> = listOf(view) +
        if (view is ViewGroup) (0 until view.childCount).flatMap { all(view.getChildAt(it)) } else emptyList()
    private fun views() = WindowInspector.getGlobalWindowViews().flatMap(::all)
    private fun texts() = views().filterIsInstance<TextView>().map { it.text.toString() }
    private fun click(label: String) {
        val view = views().filterIsInstance<TextView>().last { it.text.toString() == label }
        if (view is Button) assertTrue(view.performClick()) else {
            val list = view.parent as ListView
            assertTrue(list.performItemClick(view, list.getPositionForView(view), 0))
        }
    }
    private fun systemClick(f: RegressionFixture, label: String) {
        val bounds = Rect()
        instrumentation.uiAutomation.waitForIdle(300, 5_000)
        f.await("system control $label", 20_000) {
            val node = PhotoSystemUi.nodes().firstOrNull { it.text?.toString().equals(label, true) }
                ?: return@await false
            node.getBoundsInScreen(bounds)
            !bounds.isEmpty
        }
        instrumentation.uiAutomation.executeShellCommand("input tap ${bounds.centerX()} ${bounds.centerY()}").use {
            android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { input -> input.readBytes() }
        }
        instrumentation.waitForIdleSync()
    }

    @Test fun coverControlsUseEnglishFallbackAndPreserveChineseLocale() {
        val context = instrumentation.targetContext
        val ids = listOf(R.string.cover_crop_title, R.string.cover_crop_preview, R.string.cover_crop_loading,
            R.string.cover_crop_help, R.string.cover_save, R.string.cover_saving, R.string.cover_error_decode,
            R.string.cover_error_save, R.string.cover_error_source, R.string.cover_error_target,
            R.string.cover_set, R.string.cover_change, R.string.cover_remove, R.string.cover_removed, R.string.photo_sources)
        fun localized(tag: String) = context.createConfigurationContext(Configuration(context.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(tag))
        })
        val english = localized("en")
        for (tag in listOf("en", "fr", "zu")) for (id in ids) {
            val value = localized(tag).getString(id)
            assertEquals("English fallback for ${context.resources.getResourceEntryName(id)} / $tag", english.getString(id), value)
            assertFalse(value.any { it in '\u3400'..'\u9fff' })
        }
        assertEquals("Adjust cover", english.getString(R.string.cover_crop_title))
        assertEquals("Set as cover", english.getString(R.string.cover_save))
        assertEquals("调整封面", localized("zh-CN").getString(R.string.cover_crop_title))
        assertEquals("设为封面", localized("zh-CN").getString(R.string.cover_save))
    }

    @Test fun authorizedPhotosRecoverModelSetupAndKeepSixthResultExplanation() {
        RegressionFixture.open().use { f ->
            val playlist = f.createPlaylist("Photo review regression", "A")
            val target = CoverTarget.Playlist(playlist.id)
            val repo = PhotoRepositories.get(f.context)
            val covers = CoverRepositories.get(f.context)
            val bitmap = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.CYAN) }
            val owned = mutableListOf<Uri>()
            val folder = "PhotoReview_${System.nanoTime()}"
            val model = PhotoModelStore(f.context).file(PhotoModel.PHOTO)
            val modelDirectory = model.parentFile!!
            val backup = File(modelDirectory.parentFile, "review-original-models-${System.nanoTime()}")
            val hadModels = modelDirectory.exists()
            if (hadModels) assertTrue(modelDirectory.renameTo(backup))
            fun shell(command: String): String = instrumentation.uiAutomation.executeShellCommand(command).use {
                android.os.ParcelFileDescriptor.AutoCloseInputStream(it).bufferedReader().use { reader -> reader.readText().trim() }
            }
            // This regression owns missing/corrupt-model recovery and controlled ranking
            // UI. Keep automatic preparation offline so it cannot replace those fixtures.
            // The separate fresh-model acceptance case exercises real downloads/inference.
            check(android.os.Build.HARDWARE in setOf("ranchu", "goldfish"))
            val wifiEnabled = shell("settings get global wifi_on") != "0"
            val dataEnabled = shell("settings get global mobile_data") != "0"
            fun cancelAutomaticSetup() {
                f.await("missing models automatically open setup") { f.onMain {
                    texts().contains(f.context.getString(R.string.photo_setup_title)) && texts().any { it.startsWith(PhotoModel.PHOTO.title.resolve(f.context) + " ·") }
                } }
                f.onMain { click(f.context.getString(R.string.photo_back)) }
                f.await("automatic setup cancelled") { f.onMain { !texts().contains(f.context.getString(R.string.photo_setup_title)) } }
            }
            try {
                assertTrue(modelDirectory.mkdirs())
                shell("svc wifi disable"); shell("svc data disable")
                val connectivity = f.context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
                f.await("isolated setup regression is offline", 20_000) { connectivity.activeNetwork == null }
                val cover = (covers.setCover(target, CoverImageInput.CroppedBitmap(bitmap), CoverSource.USER_SELECTED) as CoverResult.Success).value
                val originalCover = covers.coverFile(cover).readBytes()
                repeat(6) { index ->
                    val uri = f.context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "review_$index.png")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/$folder/")
                    })!!
                    owned += uri
                    f.context.contentResolver.openOutputStream(uri)!!.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
                f.onActivity { PhotoSourcesDialogFragment.newInstance(target, playlist.name).showNow(it.supportFragmentManager, "review-sources") }
                f.onMain { click(f.context.getString(R.string.photo_add)) }
                f.await("folder action") { f.onMain { texts().contains(f.context.getString(R.string.photo_choose_folder)) } }
                f.onMain { click(f.context.getString(R.string.photo_choose_folder)); click(f.context.getString(R.string.photo_select_folder)) }
                systemClick(f, "Pictures"); systemClick(f, folder)
                systemClick(f, "USE THIS FOLDER"); systemClick(f, "ALLOW")
                f.await("target consent") { f.onMain { texts().contains(f.context.getString(
                    R.string.photo_add_summary, playlist.name, 1, f.context.getString(R.string.photo_folders_unit))) } }
                f.onMain { click(f.context.getString(R.string.photo_add_confirm)) }
                f.await("six readable authorized photos") { f.onMain { texts().any { it.contains(f.context.getString(R.string.photo_available_count, 6)) } } }
                val originalScope = repo.snapshot(target)
                val source = originalScope.second.single()
                val photos = runBlocking { PhotoCandidateProvider(f.context).enumerate(source).photos }
                assertEquals(6, photos.size)
                assertTrue(PhotoAccessManager(f.context).hasGrant(Uri.parse(source.uris.single())))
                f.onMain { click(f.context.getString(R.string.photo_close)) }

                // Missing, outdated and corrupt ONNX are distinct setup states, never an instruction
                // to re-authorize a perfectly readable source. None of these cases starts inference.
                val legacyModel = File(modelDirectory, "tinyclip-atmospheres-v3.onnx")
                for (expected in listOf(PhotoModelStatus.MISSING, PhotoModelStatus.UPDATE_REQUIRED, PhotoModelStatus.INVALID)) {
                    model.delete(); legacyModel.delete()
                    if (expected == PhotoModelStatus.UPDATE_REQUIRED) legacyModel.writeText("outdated fixture, not ONNX")
                    if (expected == PhotoModelStatus.INVALID) model.writeBytes(byteArrayOf(1, 2, 3))
                    assertEquals(expected, runBlocking { PhotoModelStore(f.context).inspect()[PhotoModel.PHOTO] })
                    f.onActivity { PhotoRecommendationsDialogFragment.newInstance(target).showNow(it.supportFragmentManager, "review-recommend") }
                    cancelAutomaticSetup()
                    f.onMain { click(f.context.getString(R.string.photo_choose_atmosphere)) }
                    f.await("manual atmosphere options") { f.onMain { texts().contains(f.context.getString(R.string.photo_mood_calm)) } }
                    f.onMain { click(f.context.getString(R.string.photo_mood_calm)) }
                    f.await("model setup guidance") { f.onMain { texts().contains(f.context.getString(R.string.photo_model_setup_required)) } }
                    f.onMain {
                        assertFalse(texts().contains(f.context.getString(R.string.photo_access_failed)))
                        assertEquals(0, views().filterIsInstance<ImageView>().count { it.contentDescription == f.context.getString(R.string.photo_recommended_image) })
                        click(f.context.getString(R.string.photo_model_setup_action))
                    }
                    f.await("actual model settings opened") { f.onMain {
                        texts().contains(f.context.getString(R.string.photo_setup_title)) && texts().contains(f.context.getString(
                            R.string.photo_setup_row, PhotoModel.PHOTO.title.resolve(f.context),
                            PhotoModel.PHOTO.bytes / 1_000_000.0, expected.label.resolve(f.context)))
                    } }
                    f.onMain { click(f.context.getString(R.string.photo_back)) }
                    f.await("model settings closed") { f.onMain { !texts().contains(f.context.getString(R.string.photo_setup_title)) } }
                    f.onMain { click(f.context.getString(R.string.photo_close)) }
                    f.await("recommendations closed") { f.onMain { !texts().contains(f.context.getString(R.string.photo_choose_atmosphere)) } }
                    assertEquals(originalScope, repo.snapshot(target))
                    assertArrayEquals(originalCover, covers.coverFile(cover).readBytes())
                }

                lateinit var dialog: PhotoRecommendationsDialogFragment
                f.onActivity { activity ->
                    dialog = PhotoRecommendationsDialogFragment.newInstance(target)
                    dialog.showNow(activity.supportFragmentManager, "review-pages")
                }
                cancelAutomaticSetup()
                val ranked = photos.mapIndexed { index, photo ->
                    val bytes = SafePhotoDecoder(f.context).bytes(Uri.parse(photo.uri))
                    val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
                    RankedPhoto(PhotoFeatures(photo, hash, "ui-test-only", emptyList()), (index + 1) / 10f, listOf(UiText.Literal("Evidence ${index + 1}"), UiText.of(R.string.photo_mood_calm)))
                }
                val request = repo.request(target)
                lateinit var render: Job
                f.onMain { render = dialog.lifecycleScope.launch { dialog.showRecommendations(ranked, request, "Controlled UI result") } }
                runBlocking { render.join() }
                fun imageCount() = views().filterIsInstance<ImageView>().count { it.contentDescription == f.context.getString(R.string.photo_recommended_image) }
                assertEquals(5, f.onMain { imageCount() })
                f.onMain { click(f.context.getString(R.string.photo_see_more)) }
                f.await("sixth result is displayed") { f.onMain { imageCount() == 6 } }
                f.onMain { click(f.context.getString(R.string.photo_more)) }
                f.await("analysis details action") { f.onMain { texts().contains(f.context.getString(R.string.photo_analysis_details)) } }
                f.onMain { click(f.context.getString(R.string.photo_analysis_details)) }
                f.await("sixth result has both reason and score") { f.onMain {
                    texts().any { it.contains("Evidence 6; calm") && it.contains("0.60") }
                } }
                f.onMain {
                    val details = texts().single { it.contains("Controlled UI result") }
                    for (index in 1..6) assertTrue(details.contains("$index. Evidence $index; calm"))
                    click(f.context.getString(R.string.photo_ok)); click(f.context.getString(R.string.photo_close))
                }
                assertEquals(originalScope, repo.snapshot(target))
                assertArrayEquals(originalCover, covers.coverFile(cover).readBytes())
            } finally {
                shell("svc wifi ${if (wifiEnabled) "enable" else "disable"}")
                shell("svc data ${if (dataEnabled) "enable" else "disable"}")
                assertTrue(modelDirectory.deleteRecursively())
                if (hadModels) assertTrue(backup.renameTo(modelDirectory))
                owned.forEach { f.context.contentResolver.delete(it, null, null) }
                covers.removeCover(target); repo.deleteTarget(target); bitmap.recycle()
            }
        }
    }
}
