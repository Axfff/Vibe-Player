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
    private val ins=InstrumentationRegistry.getInstrumentation()
    private fun children(v:View):List<View> = listOf(v) + if(v is ViewGroup) (0 until v.childCount).flatMap { children(v.getChildAt(it)) } else emptyList()
    private fun texts()=WindowInspector.getGlobalWindowViews().flatMap(::children).filterIsInstance<TextView>()
    private fun click(text:String) {
        val v=texts().last { it.text.toString()==text }
        if(v is Button) v.performClick() else (v.parent as ListView).let { it.performItemClick(v,it.getPositionForView(v),0) }
    }
    private fun systemClick(f:RegressionFixture,text:String) {
        val b=Rect()
        f.await("system $text",15000) { PhotoSystemUi.nodes().firstOrNull { it.text?.toString().equals(text,true) }?.let { it.getBoundsInScreen(b); true } ?: false }
        ins.uiAutomation.executeShellCommand("input tap ${b.centerX()} ${b.centerY()}").use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { s -> s.readBytes() } }
        ins.uiAutomation.waitForIdle(200,5000)
    }
    private fun shot(name:String) {
        ins.waitForIdleSync()
        File(ins.targetContext.getExternalFilesDir(null),"$name.png").outputStream().use { ins.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG,100,it) }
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
                f.await("add photos") { f.onMain { texts().any { it.text.toString()=="添加照片" } } }; f.onMain { click("添加照片") }
                f.await("folder menu") { f.onMain { texts().any { it.text.toString()=="选择照片文件夹" } } }; f.onMain { click("选择照片文件夹") }
                f.await("choose folder") { f.onMain { texts().any { it.text.toString()=="选择目录" } } }; f.onMain { click("选择目录") }
                systemClick(f,"Pictures"); systemClick(f,folder); systemClick(f,"USE THIS FOLDER"); systemClick(f,"ALLOW")
                f.await("confirmation") { f.onMain { texts().any { it.text.toString()=="添加" } } }
                f.onMain { click("添加") }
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
                    assertEquals(64f,jump.height/density,1f);assertEquals(328f,stage.width/density,1f);assertEquals(152f,stage.height/density,1f)
                }
                val jumpTop=f.onMain { g.findViewById<View>(R.id.raptor_game_jump).top }
                shot("photos-1-of-5")
                val observed=linkedSetOf("1/5")
                var autoJump=true
                f.onMain {
                    g.findViewById<TextView>(R.id.raptor_game_score).doAfterTextChanged {
                        observed += strip.counter.text.toString()
                        val run=stage.run;val next=run.obstacles.firstOrNull { it.x+it.w>=run.player.x }
                        if(autoJump && next!=null && next.x-run.player.x<=55f) g.findViewById<View>(R.id.raptor_game_jump).performClick()
                        if(autoJump && run.clearedCheckpoints>=4) { autoJump=false;g.findViewById<View>(R.id.raptor_game_pause).performClick() }
                    }
                    g.findViewById<View>(R.id.raptor_game_primary).performClick()
                }
                shot("photos-running")
                f.await("five photos",20000) { f.onMain { strip.counter.text.toString()=="5/5" && stage.run.phase==RaptorPhase.PAUSED } }
                assertEquals(listOf("1/5","2/5","3/5","4/5","5/5"),observed.toList())
                shot("photos-5-of-5")
                f.onMain { assertEquals(0f,strip.image.translationX,0f);g.findViewById<View>(R.id.raptor_game_primary).performClick() }
                f.await("collision",10000) { f.onMain { stage.run.phase==RaptorPhase.OVER } }
                f.onMain { assertEquals("5/5",strip.counter.text.toString());g.findViewById<View>(R.id.raptor_game_primary).performClick();assertEquals("1/5",strip.counter.text.toString());g.findViewById<View>(R.id.raptor_game_pause).performClick() }
                shot("photos-retry")
                f.onMain { g.finish() };game=null
                repo.snapshot(target).second.forEach { repo.remove(target,it.id) }
                game=openGame()
                f.onMain {
                    assertEquals(jumpTop,game!!.findViewById<View>(R.id.raptor_game_jump).top)
                    val fallback=game!!.findViewById<RaptorPhotoStrip>(R.id.raptor_game_photos)
                    assertEquals(target.albumTitleSnapshot,fallback.album.text.toString());assertEquals(View.INVISIBLE,fallback.counter.visibility);assertEquals(View.INVISIBLE,fallback.progress.visibility);assertEquals(View.GONE,fallback.image.visibility)
                }
                shot("no-photos-real-album")
            } finally {
                f.onMain { game?.finish() }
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
        strip.bind(emptyList(),null);assertEquals(ins.targetContext.getString(R.string.raptor_unknown_album),strip.album.text.toString());assertEquals(View.INVISIBLE,strip.counter.visibility);assertEquals(View.INVISIBLE,strip.progress.visibility)
    }
}




