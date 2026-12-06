package com.iven.musicplayergo.photos

import android.widget.ImageView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.iven.musicplayergo.R
import com.iven.musicplayergo.covers.CoverTarget
import com.iven.musicplayergo.covers.loadCover
import com.iven.musicplayergo.extensions.toContentUri
import com.iven.musicplayergo.models.Music
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow

/** View-owned work; a new song/revision cancels old enumeration and decoding. */
internal class SongPhotoSlideshow(
    private val image: ImageView,
    owner: LifecycleOwner,
    private val currentSong: () -> Music?,
    private val positionMs: () -> Int
) {
    private var refreshRevision = 0L
    private data class Selection(val song: Music?, val photos: Long, val refresh: Long)
    private val job = owner.lifecycleScope.launch {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            flow {
                while (currentCoroutineContext().isActive) {
                    emit(Selection(currentSong(), PhotoRepositories.revision, refreshRevision))
                    delay(200)
                }
            }.distinctUntilChanged().collectLatest { selection ->
                placeholder()
                val song = selection.song
                if (song?.id == null) {
                    if (song != null) image.loadCover(CoverTarget.Album(song.albumId ?: 0, song.artist, song.album))
                    return@collectLatest
                }
                val source = try {
                    withTimeoutOrNull(10_000) { SongPhotos.open(image.context, song.id.toContentUri()) }
                } catch (cancelled: CancellationException) { throw cancelled }
                  catch (_: Exception) { null }
                if (source == null) return@collectLatest
                val photos = source.photos.toMutableList()
                var shown: SongPhoto? = null
                // The eight-second presentation clock must not cancel slow source loading.
                // Only a song/source/lifecycle change cancels the complete request.
                while (currentCoroutineContext().isActive && photos.isNotEmpty()) {
                    val index = (positionMs().coerceAtLeast(0) / 8_000) % photos.size
                    val photo = photos[index]
                    if (shown == photo) { delay(200); continue }
                    val bitmap = try {
                        withTimeoutOrNull(10_000) { source.bitmap(photo) }
                    } catch (cancelled: CancellationException) { throw cancelled }
                      catch (_: Exception) { null }
                    if (bitmap == null) {
                        photos.removeAt(index)
                        continue
                    }
                    image.scaleType = ImageView.ScaleType.CENTER_CROP
                    image.setImageBitmap(bitmap)
                    shown = photo
                    delay(200)
                }
                placeholder()
            }
        }
    }

    private fun placeholder() {
        image.scaleType = ImageView.ScaleType.CENTER_INSIDE
        image.setImageResource(R.drawable.ic_music_note_cover_alt)
    }

    fun refresh() { refreshRevision++ }
    fun close() { job.cancel() }
}

