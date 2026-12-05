package com.iven.musicplayergo.ui

import android.content.Context
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import androidx.test.platform.app.InstrumentationRegistry
import com.iven.musicplayergo.R
import com.iven.musicplayergo.regression.RegressionFixture
import java.util.concurrent.atomic.AtomicReference

/* Small helpers shared by the presentation tests in this package. */

internal fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()

internal fun View.screenTop() = IntArray(2).also(this::getLocationOnScreen)[1]

internal fun <T : View> RegressionFixture.activityView(id: Int): T? {
    var view: T? = null
    onActivity { view = it.findViewById(id) }
    return view
}

internal fun Context.inflate(layout: Int): View = LayoutInflater.from(this).inflate(layout, FrameLayout(this), false)

/** Runs [block] on the main thread with a themed context whose orientation and night mode are pinned. */
internal fun themed(
    theme: Int = R.style.BaseTheme_Default,
    landscape: Boolean = false,
    night: Boolean = false,
    block: (Context) -> Unit
) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val result = AtomicReference<Result<Unit>>()
    instrumentation.runOnMainSync {
        result.set(runCatching {
            val target = instrumentation.targetContext
            val configuration = Configuration(target.resources.configuration).apply {
                orientation = if (landscape) Configuration.ORIENTATION_LANDSCAPE else Configuration.ORIENTATION_PORTRAIT
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            block(ContextThemeWrapper(target.createConfigurationContext(configuration), theme))
        })
    }
    result.get().getOrThrow()
}
