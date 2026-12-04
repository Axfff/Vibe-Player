# Raptor challenge integration plan

## Baseline and scope

Base: `feat/raptor-model-download` at `3c76e741cd173021fe9cceec109b624be9de0c0e` (PR #92). Develop on a separate branch and target that branch in the stacked PR. Preserve original history and review records. PR #97 is outside this work. Rhythm Blocks remains a later, separate integration.

## User-facing behavior

- Playback (default): current double jump, continuous playlist and audio; recover approximately three seconds after collision. Photo and AI actions must not interrupt the music.
- Play / Normal: current controls and double jump; collision ends the attempt. Fade and pause the song, play one failure effect, show score and retry/back.
- Play / Challenge: select HP or Score independently of difficulty. Left press starts a jump; holding changes its duration, with no second jump while airborne. Right press guards against the appropriate obstacle. HP reaches zero on collisions and ends the attempt; Score deducts on collision, clamps to zero, and continues. Display result at the end of the analyzed excerpt.
- Label the challenge as the first 30 seconds (or the actual shorter duration). Retry starts the excerpt again. A failed analysis or no usable detected beat asks for another track; do not synthesize beats for a formal challenge.

## Integration decisions

1. Use `RaptorTrackAnalyzer.analyze(uri)` as the sole production source of `beats`, `bpm`, `scenes`, and `durationSeconds`. Validate finite, in-range beats; schedule impact on a detected beat with enough lead time. Preserve deterministic obstacle types and make the required response visually distinct.
2. A single audio position drives obstacle placement, collision and completion. Pause freezes the clock; resuming continues from the same position. Do not wrap the challenge excerpt or schedule impacts beyond its end. Do not infer completion from a wall-clock timer.
3. Keep existing normal/playback rules isolated from challenge rules. Record each obstacle exactly once, including on slow frames; scoring and HP are independent of rendering. Reset all input windows and state on retry, track change, and exit.
4. Play-mode failure owns one cancellable fade/effect sequence. Mute applies to both sources, including a mute change during playback. Retry, track switch, mode switch, interruption and destruction cancel callbacks and release effect resources. Playback mode must not use the failure sequence.
5. Show score, HP when applicable, completion/failure and retry/back. Define behavior for tracks shorter than 30 seconds and insufficient usable beats. Preserve accessible controls and both resource locales.

## Acceptance and evidence

- Unit tests: beat validation and limits, stable obstacle mapping, score floor, HP exhaustion, one collision per obstacle, jump/guard matching, no double jump, delayed frames, pause/resume and excerpt completion.
- Android/device tests: normal double jump; challenge short/long left jump and right guard; both rules; failure fade and one sound, mute and cancellation on retry/switch/exit; background/interruption and pause/resume synchronization. Record device/API, audio observations and tested SHA.
- Regression: default playback advances through a playlist with three-second recovery, while photos and AI operations do not interrupt audio; verify analyzer failure and beatless input handling.
- Build/test APK and cumulative coverage according to repository workflow; retain CI and real human review on the actual PR SHA. Do not claim device, audio, CI or peer-review results that were not observed.

## Ownership and remaining decisions

Peihan: challenge mechanics, obstacles, HP/Score, settlement and direct tests. Integration team: baseline, analysis interface, mode entry, shared failure sound, photo and continuous-play regressions. Review owner and pre-implementation estimate: not recorded; do not invent them. The existing prototype defaults to one runner HP and a 100-point collision penalty; confirm tuning through playtesting without changing these acceptance semantics.
