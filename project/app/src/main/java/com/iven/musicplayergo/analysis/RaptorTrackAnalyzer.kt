package com.iven.musicplayergo.analysis

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal data class RaptorSceneWindow(
    val startSeconds: Double,
    val theme: String,
    val confidence: Double
)

internal data class RaptorTrackAnalysis(
    val durationSeconds: Double,
    val reachedDurationLimit: Boolean,
    val bpm: Int?,
    val beats: List<Double>,
    val scenes: List<RaptorSceneWindow>
)

/** Analyzes the entire local track without retaining whole-song PCM. */
internal class RaptorTrackAnalyzer(context: Context) {
    private val appContext = context.applicationContext
    private val decoder = AndroidAudioDecoder(appContext)

    suspend fun analyze(uri: Uri, onProgress: suspend (Double) -> Unit = {}): RaptorTrackAnalysis = withContext(Dispatchers.Default) {
        val model = withContext(Dispatchers.IO) {
            appContext.assets.open(MODEL_ASSET).bufferedReader().use {
                RaptorStyleModel.fromJson(it.readText())
            }
        }
        val beats = mutableListOf<Double>()
        val scenes = mutableListOf<RaptorSceneWindow>()
        var analyzedUntil = 0.0
        var nextScene = 0.0
        var weightedTempo = 0.0
        var tempoSeconds = 0.0
        decoder.forEachNativeWindow(uri) { audio ->
            withContext(Dispatchers.Default) {
                val end = audio.startSeconds + audio.channels.first().size.toDouble() / audio.sampleRate
                // Split the 8 s overlap in the middle: four seconds of context on either side.
                val ownedEnd = if (audio.final) end else end - 4.0
                val timing = detectRaptorBeats(audio.channels, audio.sampleRate) { ensureActive() }
                timing.beats.forEach { local ->
                    val absolute = audio.startSeconds + local
                    if (absolute >= analyzedUntil && absolute < ownedEnd &&
                        (beats.isEmpty() || absolute - beats.last() >= 0.15)) beats.add(absolute)
                }
                timing.bpm?.let { bpm ->
                    val seconds = ownedEnd - analyzedUntil
                    weightedTempo += bpm * seconds
                    tempoSeconds += seconds
                }
                while (nextScene < end && (audio.final || nextScene + RaptorStyleModel.WINDOW_SECONDS <= end)) {
                    ensureActive()
                    val prediction = model.predict(audio.channels, audio.sampleRate, nextScene - audio.startSeconds)
                    val theme = if (prediction.confidence >= RaptorStyleModel.MIN_SCENE_CONFIDENCE) prediction.style else "neutral"
                    scenes.add(RaptorSceneWindow(nextScene, theme, prediction.confidence))
                    nextScene += RaptorStyleModel.WINDOW_SECONDS
                }
                analyzedUntil = ownedEnd
                onProgress(analyzedUntil)
            }
        }
        RaptorTrackAnalysis(analyzedUntil, false,
            if (tempoSeconds > 0) (weightedTempo / tempoSeconds).roundToInt() else null, beats, scenes)
    }

    companion object {
        const val MODEL_ASSET = "raptor/model.json"
    }
}
