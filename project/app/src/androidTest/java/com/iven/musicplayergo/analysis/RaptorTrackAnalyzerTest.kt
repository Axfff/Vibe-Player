package com.iven.musicplayergo.analysis

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class RaptorTrackAnalyzerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val directory = File(context.cacheDir, "raptor-audio-${System.nanoTime()}").apply { mkdirs() }

    @After fun cleanup() {
        directory.deleteRecursively()
    }

    @Test fun fullSongKeepsBeatsAcrossOverlappingWindowBoundaries() = runBlocking {
        val audio = waveFile("rhythm.wav", seconds = 32) { frame ->
            val phase = ((frame - 6000) % (RATE / 2)).toDouble() / RATE
            if (frame >= 6000 && phase < 0.07) {
                0.7 * sin(2 * PI * 100 * phase) * exp(-55 * phase)
            } else 0.0
        }
        val result = RaptorTrackAnalyzer(context).analyze(audio)
        assertEquals(32.0, result.durationSeconds, 0.001)
        assertFalse(result.reachedDurationLimit)
        assertEquals(120, result.bpm)
        assertEquals(64, result.beats.size)
        result.beats.forEachIndexed { i, time ->
            assertEquals(0.25 + i * 0.5, time, 0.025)
        }
        assertEquals(listOf(0.0, 8.0, 16.0, 24.0), result.scenes.map { it.startSeconds })
        val webConfidences = List(4) { 0.868092489798392 }
        result.scenes.zip(webConfidences).forEach { (scene, webConfidence) ->
            assertEquals("groove", scene.theme)
            assertEquals(webConfidence, scene.confidence, 1e-6)
        }
    }

    @Test fun tempoChangeAfterThirtySecondsIsMeasuredFromLaterAudio() = runBlocking {
        val progress = mutableListOf<Double>()
        val result = RaptorTrackAnalyzer(context).analyze(waveFile("tempo-change.wav", 96) { frame ->
            val seconds = frame.toDouble() / RATE
            val phase = if (seconds < 40) (seconds - .25) % .5 else (seconds - 40.25) % .75
            if (phase in 0.0..0.07) .7 * sin(2 * PI * 100 * phase) * exp(-55 * phase) else 0.0
        }) { progress += it }
        assertEquals(96.0, result.durationSeconds, .001)
        assertFalse(result.reachedDurationLimit)
        assertEquals((0 until 96 step 8).map { it.toDouble() }, result.scenes.map { it.startSeconds })
        val early = result.beats.filter { it in 4.0..28.0 }
        val late = result.beats.filter { it in 64.0..95.9 }
        assertTrue(early.size > 40)
        assertTrue(late.size > 35)
        early.zipWithNext().forEach { (a, b) -> assertEquals(.5, b - a, .025) }
        late.zipWithNext().forEach { (a, b) -> assertEquals(.75, b - a, .025) }
        assertTrue(result.beats.zipWithNext().all { (a, b) -> b - a >= .15 })
        assertEquals(96.0, progress.last(), .001)
        assertTrue(progress.zipWithNext().all { (a, b) -> b > a })
    }

    @Test fun longSilentTrackUsesBoundedWindowsAndCancellationReleasesDecoder() = runBlocking {
        val uri = waveFile("long-silence.wav", 73) { 0.0 }
        val starts = mutableListOf<Double>()
        AndroidAudioDecoder(context).forEachNativeWindow(uri) { window ->
            starts += window.startSeconds
            assertTrue(window.channels.all { it.size <= RATE * 24 })
            if (window.final) assertEquals(73.0, window.startSeconds + window.channels[0].size.toDouble() / RATE, .001)
        }
        assertEquals(listOf(0.0, 16.0, 32.0, 48.0, 64.0), starts)
        var callbacks = 0
        val cancelled = launch {
            RaptorTrackAnalyzer(context).analyze(uri) {
                callbacks++
                currentCoroutineContext().cancel()
            }
        }
        cancelled.join()
        assertTrue(cancelled.isCancelled)
        assertEquals(1, callbacks)
        val result = RaptorTrackAnalyzer(context).analyze(uri)
        assertEquals(73.0, result.durationSeconds, .001)
        assertTrue(result.beats.isEmpty())
        assertNull(result.bpm)
        assertTrue(result.scenes.all { it.theme == "neutral" })
        // The independent photo-mood analyzer still intentionally requests bounded excerpts.
        assertTrue(AndroidAudioDecoder(context).decode(uri).reachedDurationLimit)
    }

    @Test fun silenceHasNoBeatsAndUsesNeutralScene() = runBlocking {
        val result = RaptorTrackAnalyzer(context).analyze(waveFile("silence.wav", seconds = 4) { 0.0 })
        assertEquals(4.0, result.durationSeconds, 0.001)
        assertFalse(result.reachedDurationLimit)
        assertNull(result.bpm)
        assertTrue(result.beats.isEmpty())
        assertEquals(listOf(RaptorSceneWindow(0.0, "neutral", 0.0)), result.scenes)
    }

    private fun waveFile(name: String, seconds: Int, sample: (Int) -> Double): Uri {
        val frames = RATE * seconds
        val dataBytes = frames * Short.SIZE_BYTES
        val wave = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray()).putInt(36 + dataBytes)
            put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
            putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
            put("data".toByteArray()).putInt(dataBytes)
            repeat(frames) { putShort((sample(it) * Short.MAX_VALUE).roundToInt().toShort()) }
        }
        return Uri.fromFile(File(directory, name).apply { writeBytes(wave.array()) })
    }

    private companion object {
        const val RATE = 24_000
    }
}
