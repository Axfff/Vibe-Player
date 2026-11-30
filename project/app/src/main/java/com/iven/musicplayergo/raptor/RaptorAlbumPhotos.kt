package com.iven.musicplayergo.raptor

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import com.iven.musicplayergo.covers.CoverTarget
import com.iven.musicplayergo.photos.PhotoAccessManager
import com.iven.musicplayergo.photos.PhotoCandidateProvider
import com.iven.musicplayergo.photos.PhotoRepositories
import com.iven.musicplayergo.photos.PhotoRequest
import com.iven.musicplayergo.photos.PhotoScopeIdentityChanged
import com.iven.musicplayergo.photos.PhotoSourceKind
import com.iven.musicplayergo.photos.SafePhotoDecoder
import kotlinx.coroutines.CancellationException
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

internal data class RaptorPhoto(val uri: String, val grant: String)

/** Ordered photo references from one album. Bitmaps are decoded on demand. */
internal class RaptorAlbumPhotos private constructor(
    private val context: Context,
    private val target: CoverTarget,
    private val request: PhotoRequest,
    val photos: List<RaptorPhoto>
) {
    val songSpecific get() = target is CoverTarget.Track
    suspend fun bitmap(photo: RaptorPhoto): Bitmap? = withContext(Dispatchers.IO) {
        val repository = PhotoRepositories.get(context)
        repository.validate(target, request)
        val access = PhotoAccessManager(context)
        val grant = Uri.parse(photo.grant)
        if (!access.hasGrant(grant)) return@withContext null
        val decoder = SafePhotoDecoder(context)
        val image = try {
            decoder.decode(decoder.bytes(Uri.parse(photo.uri)), edge = 480)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        repository.validate(target, request)
        image?.takeIf { access.hasGrant(grant) }
    }

    companion object {
        suspend fun open(context: Context, song: Uri): RaptorAlbumPhotos? {
            val ownTarget = CoverTarget.Track(song.toString())
            val ownSources = withContext(Dispatchers.IO) { PhotoRepositories.get(context).snapshot(ownTarget).second.isNotEmpty() }
            if (ownSources) return withContext(Dispatchers.IO) { readSources(context, ownTarget) }
            if (song.scheme != ContentResolver.SCHEME_CONTENT || song.authority != MediaStore.AUTHORITY ||
                song.pathSegments.drop(1).take(2) != listOf("audio", "media")) return null
            return withContext(Dispatchers.IO) {
                val columns = arrayOf(MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM)
                val songAlbum = context.contentResolver.query(song, columns, null, null, null)?.use {
                    if (!it.moveToFirst() || it.getLong(0) <= 0) null
                    else CoverTarget.Album(it.getLong(0), it.getString(1), it.getString(2))
                } ?: return@withContext null
                val repository = PhotoRepositories.get(context)
                // Album sources may have been bound from a different artist on a compilation.
                // Resolve that exact snapshot among the current tracks with the same album ID and title.
                val target = try {
                    repository.snapshot(songAlbum)
                    songAlbum
                } catch (_: PhotoScopeIdentityChanged) {
                    context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns,
                        "${MediaStore.Audio.Media.ALBUM_ID} = ?", arrayOf(songAlbum.albumId.toString()), null)?.use { rows ->
                        var match: CoverTarget.Album? = null
                        while (match == null && rows.moveToNext()) {
                            if (rows.getString(2) != songAlbum.albumTitleSnapshot) continue
                            val candidate = songAlbum.copy(artistSnapshot = rows.getString(1))
                            try {
                                repository.snapshot(candidate)
                                match = candidate
                            } catch (_: PhotoScopeIdentityChanged) {
                                continue
                            }
                        }
                        match
                    } ?: return@withContext null
                }
                readSources(context, target)
            }
        }

        private suspend fun readSources(context: Context, target: CoverTarget): RaptorAlbumPhotos? {
                val repository = PhotoRepositories.get(context)
                val (scope, sources) = repository.snapshot(target)
                val request = PhotoRequest(scope.key, scope.identity, scope.revision)
                val byId = sources.associateBy { it.id }
                val provider = PhotoCandidateProvider(context)
                val excluded = scope.excluded.toSet()
                val photos = linkedMapOf<String, RaptorPhoto>()
                for (id in scope.sources) {
                    val source = byId.getValue(id)
                    val candidates = provider.enumerate(source, excluded).photos
                    val ordered = if (source.kind == PhotoSourceKind.DIRECTORY) candidates.sortedBy { it.uri } else candidates
                    for (photo in ordered) {
                        val grant = if (source.kind == PhotoSourceKind.DIRECTORY) source.uris.single() else photo.uri
                        if (photo.id !in photos) photos[photo.id] = RaptorPhoto(photo.uri, grant)
                    }
                }
                repository.validate(target, request)
                val ordered = photos.values.sortedBy { if (com.iven.musicplayergo.photos.photoId(it.uri) == scope.featured) 0 else 1 }
                return if (photos.isEmpty()) null
                else RaptorAlbumPhotos(context.applicationContext, target, request, ordered)
        }
    }
}
