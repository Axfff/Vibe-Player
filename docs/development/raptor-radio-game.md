# Android Raptor Radio game

## Sprint story draft

As a Vibe-Player listener, I want to play an endless runner whose world follows my music so that changing songs changes the game experience.

- **AC1** Open the game from the library and choose any of the bundled tracks. The game can also use a selected library track or audio document.
- **AC2** Start, jump, pause, resume and retry with touch controls. An obstacle collision ends the run, and the best score persists in the app.
- **AC3** The on-device analyzer selects scenes from the track and detects beat times. The game reads the playback position for beat pulses and scene changes. Audio with no detected beat remains playable.
- **AC4** Leaving the game pauses playback. Unreadable audio is recoverable by choosing another track. The ordinary library, queue and playback controls remain usable after leaving the game.

Tasks: port the game and renderer, connect analysis and playback, add the library and soundtrack controls, and verify the feature on Android. Provisional estimate on 2026-11-22 is 12 engineering hours with working on-device analysis and a disposable emulator. Proposed Sprint 5 feature under Option B. The team can confirm the owner, reviewer and sprint assignment.

The game builds on the [Android music analysis API](raptor-music-analysis.md) in [PR #81](https://github.com/Axfff/Vibe-Player/pull/81).

## Beat-timed obstacle extension

Planned 2026-11-28 for the Android demo on [PR #82](https://github.com/Axfff/Vibe-Player/pull/82). Estimate 3 engineering hours for playback-clock integration, playable obstacle spacing and regression verification using the existing analysis API. Implementation is Codex-assisted for Shiyuan Lin. Team sprint assignment and reviewer are unconfirmed.

On tracks with detected beats, each cactus reaches the runner on a selected beat. Jump a little ahead of it so the runner is in the air when the beat lands. The first crossing comes at least 2 seconds into the song. Later crossings use the first detected beat at least 0.80 seconds after the last crossing, including at the loop seam. A suspended or paused playback clock freezes the course. Retry replays the same opening. Tracks without detected beats retain the original crystal and spike course.

To compare by ear, play Afterglow and then Meteor FM. Listen and watch where the cactus crosses the runner, pause and resume, then retry the same track. The JVM tests also check center alignment and clearability on 86 and 145 BPM grids through repeated excerpt loops and the full speed ramp.

## Play the demo

Open **Raptor Radio** from the library actions. Start with Afterglow, Signal Hop or Meteor FM. Tap the stage or **Jump** to clear obstacles. Use **Pause** and **Resume run** to continue the same run, or **Run again** after a collision.

To use a library song, long-press it and select **Play Raptor Radio**. The game also accepts an audio document through **Open local audio**. It analyzes and loops up to the first 30 seconds of the chosen track. The game pauses if it leaves the foreground and saves the best score locally.

## Implementation and verification

- `RaptorRun` handles physics, collisions and scoring in 480 × 222 world coordinates. `RaptorStageView` draws the scene in those coordinates at the view's scale.
- `RaptorRadioActivity` sends each chosen URI to `RaptorTrackAnalyzer`. It gives the returned duration to `RaptorPlayback` and uses the player's position in seconds with `RaptorTimeline`. Scene changes with a steady rhythm land on the next detected beat. If there is no steady beat, the model's windows still select scenes by time.
- Audio focus loss or a new library playback command during a run pauses the game. The game retains its own player and keeps song selection and scoring separate from the library queue.
- The Android soundtrack clips are generated from the original web synth. From the repository root, run `node demos/beat-runner/tools/render-android-tracks.mjs` with Node 24+ and FFmpeg to regenerate and check the assets.
- Run `:app:testDebugUnitTest` for simulation and timeline tests, and `:app:connectedDebugAndroidTest` on a disposable API 33 emulator for launcher, gameplay, artwork, decoding and playback checks. [Android verification setup](workflow.md#from-source-to-a-running-app)

## Album photos in a run

In an album’s photo sources, attach individual pictures or a folder. Long-press a song from that album and choose **Play Raptor Radio**. The first readable picture appears between the track row and controls before play. Each obstacle completely cleared reveals the next picture with a 140ms, at most 2dp image-only translation and an updated position. Five photos take four successful clears. Pause and resume keep the current photo, retry returns to the first, and the last photo stays visible as play continues. The picture keeps its original colors. Disabled system animations replace the picture immediately.

Selected photos follow their saved order. Folders follow document URI order within each attached source. Excluded and unavailable pictures are skipped, and images are decoded on demand. Photos are not capped at five; the progress row shows at most five numbered positions around the current photo. Foreground entry reloads the album's authorized sources, and decoding revalidates scope identity, revision and grants. Compilation albums can resolve the saved artist snapshot among tracks sharing that album ID and title.

When no photos can be displayed, the same fixed region shows the actual album name from MediaStore or embedded metadata, with a localized unknown-album label only when missing. Photo counters and progress are hidden without moving the controls. Music playback position and classified scene changes do not control photo progress. The [final UI verification record](raptor-radio-final-ui-verification.md) documents reconciliation of the original v2 checkpoint patch with beat obstacles and the approved visual design.
