package com.iven.musicplayergo.raptor

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import com.iven.musicplayergo.covers.CoverTarget
import com.iven.musicplayergo.photos.PhotoCandidateProvider
import com.iven.musicplayergo.photos.PhotoRepositories
import com.iven.musicplayergo.photos.SafePhotoDecoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal data class RaptorAlbumPhotos(val name: String?, val photos: List<Bitmap>)

/** Read only the selected album's existing grants, never the global photo library. */
internal suspend fun loadRaptorAlbum(context: Context, uri: Uri): RaptorAlbumPhotos = withContext(Dispatchers.IO) {
    var name: String? = null
    var target: CoverTarget.Album? = null
    if (uri.authority == MediaStore.AUTHORITY) {
        runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.ARTIST), null, null, null)?.use {
                if (it.moveToFirst()) {
                    name = it.getString(1)
                    target = CoverTarget.Album(it.getLong(0), it.getString(2), name)
                }
            }
        }
    }
    if (name.isNullOrBlank() || name == "<unknown>") {
        val metadata = MediaMetadataRetriever()
        try {
            if (uri.scheme == ContentResolver.SCHEME_ANDROID_RESOURCE) {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use {
                    metadata.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
            } else metadata.setDataSource(context, uri)
            name = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
        } catch (_: Exception) { /* Missing metadata remains unknown, never substituted with the track title. */ }
        finally { metadata.release() }
    }
    val photos = mutableListOf<Bitmap>()
    try {
        target?.let { album ->
            val repository = PhotoRepositories.get(context)
            val request = repository.request(album)
            val (scope, sources) = repository.snapshot(album)
            val decoder = SafePhotoDecoder(context)
            val seen = mutableSetOf<String>()
            for (source in sources) {
                if (photos.size == 5) break
                val candidates = PhotoCandidateProvider(context).enumerate(source, scope.excluded.toSet(), limit = 50, budgetMs = 1500)
                for (candidate in candidates.photos) {
                    ensureActive()
                    if (photos.size == 5) break
                    if (!seen.add(candidate.id)) continue
                    try { photos += decoder.decode(decoder.bytes(Uri.parse(candidate.uri)), 640) }
                    catch (_: Exception) { /* Unreadable images are not counted. */ }
                }
            }
            repository.validate(album, request)
        }
    } catch (cancelled: CancellationException) { throw cancelled }
    catch (_: Exception) { photos.clear() }
    RaptorAlbumPhotos(name, photos)
}
