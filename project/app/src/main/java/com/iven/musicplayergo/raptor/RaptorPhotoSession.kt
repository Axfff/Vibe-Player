package com.iven.musicplayergo.raptor

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** v2 checkpoint controller, adapted to the final fixed photo/album-name view. */
internal class RaptorPhotoSession(
    private val strip: RaptorPhotoStrip,
    private val scope: CoroutineScope,
    private val onReadinessChanged: () -> Unit,
    private val shouldAnimate: () -> Boolean
) {
    var preparing = false
        private set
    private var album: RaptorAlbumPhotos? = null
    private var albumName: String? = null
    private val photos = mutableListOf<RaptorPhoto>()
    private var shown = -1
    private var clears = 0
    private var openJob: Job? = null
    private var imageJob: Job? = null

    fun select(song: Uri?, name: String?, cleared: Int) {
        openJob?.cancel()
        imageJob?.cancel()
        album = null
        albumName = name
        photos.clear()
        clears = cleared
        showAlbumName()
        preparing = song != null
        onReadinessChanged()
        if (song == null) return
        openJob = scope.launch {
            val loaded = try {
                withTimeoutOrNull(10_000L) { RaptorAlbumPhotos.open(strip.context, song) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) { null }
            if (loaded == null) {
                finishPreparation()
                return@launch
            }
            album = loaded
            photos.addAll(loaded.photos)
            loadNext(clears.coerceAtMost(photos.lastIndex), false)
        }
    }

    fun update(cleared: Int) {
        if (cleared == clears) return
        val restarted = cleared < clears
        clears = cleared
        if (restarted) {
            imageJob?.cancel()
            showAlbumName()
            if (photos.isNotEmpty()) {
                preparing = true
                onReadinessChanged()
            }
        }
        if (album != null && (restarted || imageJob?.isActive != true)) {
            loadNext(shown + 1, !restarted)
        }
    }

    private fun loadNext(startAt: Int, animate: Boolean) {
        val source = album ?: return
        if (photos.isEmpty() || startAt > photos.lastIndex) return
        imageJob = scope.launch {
            var index = startAt
            while (index <= clears && index in photos.indices) {
                val image = try {
                    source.bitmap(photos[index])
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    photos.clear()
                    album = null
                    showAlbumName()
                    finishPreparation()
                    return@launch
                }
                if (image == null) {
                    photos.removeAt(index)
                    if (photos.isEmpty()) {
                        showAlbumName()
                        finishPreparation()
                        return@launch
                    }
                    if (shown >= 0) strip.updatePosition(shown, photos.size)
                    if (shown < 0) index = index.coerceAtMost(photos.lastIndex)
                    continue
                }
                val wasVisible = shown >= 0
                shown = index
                strip.songSpecific = source.songSpecific
                strip.showPhoto(image, shown, photos.size, animate && wasVisible && shouldAnimate())
                finishPreparation()
                index++
            }
        }
    }

    private fun finishPreparation() {
        if (preparing) {
            preparing = false
            onReadinessChanged()
        }
    }

    private fun showAlbumName() {
        shown = -1
        strip.bind(emptyList(), albumName)
    }
}
