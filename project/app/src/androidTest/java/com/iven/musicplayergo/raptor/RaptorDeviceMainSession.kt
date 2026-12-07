package com.iven.musicplayergo.raptor

import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.ui.MainActivity

/** Launch through the same exported launcher entry as a home-screen tap. MIUI may
 * block Instrumentation.startActivitySync from its empty background test task. */
internal class RaptorDeviceMainSession private constructor(private val activity: MainActivity) : AutoCloseable {
    private val ins = InstrumentationRegistry.getInstrumentation()
    fun onActivity(action: (MainActivity) -> Unit) = ins.runOnMainSync { action(activity) }
    override fun close() = onActivity { it.finish() }
    companion object {
        fun open(): RaptorDeviceMainSession {
            val ins = InstrumentationRegistry.getInstrumentation()
            val packageName = ins.targetContext.packageName
            require(packageName.endsWith(".debug"))
            val monitor = ins.addMonitor(MainActivity::class.java.name, null, false)
            try {
                ins.uiAutomation.executeShellCommand("am start -W -f 0x10008000 -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $packageName/${MainActivity::class.java.name}").use {
                    android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { stream -> stream.readBytes() }
                }
                return RaptorDeviceMainSession(checkNotNull(monitor.waitForActivityWithTimeout(15000)) as MainActivity)
            } finally { ins.removeMonitor(monitor) }
        }
    }
}
