package com.iven.musicplayergo.ui

import android.content.Context

/* Small helpers shared by the presentation tests in this package. */

internal fun Context.dp(value: Int) = (value * resources.displayMetrics.density).toInt()
