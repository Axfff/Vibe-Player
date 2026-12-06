package com.iven.musicplayergo.utils

import android.content.Context
import android.net.Uri
import com.iven.musicplayergo.covers.CoverTarget

/** App display names stay separate from the file's album and other embedded tags. */
object SongNames {
    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("song_display_names", Context.MODE_PRIVATE)
    fun revision(context: Context): Long = prefs(context).getLong("revision", 0)
    fun display(context: Context, uri: Uri, original: String?): String? =
        prefs(context).getString(CoverTarget.Track(uri.toString()).id, null) ?: original
    fun save(context: Context, uri: Uri, name: String) {
        val cleaned = name.trim()
        require(cleaned.isNotEmpty() && cleaned.length <= 120)
        check(prefs(context).edit().putString(CoverTarget.Track(uri.toString()).id, cleaned)
            .putLong("revision", revision(context) + 1).commit())
        com.iven.musicplayergo.player.MediaPlayerHolder.getInstance().refreshDisplayName(context)
    }
}
