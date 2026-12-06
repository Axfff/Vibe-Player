package com.iven.musicplayergo.raptor

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.provider.Settings
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import com.iven.musicplayergo.R

/** Fixed frame and labels; only the actual image is allowed to move. No photo color filter. */
class RaptorPhotoStrip @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    LinearLayout(context, attrs) {
    internal val image = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
    internal val counter = TextView(context)
    internal var songSpecific = false
    internal val progress = LinearLayout(context)
    internal val album = TextView(context).apply {
        setTextColor(0xFFFFF2DE.toInt())
        textSize = 30f
        typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        maxLines = 3
        ellipsize = android.text.TextUtils.TruncateAt.END
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), 0, dp(16), 0)
        setShadowLayer(dp(2).toFloat(), dp(2).toFloat(), dp(2).toFloat(), 0xFF08121B.toInt())
    }
    private val title = TextView(context)
    private var theme = "neutral"
    private val motif = object : View(context) {
        private val paint = Paint()
        override fun onDraw(canvas: Canvas) {
            canvas.drawColor(when(theme) {
                "drift" -> 0xFF103A49.toInt()
                "groove" -> 0xFF492045.toInt()
                "surge" -> 0xFF342258.toInt()
                else -> 0xFF293745.toInt()
            })
            canvas.save()
            canvas.translate(width * .42f, height * .15f)
            canvas.scale(width / 650f, height / 150f)
            RaptorSceneArt.motif(canvas, theme, paint)
            canvas.restore()
        }
    }
    private var photos: List<Bitmap> = emptyList()
    private var shownIndex = -1
    private var shake: ObjectAnimator? = null
    internal val companion = RaptorCompanionView(context)
    internal var companionPlacement = CompanionPlacement.OFF
        private set
    private var hasPhoto = false
    private var companionEnabled = false
    private var alternating = false
    private var reducedMotion = false
    private var companionSeconds = 0.0
    private var settlement: CompanionPose? = null

    init {
        orientation = VERTICAL
        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        title.setTextColor(0xFFFFF2DE.toInt())
        title.textSize = 14f
        title.setTypeface(null, Typeface.BOLD)
        counter.setTextColor(0xFF08121B.toInt())
        counter.setBackgroundColor(0xFFFFF2DE.toInt())
        counter.setPadding(dp(8), 0, dp(8), 0)
        counter.textSize = 14f
        header.addView(title, LayoutParams(0, -2, 1f))
        header.addView(counter, LayoutParams(-2, -2))
        addView(header, LayoutParams(-1, dp(28)))
        val frame = FrameLayout(context).apply {
            setBackgroundResource(R.drawable.raptor_game_panel)
            clipToOutline = true
        }
        frame.addView(motif, FrameLayout.LayoutParams(-1, -1))
        frame.addView(album, FrameLayout.LayoutParams(-1, -1))
        frame.addView(image, FrameLayout.LayoutParams(-1, -1))
        frame.addView(companion, FrameLayout.LayoutParams(-1, dp(112), Gravity.TOP))
        companion.visibility = GONE
        addView(frame, LayoutParams(-1, dp(136)))
        progress.gravity = Gravity.CENTER_VERTICAL
        addView(progress, LayoutParams(-1, dp(28)))
        bind(emptyList(), null)
    }

    internal fun bind(bitmaps: List<Bitmap>, albumName: String?) {
        stopMotion()
        photos = bitmaps
        shownIndex = -1
        image.setImageDrawable(null)
        album.text = albumName?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }
            ?: context.getString(R.string.raptor_unknown_album)
        showPhotoMode(photos.isNotEmpty())
        setPhotoCount(photos.size)
        present(0, theme, false)
    }

    private fun showPhotoMode(hasPhotos: Boolean) {
        hasPhoto = hasPhotos
        title.setText(if (!hasPhotos) R.string.raptor_album else if (songSpecific) R.string.raptor_song_photos else R.string.raptor_album_photos)
        image.isVisible = hasPhotos
        album.isVisible = !hasPhotos
        motif.isVisible = !hasPhotos
        counter.visibility = if (hasPhotos) VISIBLE else INVISIBLE
        progress.visibility = if (hasPhotos) VISIBLE else INVISIBLE
        updateCompanionPlacement()
    }

    internal fun presentCompanion(enabled: Boolean, alternate: Boolean, signal: RaptorSignal,
                                  seconds: Double, playing: Boolean, motionEnabled: Boolean,
                                  result: CompanionPose?, foreground: Boolean) {
        companionEnabled = enabled
        alternating = alternate
        reducedMotion = !motionEnabled
        companionSeconds = seconds
        settlement = result
        if (theme != signal.theme) {
            theme = signal.theme
            album.setTextColor(RaptorSceneArt.accent(theme))
            motif.invalidate()
        }
        updateCompanionPlacement()
        companion.present(signal, seconds, playing, motionEnabled, result, foreground && enabled)
    }

    private fun updateCompanionPlacement() {
        val next = RaptorCompanion.placement(companionEnabled, hasPhoto, alternating,
            reducedMotion, companionSeconds, settlement)
        val full = next == CompanionPlacement.FULL
        val corner = next == CompanionPlacement.CORNER
        image.isVisible = hasPhoto && !full
        motif.isVisible = !hasPhoto || full
        album.isVisible = !hasPhoto || full
        companion.isVisible = full || corner
        if (next != companionPlacement) {
            companionPlacement = next
            companion.layoutParams = FrameLayout.LayoutParams(if (corner) dp(96) else -1,
                dp(if (corner) 96 else 112), if (corner) Gravity.BOTTOM or Gravity.END else Gravity.TOP)
            album.layoutParams = FrameLayout.LayoutParams(-1, if (full) dp(24) else -1,
                if (full) Gravity.BOTTOM else Gravity.TOP)
            album.textSize = if (full) 13f else 30f
            album.maxLines = if (full) 1 else 3
            album.gravity = if (full) Gravity.CENTER else Gravity.CENTER_VERTICAL
        }
        val label = if (companionEnabled && settlement != null) {
            if (settlement == CompanionPose.CELEBRATE) R.string.raptor_companion_record else R.string.raptor_companion_encourage
        } else if (!hasPhoto) R.string.raptor_album else if (songSpecific) R.string.raptor_song_photos else R.string.raptor_album_photos
        val text = context.getString(label)
        if (title.text != text) title.text = text
    }

    internal fun suspendCompanion() = companion.suspendMotion()

    private fun setPhotoCount(count: Int) {
        val visibleCount = count.coerceAtMost(5)
        if (progress.childCount == visibleCount) return
        progress.removeAllViews()
        repeat(visibleCount) { index ->
            progress.addView(TextView(context).apply {
                text = "${index + 1}"
                gravity = Gravity.CENTER
                textSize = 12f
            }, LayoutParams(0, dp(20), 1f).apply { setMargins(dp(3), 0, dp(3), 0) })
        }
    }

    internal fun present(checkpoints: Int, scene: String, animate: Boolean) {
        if (theme != scene) {
            theme = scene
            album.setTextColor(RaptorSceneArt.accent(theme))
            motif.invalidate()
        }
        if (photos.isEmpty()) return
        val index = checkpoints.coerceIn(0, photos.lastIndex)
        if (shownIndex == index) return
        showPhoto(photos[index], index, photos.size, animate)
    }

    /** Lazy v2 photo loading shares this fixed frame with the metadata fallback. */
    internal fun showPhoto(bitmap: Bitmap, index: Int, total: Int, animate: Boolean) {
        val changed = shownIndex >= 0
        shownIndex = index
        stopMotion()
        showPhotoMode(true)
        setPhotoCount(total)
        image.clearColorFilter()
        image.setImageBitmap(bitmap)
        updatePosition(index, total)
        val enabled = if (Build.VERSION.SDK_INT >= 26) ValueAnimator.areAnimatorsEnabled()
            else Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
        if (changed && animate && enabled) {
            val offset = dp(2).toFloat()
            shake = ObjectAnimator.ofFloat(image, "translationX", 0f, offset, -offset, offset / 2, 0f).apply {
                duration = 140
                start()
            }
        }
    }

    internal fun updatePosition(index: Int, total: Int) {
        setPhotoCount(total)
        counter.text = context.getString(R.string.raptor_photo_count, index + 1, total)
        image.contentDescription = "${title.text} ${counter.text}"
        val first = (index - 2).coerceIn(0, maxOf(0, total - progress.childCount))
        for (i in 0 until progress.childCount) {
            (progress.getChildAt(i) as TextView).apply {
                text = "${first + i + 1}"
                setTextColor(if (first + i == index) 0xFF08121B.toInt() else 0xFFFFF2DE.toInt())
                setBackgroundColor(if (first + i == index) 0xFFFFF2DE.toInt() else 0xFF3C4851.toInt())
            }
        }
    }

    internal fun stopMotion() { shake?.cancel(); shake = null; image.translationX = 0f }
    override fun onDetachedFromWindow() { stopMotion(); suspendCompanion(); super.onDetachedFromWindow() }
    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
}
