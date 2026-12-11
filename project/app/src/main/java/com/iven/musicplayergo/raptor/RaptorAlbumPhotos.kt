package com.iven.musicplayergo.raptor

import android.content.ContentResolver
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Metadata belongs to the song even when its album has no readable photo source. */
internal suspend fun loadRaptorAlbumName(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    val indexed = if (uri.authority == MediaStore.AUTHORITY) runCatching {
        context.contentResolver.query(uri, arrayOf(MediaStore.Audio.Media.ALBUM), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() else null
    if (!indexed.isNullOrBlank() && indexed != "<unknown>") return@withContext indexed
    val metadata = MediaMetadataRetriever()
    try {
        if (uri.scheme == ContentResolver.SCHEME_ANDROID_RESOURCE) {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use {
                metadata.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
        } else metadata.setDataSource(context, uri)
        metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
    } catch (_: Exception) { null }
    finally { metadata.release() }
}

internal typealias RaptorPhoto = com.iven.musicplayergo.photos.SongPhoto
internal typealias RaptorAlbumPhotos = com.iven.musicplayergo.photos.SongPhotos
