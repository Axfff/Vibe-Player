package com.iven.musicplayergo.raptor

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.net.Uri
import android.os.Build
import android.view.View
import androidx.core.view.isVisible
import com.iven.musicplayergo.R
import com.iven.musicplayergo.databinding.RaptorRadioActivityBinding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** All UI state belongs to the main thread. Slow reads are cancelled when the song or run changes. */
internal class RaptorPhotoStrip(
    private val binding: RaptorRadioActivityBinding,
    private val scope: CoroutineScope,
    private val onReadinessChanged: () -> Unit
) {
    private val context = binding.root.context
    var preparing = false
        private set
    private var album: RaptorAlbumPhotos? = null
    private val photos = mutableListOf<RaptorPhoto>()
    private var shown = -1
    private var clears = 0
    private var openJob: Job? = null
    private var imageJob: Job? = null
    private var animation: ObjectAnimator? = null

    fun select(song: Uri?, cleared: Int) {
        openJob?.cancel()
        imageJob?.cancel()
        album = null
        photos.clear()
        clears = cleared
        hide()
        preparing = song != null
        onReadinessChanged()
        if (song == null) return
        openJob = scope.launch {
            val loaded = try {
                withTimeoutOrNull(10_000L) { RaptorAlbumPhotos.open(context, song) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (loaded == null) {
                finishPreparation()
                return@launch
            }
            album = loaded
            photos.addAll(loaded.photos)
            // Reopening a paused game goes directly to its unlocked photo.
            loadNext(startAt = clears.coerceAtMost(photos.lastIndex), animate = false)
        }
    }

    fun update(cleared: Int) {
        if (cleared == clears) return
        val restarted = cleared < clears
        clears = cleared
        if (restarted) {
            imageJob?.cancel()
            hide()
            if (photos.isNotEmpty()) {
                preparing = true
                onReadinessChanged()
            }
        }
        if (album != null && (restarted || imageJob?.isActive != true)) {
            loadNext(startAt = shown + 1, animate = !restarted)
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
                    // The album was removed or rebound while this run was active.
                    photos.clear()
                    album = null
                    hide()
                    finishPreparation()
                    return@launch
                }
                if (image == null) {
                    photos.removeAt(index)
                    if (photos.isEmpty()) {
                        hide()
                        finishPreparation()
                        return@launch
                    }
                    if (shown >= 0) updatePosition()
                    if (shown < 0) index = index.coerceAtMost(photos.lastIndex)
                    continue
                }
                val wasVisible = binding.raptorPhotoPanel.isVisible
                shown = index
                binding.raptorAlbumPhoto.setImageBitmap(image)
                updatePosition()
                binding.raptorPhotoPanel.isVisible = true
                finishPreparation()
                if (animate && wasVisible) shake()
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

    private fun updatePosition() {
        binding.raptorPhotoPosition.text = context.getString(R.string.raptor_photo_position, shown + 1, photos.size)
    }

    private fun shake() {
        if (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled()) return
        animation?.cancel()
        animation = ObjectAnimator.ofFloat(binding.raptorAlbumPhoto, View.ROTATION, 0f, -2f, 1.5f, 0f).apply {
            duration = 240L
            start()
        }
    }

    private fun hide() {
        shown = -1
        animation?.cancel()
        binding.raptorAlbumPhoto.rotation = 0f
        binding.raptorAlbumPhoto.setImageDrawable(null)
        binding.raptorPhotoPanel.isVisible = false
    }
}
