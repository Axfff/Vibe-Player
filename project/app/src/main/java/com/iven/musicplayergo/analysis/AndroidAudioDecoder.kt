package com.iven.musicplayergo.analysis

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

internal data class AudioExcerpt(val samples: FloatArray, val reachedDurationLimit: Boolean)

internal data class NativeAudioExcerpt(
    val channels: Array<FloatArray>,
    val sampleRate: Int,
    val reachedDurationLimit: Boolean
)

/** Channels are borrowed until the callback returns, never retained for the whole song. */
internal data class NativeAudioWindow(
    val channels: Array<FloatArray>,
    val sampleRate: Int,
    val startSeconds: Double,
    val final: Boolean
)

/** Decode local audio as bounded excerpts or overlapping full-song windows, off the UI thread. */
internal class AndroidAudioDecoder(private val context: Context) {
    /** 24 s windows, 8 s overlap. PCM storage stays bounded even for long recordings. */
    suspend fun forEachNativeWindow(uri: Uri, consume: suspend (NativeAudioWindow) -> Unit) =
        withContext(Dispatchers.IO) {
            decodePcm(uri, 24, retainChannels = true, consume = consume)
            Unit
        }

    suspend fun decode(uri: Uri, maxSeconds: Int = 30): AudioExcerpt = withContext(Dispatchers.IO) {
        val pcm = decodePcm(uri, maxSeconds, retainChannels = false)
        val coroutine = currentCoroutineContext()
        val mono = resampleTo16k(pcm.channels.single(), pcm.frameCount, pcm.sampleRate) {
            coroutine.ensureActive()
        }
        AudioExcerpt(mono, pcm.reachedDurationLimit)
    }

    /** Keep the source rate and up to two separate channels for audio onset and style features. */
    suspend fun decodeNative(uri: Uri, maxSeconds: Int = 30): NativeAudioExcerpt = withContext(Dispatchers.IO) {
        val pcm = decodePcm(uri, maxSeconds, retainChannels = true)
        val channels = if (pcm.reachedDurationLimit) pcm.channels else {
            Array(pcm.channels.size) { channel -> pcm.channels[channel].copyOf(pcm.frameCount) }
        }
        NativeAudioExcerpt(channels, pcm.sampleRate, pcm.reachedDurationLimit)
    }

    private class DecodedPcm(
        val channels: Array<FloatArray>,
        val sampleRate: Int,
        val frameCount: Int
    ) {
        val reachedDurationLimit: Boolean get() = frameCount == channels.first().size
    }

    private suspend fun decodePcm(
        uri: Uri, maxSeconds: Int, retainChannels: Boolean,
        consume: (suspend (NativeAudioWindow) -> Unit)? = null
    ): DecodedPcm {
        require(uri.scheme in setOf("content", "file", "android.resource")) { "Only local audio URIs are supported" }
        require(maxSeconds in 1..60) { "Excerpt duration must be between 1 and 60 seconds" }
        val coroutine = currentCoroutineContext()
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var started = false
        try {
            if (uri.scheme == "android.resource") {
                val asset = context.contentResolver.openAssetFileDescriptor(uri, "r")
                    ?: throw IOException("Unable to open bundled audio")
                asset.use { extractor.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            } else {
                extractor.setDataSource(context, uri, null)
            }
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("No audio track")
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: throw IOException("Missing audio MIME type")
            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()
            started = true
            var sourceRate = 0
            var channels = 0
            var encoding = AudioFormat.ENCODING_PCM_16BIT
            var samples = emptyArray<FloatArray>()
            var count = 0
            var totalFrames = 0L
            var inputDone = false
            var outputDone = false
            var lastProgress = SystemClock.elapsedRealtime()
            val info = MediaCodec.BufferInfo()
            while (!outputDone) {
                coroutine.ensureActive()
                if (SystemClock.elapsedRealtime() - lastProgress > 15_000) throw IOException("Audio decoder stalled")
                if (!inputDone) {
                    val index = decoder.dequeueInputBuffer(10_000)
                    if (index >= 0) {
                        val input = decoder.getInputBuffer(index) ?: throw IOException("Missing decoder input")
                        input.clear()
                        val size = extractor.readSampleData(input, 0)
                        if (size < 0) {
                            decoder.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            decoder.queueInputBuffer(index, 0, size, extractor.sampleTime.coerceAtLeast(0), 0)
                            extractor.advance()
                        }
                        lastProgress = SystemClock.elapsedRealtime()
                    }
                }
                when (val index = decoder.dequeueOutputBuffer(info, 10_000)) {
                    MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val decoded = decoder.outputFormat
                        val rate = decoded.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        val countChannels = decoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        val pcm = if (decoded.containsKey(MediaFormat.KEY_PCM_ENCODING)) decoded.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                        if (rate !in 8_000..192_000 || countChannels !in 1..8 ||
                            pcm !in listOf(AudioFormat.ENCODING_PCM_16BIT, AudioFormat.ENCODING_PCM_FLOAT)) {
                            throw IOException("Unsupported decoder PCM format")
                        }
                        if (totalFrames > 0 && (rate != sourceRate || countChannels != channels || pcm != encoding)) {
                            throw IOException("Audio format changed during decoding")
                        }
                        val outputChannels = if (retainChannels) min(countChannels, 2) else 1
                        if (count == 0 && (sourceRate != rate || samples.size != outputChannels)) {
                            samples = Array(outputChannels) { FloatArray(rate * maxSeconds) }
                        }
                        sourceRate = rate
                        channels = countChannels
                        encoding = pcm
                        lastProgress = SystemClock.elapsedRealtime()
                    }
                    MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    else -> if (index >= 0) {
                        try {
                            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                                if (sourceRate == 0) throw IOException("Decoder did not report its output format")
                                val bytesPerSample = if (encoding == AudioFormat.ENCODING_PCM_FLOAT) 4 else 2
                                val frameBytes = bytesPerSample * channels
                                if (info.size % frameBytes != 0) throw IOException("Incomplete PCM frame")
                                val output = decoder.getOutputBuffer(index) ?: throw IOException("Missing decoder output")
                                output.order(ByteOrder.LITTLE_ENDIAN)
                                output.position(info.offset)
                                output.limit(info.offset + info.size)
                                val capacity = samples.first().size
                                val frames = if (consume == null) min(info.size / frameBytes, capacity - count)
                                    else info.size / frameBytes
                                repeat(frames) {
                                    var sum = 0f
                                    repeat(channels) { channel ->
                                        val value = if (encoding == AudioFormat.ENCODING_PCM_FLOAT) output.float else output.short / 32768f
                                        if (!value.isFinite()) throw IOException("Non-finite decoded sample")
                                        if (retainChannels) {
                                            if (channel < samples.size) samples[channel][count] = value
                                        } else {
                                            sum += value
                                        }
                                    }
                                    if (!retainChannels) samples[0][count] = (sum / channels).coerceIn(-1f, 1f)
                                    count++
                                    totalFrames++
                                    if (count == capacity && consume != null) {
                                        coroutine.ensureActive()
                                        consume(NativeAudioWindow(samples, sourceRate,
                                            (totalFrames - count).toDouble() / sourceRate, false))
                                        val overlap = sourceRate * 8
                                        samples.forEach { it.copyInto(it, 0, capacity - overlap, capacity) }
                                        count = overlap
                                    }
                                }
                                if (count == capacity && consume == null) outputDone = true
                            }
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                            lastProgress = SystemClock.elapsedRealtime()
                        } finally {
                            decoder.releaseOutputBuffer(index, false)
                        }
                    }
                }
            }
            if (count == 0 || sourceRate == 0) throw IOException("No decodable audio")
            if (consume != null) {
                coroutine.ensureActive()
                consume(NativeAudioWindow(Array(samples.size) { samples[it].copyOf(count) },
                    sourceRate, (totalFrames - count).toDouble() / sourceRate, true))
            }
            return DecodedPcm(samples, sourceRate, count)
        } finally {
            if (started) runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }
}

/** Windowed-sinc anti-alias resampler for the bounded mono excerpt. */
internal fun resampleTo16k(input: FloatArray, count: Int, sourceRate: Int, checkCancelled: () -> Unit): FloatArray {
    require(count in 1..input.size && sourceRate > 0)
    if (sourceRate == 16_000) return input.copyOf(count)
    val outputLength = (count.toLong() * 16_000 / sourceRate).toInt()
    val output = FloatArray(outputLength)
    val cutoff = min(1.0, 16_000.0 / sourceRate) * 0.95
    val radius = 16
    for (i in output.indices) {
        if (i % 1024 == 0) checkCancelled()
        val position = i.toDouble() * sourceRate / 16_000
        val center = floor(position).toInt()
        var weighted = 0.0
        var normalization = 0.0
        for (j in (center - radius + 1)..(center + radius)) {
            if (j !in 0 until count) continue
            val distance = position - j
            val argument = PI * distance * cutoff
            val sinc = if (argument == 0.0) 1.0 else sin(argument) / argument
            val window = 0.5 + 0.5 * cos(PI * distance / radius)
            val weight = cutoff * sinc * window
            weighted += input[j] * weight
            normalization += weight
        }
        // A sinc interpolator can overshoot on sharp transients; keep PCM in range.
        output[i] = if (normalization == 0.0) 0f else (weighted / normalization).toFloat().coerceIn(-1f, 1f)
    }
    return output
}
