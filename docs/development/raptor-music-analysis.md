# Raptor Radio music analysis on Android

Use `RaptorTrackAnalyzer` from Kotlin code in the Android `:app` module. It opens an existing local audio URI, decodes through end of stream and runs the bundled scene model and beat detector on the device. The analyzer manages I/O and CPU dispatching. It needs an Android context and permission to read the selected URI. Its optional suspending `onProgress` callback reports processed seconds; switch to Main before updating views. The result is returned after the entire track has been analyzed; library audio continues during this preparation.

## Analyze a library track

The library uses `song.id?.toContentUri()` from `com.iven.musicplayergo.extensions`. A document picker can supply its granted `content://` URI directly.
For a bundled track, use the local `android.resource://` URI for its raw audio resource.

In a Fragment with a view, call the suspend API from that view's lifecycle scope. The callbacks below represent the caller's result and error UI.

```kotlin
import android.net.Uri
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.iven.musicplayergo.analysis.RaptorTrackAnalysis
import com.iven.musicplayergo.analysis.RaptorTrackAnalyzer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal fun Fragment.analyzeLocalTrack(
    uri: Uri,
    render: (RaptorTrackAnalysis) -> Unit,
    showError: (Exception) -> Unit
): Job = viewLifecycleOwner.lifecycleScope.launch {
    val analysis = try {
        RaptorTrackAnalyzer(requireContext()).analyze(uri)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        showError(error)
        return@launch
    }
    render(analysis)
}
```

Cancel the returned job before starting analysis for a different selection. The current song menu uses the same analyzer in [RaptorAnalysisDialogFragment](../../project/app/src/main/java/com/iven/musicplayergo/analysis/RaptorAnalysisDialogFragment.kt) and cancels on dismissal. Invalid, unreadable, or unsupported audio can fail the call. Treat successful analysis with no detected beat as a normal result.

## Read the result

- `durationSeconds` is the complete decoded duration. `reachedDurationLimit` remains for result compatibility and is false for full-song results; failures throw rather than return an apparently complete prefix.
- `bpm` is a duration-weighted summary of the detected window tempos, or `null` when no steady beat is detected. It is not a claim that tempo is constant. `beats` contains absolute measured timestamps in ascending order through the entire track; gameplay uses these timestamps, not a grid generated from the summary BPM.
- `scenes` gives a theme and confidence every eight seconds, including the final partial window. `startSeconds` is measured from the beginning of the track.
- `theme` is `drift`, `groove`, `surge`, or `neutral`. Confidence is the model's top class score on a 0–1 scale. Scores below 0.45 use Neutral. Quiet audio or insufficient signal can produce Neutral with a score of zero.

For synced visuals, convert the actual playback position from milliseconds to seconds without modulo. Apply scene changes on the next detected beat, or by time when no beat has occurred in the last second. At the end, keep the final scene; only an actual player seek/repeat returns to the opening.

## Full-song processing decision — 2026-12-02

Decision / reason: use 24-second native PCM windows with 8 seconds of overlap, splitting beat ownership at the middle of the overlap. Each window estimates its own tempo; timestamps are offset to song time and near-duplicate boundary detections are suppressed. Scene windows remain aligned to absolute multiples of eight seconds. This retains context around seams while avoiding whole-song PCM allocation. Source-rate stereo is preserved, including opposite-phase beat cues.

Action / owner: [Issue #98](https://github.com/Axfff/Vibe-Player/issues/98), Shiyuan / Codex-assisted implementation. The separate photo-mood analyzer deliberately retains its bounded excerpt contract. Peihan's challenge rules are outside this change.

Cost: for N decoded frames, decoding and fixed-size window analysis grow linearly with N. PCM working storage depends on sample rate and channel count, not song length (24 seconds × at most two float channels, plus a final partial-window copy). At the maximum accepted 192 kHz stereo rate the main buffer is about 35 MiB; ordinary 48 kHz stereo is about 9 MiB. Compact beat/scene lists grow with duration. Cancellation is checked during decoding and between analysis windows. Local media must be decodable by the device; this does not add streaming URLs or guarantee every musical beat is detected.

Verification: full-song decoder/tempo/cancellation instrumentation, boundary and later-scene tests, and actual-clock/seek/completion/playlist device tests are recorded with results in the implementation PR. Keep failures and exact tested revisions there.

## Build and verify

Gradle copies the [shared model JSON](../../demos/beat-runner/public/model.json) into the Android app's assets. Replace the shared artifact through the [training workflow](../../demos/beat-runner/model/README.md) when updating the model. The JavaScript and Kotlin parity tests pin the preprocessing and prediction contract.

- Use `:app:testDebugUnitTest` for classifier and beat parity.
- Use `:app:connectedDebugAndroidTest` on a disposable API 33 emulator for decoding, packaged-model and song-menu checks. Follow the [development workflow](workflow.md#from-source-to-a-running-app) for emulator setup.
- CI assembles the debug build for verification. Prepare a manual APK release package when a release is requested.
