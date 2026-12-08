package com.iven.musicplayergo.photos

import android.content.Context
import com.google.android.material.button.MaterialButton

/** Consistent, visible actions in the photo dialogs. */
internal fun photoActionButton(context: Context): MaterialButton =
    MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
        isAllCaps = false
    }
