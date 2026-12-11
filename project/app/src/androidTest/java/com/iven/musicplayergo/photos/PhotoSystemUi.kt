package com.iven.musicplayergo.photos

import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.test.platform.app.InstrumentationRegistry

/** Inspect user-interactable windows, not only an active root cached during a transition.
 * getWindows excludes windows blocked by a modal dialog; this does not bypass consent UI.
 */
internal object PhotoSystemUi {
    private val automation get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private fun descendants(node: AccessibilityNodeInfo): List<AccessibilityNodeInfo> = listOf(node) +
        (0 until node.childCount).mapNotNull { node.getChild(it) }.flatMap(::descendants)

    private fun roots(): List<AccessibilityNodeInfo> {
        val info = automation.serviceInfo
        if (info.flags and AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS == 0) {
            info.flags = info.flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
            automation.serviceInfo = info
        }
        val roots = automation.windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.mapNotNull { it.root }
            .ifEmpty { listOfNotNull(automation.rootInActiveWindow) }
        return roots.filter { it.refresh() }
    }
    fun nodes() = roots().flatMap(::descendants)
    /** Open a real, fully exposed DocumentsUI row; coordinates can race a RecyclerView scroll. */
    fun openDocumentFolder(label: String) {
        val end = SystemClock.elapsedRealtime() + 20000
        fun directory(items: List<AccessibilityNodeInfo>) = items.firstOrNull {
            it.viewIdResourceName == "com.google.android.documentsui:id/dir_list"
        }
        // The provider remembers its previous viewport, including folders after ours.
        while (SystemClock.elapsedRealtime() < end) {
            val list = directory(nodes()) ?: break
            if (!list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) break
            automation.waitForIdle(300, 5000)
        }
        var clicked = false
        while (SystemClock.elapsedRealtime() < end) {
            val items = nodes()
            if (clicked) {
                if (items.any { it.packageName?.toString() == "com.google.android.documentsui" &&
                        it.text?.toString() == label && it.viewIdResourceName != "android:id/title" }) return
                SystemClock.sleep(50)
                continue
            }
            val list = directory(items)
            val viewport = Rect().also { list?.getBoundsInScreen(it) }
            val toolbar = Rect().also { rect -> items.firstOrNull {
                it.viewIdResourceName == "com.google.android.documentsui:id/toolbar"
            }?.getBoundsInScreen(rect) }
            val consent = Rect().also { rect -> items.firstOrNull {
                it.packageName?.toString() == "com.google.android.documentsui" &&
                    it.text?.toString() in listOf("USE THIS FOLDER", "使用此文件夹")
            }?.getBoundsInScreen(rect) }
            if (viewport.isEmpty || consent.isEmpty) { SystemClock.sleep(50); continue }
            viewport.top = maxOf(viewport.top, toolbar.bottom)
            viewport.bottom = minOf(viewport.bottom, consent.top)
            if (viewport.isEmpty) { SystemClock.sleep(50); continue }
            var row = items.firstOrNull { it.packageName?.toString() == "com.google.android.documentsui" &&
                it.viewIdResourceName == "android:id/title" && it.text?.toString() == label }
            while (row != null && row.viewIdResourceName != "com.google.android.documentsui:id/item_root") row = row.parent
            if (row?.refresh() != true) row = null
            val bounds = Rect().also { row?.getBoundsInScreen(it) }
            if (row != null && row.isVisibleToUser && row.isEnabled && row.isClickable &&
                !bounds.isEmpty && viewport.contains(bounds) && descendants(row).any { it.text?.toString() == label }) {
                // Click the identified row itself, not a screen coordinate captured
                // before a fling/layout update. Folder consent remains a separate UI step.
                clicked = row.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                if (clicked) Log.i("PhotoSystemUi", "Clicked exact folder $label at $bounds within $viewport")
            } else if (!bounds.isEmpty && bounds.top < viewport.top) {
                val start = viewport.centerY()
                val distance = (viewport.top - bounds.top + 48).coerceAtMost(viewport.height() / 4)
                automation.executeShellCommand(
                    "input swipe ${viewport.centerX()} $start ${viewport.centerX()} ${start + distance} 250"
                ).use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).use { stream -> stream.readBytes() } }
            } else {
                list?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
            }
            automation.waitForIdle(300, 5000)
        }
        diagnose()
        throw AssertionError("Owned DocumentsUI folder did not open: $label (row clicked=$clicked)")
    }
    // Only the top application window counts; a visible background app is not a return.
    fun hasPackage(value: String) = roots().firstOrNull()?.let { root ->
        descendants(root).any { it.packageName?.toString()?.contains(value) == true }
    } == true
    fun diagnose() {
        Log.e("PhotoSystemUi", nodes().take(60).joinToString("\n") {
            "package=${it.packageName}, id=${it.viewIdResourceName}, text=${it.text}, description=${it.contentDescription}"
        })
    }
}
