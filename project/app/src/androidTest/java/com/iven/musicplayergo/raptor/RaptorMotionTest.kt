package com.iven.musicplayergo.raptor

import android.graphics.Bitmap
import android.os.SystemClock
import android.provider.Settings
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class RaptorMotionTest {
    private val ins = InstrumentationRegistry.getInstrumentation()
    private fun shell(command: String) = ins.uiAutomation.executeShellCommand(command).use {
        android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { stream -> stream.readBytes() }
    }
    @Test fun disabledAnimationChangesImmediatelyAndEnabledAnimationMovesOnlyImage() {
        val scale = Settings.Global.getFloat(ins.targetContext.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        lateinit var strip: RaptorPhotoStrip
        try {
            shell("settings put global animator_duration_scale 0")
            ins.runOnMainSync {
                strip = RaptorPhotoStrip(ins.targetContext)
                strip.bind(List(5) { Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888) }, "Album")
                strip.present(1, "groove", true)
                assertEquals("2/5", strip.counter.text.toString())
                assertEquals(0f, strip.image.translationX, 0f)
            }
            shell("settings put global animator_duration_scale 1")
            ins.runOnMainSync { strip.present(2, "surge", true) }
            SystemClock.sleep(40)
            ins.runOnMainSync {
                assertTrue(kotlin.math.abs(strip.image.translationX) <= 2 * strip.resources.displayMetrics.density)
                assertEquals(0f, strip.translationX, 0f)
                assertEquals(0f, strip.counter.translationX, 0f)
                assertEquals("3/5", strip.counter.text.toString())
            }
            SystemClock.sleep(160)
            ins.runOnMainSync { assertEquals(0f, strip.image.translationX, 0f) }
        } finally { shell("settings put global animator_duration_scale $scale") }
    }
}
