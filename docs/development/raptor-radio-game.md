# Android Raptor Radio game

## Sprint story draft

As a Vibe-Player listener, I want to play an endless runner whose world follows my music so that changing songs changes the game experience.

- **AC1** Open the game from the library and choose any of the bundled tracks. The game can also use a selected library track or audio document.
- **AC2** Start, jump, pause, resume and retry with touch controls. An obstacle collision ends the run, and the best score persists in the app.
- **AC3** The on-device analyzer selects scenes from the track and detects beat times. The game reads the playback position for beat pulses and scene changes. Audio with no detected beat remains playable.
- **AC4** Playback mode follows an active library playlist and leaves its audio playing when leaving the game. Play mode pauses on collision and waits for retry. Unreadable audio is recoverable by choosing another track. The ordinary library, queue and playback controls remain usable after leaving the game.

Tasks: port the game and renderer, connect analysis and playback, add the library and soundtrack controls, and verify the feature on Android. Provisional estimate on 2026-11-22 is 12 engineering hours with working on-device analysis and a disposable emulator. Proposed Sprint 5 feature under Option B. The team can confirm the owner, reviewer and sprint assignment.

The game builds on the [Android music analysis API](raptor-music-analysis.md) in [PR #81](https://github.com/Axfff/Vibe-Player/pull/81).

## Beat-timed obstacle extension

Planned 2026-11-28 for the Android demo on [PR #82](https://github.com/Axfff/Vibe-Player/pull/82). Estimate 3 engineering hours for playback-clock integration, playable obstacle spacing and regression verification using the existing analysis API. Implementation is Codex-assisted for Shiyuan Lin. Team sprint assignment and reviewer are unconfirmed.

The course prefers detected beats: each selected beat brings a cactus to the runner. Jump a little ahead so the runner is airborne at the crossing. The first crossing comes at least 2 seconds into the attempt. Later crossings leave at least 0.80 seconds after the last crossing. If no detected beat is available within the following 1.20 seconds, a fallback crossing is scheduled 0.40 seconds after that earliest safe time. This keeps sparse and beatless tracks playable through the actual song duration; it never wraps the opening beat map. Fallback obstacles are gameplay timing, not detected musical beats, and do not change the analyzer's BPM, beat pulses or scene timing. A suspended or paused playback clock freezes the course. A seek or actual library repeat reanchors upcoming obstacles with a two-second lead-in and preserves earned progress; skipped audio cannot award checkpoints. Standalone retry replays the opening.

Decision (2026-12-10): Shiyuan explicitly accepted automatic gap-filling obstacles during the #121 review. Reason: keep the runner active when beat detection is sparse while preferring available measured beats. Action: [#120](https://github.com/Axfff/Vibe-Player/issues/120) / [#121](https://github.com/Axfff/Vibe-Player/pull/121), original implementation by Peihan with AI assistance. Verification covers detector unknown results, measured-beat preference, fallback spacing, pause/seek/retry and song-end boundaries; exact-head results belong to the PR.

To compare by ear, play Afterglow and then Meteor FM. Listen and watch where the cactus crosses the runner, pause and resume, then retry the same track. The JVM tests check center alignment and clearability on 86 and 145 BPM grids through the full speed ramp, plus full-song seeks and end boundaries.

## Play the demo

Open **Raptor Radio** from the library actions. The default is **Playback mode**: a collision leaves the song playing and starts another run after three seconds, at the current musical position. Switch the top-right menu to **Play mode** to pause on collision and wait for **Run again**. The chosen mode is remembered. Use **Pause** to stop both the run and audio, including during recovery.

Start with Afterglow, Signal Hop or Meteor FM, or enter while a library playlist is playing to follow that playlist automatically. Tap the stage or **Jump** to jump. A second tap while airborne performs one additional jump; landing replenishes both jumps. The third airborne tap has no effect.

To use a library song, long-press it and select **Play Raptor Radio**. The game also accepts an audio document through **Open local audio**. All selections analyze the entire song in bounded windows; the loading message reports processed seconds. Standalone audio repeats the entire song; a library playlist retains its own next/repeat settings. Following the library uses its existing full-song player and queue; changing songs replaces the scene, title, album and BPM together after analysis, with a short stage fade. It does not seek or prepare a second audio player. In this mode the library keeps playing during analysis and after leaving the game. The runner stops in the background and saves the best score locally. See [Issue #98](https://github.com/Axfff/Vibe-Player/issues/98) for the full-song extension and verification.

## Implementation and verification

- `RaptorRun` handles physics, collisions and scoring in 480 × 222 world coordinates. `RaptorStageView` draws the scene in those coordinates at the view's scale.
- `RaptorRadioActivity` sends each chosen URI to `RaptorTrackAnalyzer`. It gives the returned duration to `RaptorPlayback` and uses the player's position in seconds with `RaptorTimeline`. Scene changes with a steady rhythm land on the next detected beat. If there is no steady beat, the model's windows still select scenes by time.
- Audio focus loss pauses standalone playback. An attached library session observes the player's current song and playback clock without replacing its UI callbacks or queue. A standalone game yields when library playback starts.
- The Android soundtrack clips are generated from the original web synth. From the repository root, run `node demos/beat-runner/tools/render-android-tracks.mjs` with Node 24+ and FFmpeg to regenerate and check the assets.
- Run `:app:testDebugUnitTest` for simulation and timeline tests, and `:app:connectedDebugAndroidTest` on a disposable API 33 emulator for launcher, gameplay, artwork, decoding and playback checks. [Android verification setup](workflow.md#from-source-to-a-running-app)

## Album photos in a run

Tap the photo/album frame to **rename the song**, **choose song photos**, or **ask AI to recommend photos**. Renaming changes its display name within this app, including library reads and the current player's label; it does not rewrite embedded album metadata. In Playback mode audio continues through the dialog, system picker and inference. The runner resumes at the current music position after closing the editor. Play mode pauses audio while editing.

Song-specific sources override album sources. The existing source chooser supports selected files, folders and reusing already-added sources; no broad photo scan is added. Without a song-specific source, existing album photos remain the default. AI uses the existing local audio/photo models and only the chosen sources. Confirming a recommendation puts that original-color photo first and retains the rest. First-time installations still need the existing model setup; model files are not bundled in the APK.

In an album’s photo sources, attach individual pictures or a folder. Long-press a song from that album and choose **Play Raptor Radio**. The first readable picture appears between the track row and controls before play. Each obstacle completely cleared reveals the next picture with a 140ms, at most 2dp image-only translation and an updated position. Five photos take four successful clears. Pause and resume keep the current photo, retry returns to the first, and the last photo stays visible as play continues. The picture keeps its original colors. Disabled system animations replace the picture immediately.

Selected photos follow their saved order. Folders follow document URI order within each attached source. Excluded and unavailable pictures are skipped, and images are decoded on demand. Photos are not capped at five; the progress row shows at most five numbered positions around the current photo. Foreground entry reloads the album's authorized sources, and decoding revalidates scope identity, revision and grants. Compilation albums can resolve the saved artist snapshot among tracks sharing that album ID and title.

When no photos can be displayed, the same fixed region shows the actual album name from MediaStore or embedded metadata, with a localized unknown-album label only when missing. Photo counters and progress are hidden without moving the controls. Music playback position and classified scene changes do not control photo progress. The [final UI verification record](raptor-radio-final-ui-verification.md) documents reconciliation of the original v2 checkpoint patch with beat obstacles and the approved visual design.

## Optional music companion — 2026-12-03

Decision: use the user-approved round green dinosaur with pink scarf in the existing photo frame. The user requested greater visual separation after the first atlas: Drift closes its eyes and sways with teal waves; Groove raises a foot with orange music marks; Surge jumps with lavender speed lines; Neutral rests with gray-blue breathing marks. The six-pose transparent atlas also contains golden-star celebration and a seated encouraging wave. See the [approved design and asset provenance](../design/raptor-companion/README.md).

Enable **Music companion** in app Settings or the game's top-right mode menu. It defaults off. With readable photos it occupies a 96dp corner view; without photos it fills the fixed album frame and keeps a one-line real album caption. The separate **Alternate photos and companion** switch defaults off: opt-in alternation follows eight seconds of photo and four seconds of companion on the actual song clock. It never selects another photo or awards a checkpoint. Reduced motion replaces alternation with a static corner companion and disables motion/crossfades. Unreadable photos follow the same full-frame fallback; turning the feature off restores album artwork text or original photos.

At collision/score settlement, a score strictly above the previous personal best celebrates; all other attempts receive encouragement. The existing scoring and retry rules are unchanged. Results clear on a new attempt or song change. A Play-mode result animates once for 1.6 seconds even though its soundtrack pauses; explicit pause/background stops animation. Playback-mode music and the three-second recovery continue. No other player, model, network download or user-photo recoloring is introduced.

Reason: independent presentation keeps the existing photo checkpoints, editing actions and playback ownership intact. The renderer reads the full-song timeline's scene and beat pulse, with a 240ms pose transition when moving. It uses one lazily decoded 1536×1024 atlas (about 6 MiB decoded); disabled mode never decodes it. Per-frame presentation is O(1) beyond the timeline's existing binary search; photo count does not affect animation work.

Action: [Issue #100](https://github.com/Axfff/Vibe-Player/issues/100), branch `feature/raptor-companion`, based on PR #99. Owner: Shiyuan / @CroissantXinny, user-directed and Codex-assisted implementation, artwork preparation and tests. Verification: `RaptorCompanionTest`, `RaptorCompanionDeviceTest`, extended `RaptorFinalUiTest`, existing modes/playlist regressions; the PR records exact build, device and cumulative-CI evidence. No physical phone was connected during this increment.
