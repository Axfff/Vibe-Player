package com.iven.musicplayergo.photos

import android.content.Context
import androidx.appcompat.view.ContextThemeWrapper
import com.google.android.material.button.MaterialButton
import com.iven.musicplayergo.R

/** Consistent, visible actions in the photo dialogs. */
internal fun photoActionButton(context: Context): MaterialButton =
    MaterialButton(ContextThemeWrapper(context, R.style.ThemeOverlay_Vibe_PhotoActions),
        null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
        isAllCaps = false
    }
