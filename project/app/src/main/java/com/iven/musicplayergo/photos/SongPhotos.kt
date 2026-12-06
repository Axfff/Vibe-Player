package com.iven.musicplayergo.photos

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.core.graphics.drawable.toBitmap
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.iven.musicplayergo.GoPreferences
import com.iven.musicplayergo.covers.*
import com.iven.musicplayergo.extensions.toAlbumArtURI
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class SongPhoto(val uri: String, val grant: String)

/** A shared ordered union; only the presentation clock differs between player and game. */
internal class SongPhotos private constructor(
    private val context: Context,
    private val snapshots: List<Pair<CoverTarget, PhotoRequest>>,
    val photos: List<SongPhoto>,
    val songSpecific: Boolean,
    private val artworkTargets: List<CoverTarget> = emptyList()
) {
    private fun validate() {
        val repository = PhotoRepositories.get(context)
        snapshots.forEach { (target, request) -> repository.validate(target, request) }
    }

    suspend fun bitmap(photo: SongPhoto): Bitmap? = withContext(Dispatchers.IO) {
        validate()
        if (artworkTargets.isNotEmpty()) {
            val image = existingArtwork()
            validate()
            return@withContext image
        }
        val access = PhotoAccessManager(context)
        val grant = Uri.parse(photo.grant)
        if (!access.hasGrant(grant)) return@withContext null
        val decoder = SafePhotoDecoder(context)
        val image = try {
            decoder.decode(decoder.bytes(Uri.parse(photo.uri)), edge = 480)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { null }
        validate()
        image?.takeIf { access.hasGrant(grant) }
    }

    private suspend fun existingArtwork(): Bitmap? {
        val covers = CoverRepositories.get(context)
        for (target in artworkTargets) {
            val custom = RepositoryCoverResolver(covers).resolve(target)
            val candidates = mutableListOf<Any>()
            if (custom is CoverDisplaySource.CustomFile) candidates.add(custom.file)
            if (target is CoverTarget.Album && target.albumId > 0 && GoPreferences.getPrefsInstance().isCovers)
                candidates.add(target.albumId.toAlbumArtURI())
            for (candidate in candidates) {
                val result = Coil.imageLoader(context).execute(ImageRequest.Builder(context)
                    .data(candidate).size(480).allowHardware(false).build())
                if (result is SuccessResult) return result.drawable.toBitmap()
            }
        }
        return null
    }

    companion object {
        suspend fun open(context: Context, song: Uri): SongPhotos? = withContext(Dispatchers.IO) {
            val app = context.applicationContext
            val repository = PhotoRepositories.get(app)
            val own = CoverTarget.Track(song.toString())
            val album = albumTarget(app, song)
            val targets = listOfNotNull(own, album)
            val snapshots = mutableListOf<Pair<CoverTarget, PhotoRequest>>()
            val selected = linkedMapOf<String, SongPhoto>()
            var configured = false
            var songSpecific = false
            val provider = PhotoCandidateProvider(app)
            for (target in targets) {
                val (scope, sources) = repository.snapshot(target)
                val request = PhotoRequest(scope.key, scope.identity, scope.revision)
                snapshots += target to request
                configured = configured || sources.isNotEmpty()
                val byId = sources.associateBy { it.id }
                val group = linkedMapOf<String, SongPhoto>()
                for (id in scope.sources) {
                    val source = byId.getValue(id)
                    val candidates = provider.enumerate(source, scope.excluded.toSet()).photos
                    val ordered = if (source.kind == PhotoSourceKind.DIRECTORY) candidates.sortedBy { it.uri } else candidates
                    for (photo in ordered) {
                        val grant = if (source.kind == PhotoSourceKind.DIRECTORY) source.uris.single() else photo.uri
                        group.putIfAbsent(photo.id, SongPhoto(photo.uri, grant))
                    }
                }
                repository.validate(target, request)
                val ordered = group.entries.sortedBy { if (it.key == scope.featured) 0 else 1 }
                if (target is CoverTarget.Track && ordered.isNotEmpty()) songSpecific = true
                ordered.forEach { selected.putIfAbsent(it.key, it.value) }
            }
            if (configured) {
                if (selected.isEmpty()) null
                else SongPhotos(app, snapshots, selected.values.toList(), songSpecific)
            } else {
                // Both views use existing artwork only when no photo collection is configured.
                // Revoked/unreadable collections never silently reveal an unrelated old cover.
                SongPhotos(app, snapshots, listOf(SongPhoto(song.toString(), "")), false, targets)
            }
        }

        private fun albumTarget(context: Context, song: Uri): CoverTarget.Album? {
            if (song.scheme != ContentResolver.SCHEME_CONTENT || song.authority != MediaStore.AUTHORITY ||
                song.pathSegments.drop(1).take(2) != listOf("audio", "media")) return null
            val columns = arrayOf(MediaStore.Audio.Media.ALBUM_ID, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM)
            val album = context.contentResolver.query(song, columns, null, null, null)?.use {
                if (!it.moveToFirst() || it.getLong(0) <= 0) null
                else CoverTarget.Album(it.getLong(0), it.getString(1), it.getString(2))
            } ?: return null
            val repository = PhotoRepositories.get(context)
            try {
                repository.snapshot(album)
                return album
            } catch (_: PhotoScopeIdentityChanged) {
                // Compilation albums can have sources bound through another current artist.
                return context.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns,
                    MediaStore.Audio.Media.ALBUM_ID + " = ?", arrayOf(album.albumId.toString()), null)?.use { rows ->
                    var match: CoverTarget.Album? = null
                    while (match == null && rows.moveToNext()) {
                        if (rows.getString(2) != album.albumTitleSnapshot) continue
                        val candidate = album.copy(artistSnapshot = rows.getString(1))
                        try { repository.snapshot(candidate); match = candidate }
                        catch (_: PhotoScopeIdentityChanged) { continue }
                    }
                    match
                }
            }
        }
    }
}


