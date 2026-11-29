# Raptor Radio final UI — local verification, 2026-11-29

## Scope

Implement the two approved November 29 designs on the existing Android runner. The user's current approval supersedes the older HANDOFF.txt waiting-for-selection status. Related work: [PR #81](https://github.com/Axfff/Vibe-Player/pull/81), [PR #82](https://github.com/Axfff/Vibe-Player/pull/82).

Implementation assistance: Codex, directed by the user. No teammate approval is claimed. A new estimate was not recorded before this continuation; do not backdate one.

## Implemented

- Independent branch `feat/raptor-radio-final-ui`, starting from the clean beat-obstacle worktree at `f0eb3c42c6a33d987ae540fbc7f365dd91c2240c`. That worktree remains untouched. Integrated current analysis branch `7bef4fe8a94fc4ed8d593915a4f3537e7ec38cff` with merge `622027b5`. Main was `fcd113351a306915087aa3550cad68b7663ac57a`; PR #82 was still `8d474dc11278a30349a7b922b1b41f64c0dd108c`.
- Four dark radio scenes: cyan waves/low hills, apricot beat columns/sunset, lilac slashes/sharp mountains, gray-blue lines/flat horizon. Scene selection still comes from the existing analyzer timeline. Original 480×222 physics, ground 177 and collision inequalities remain intact.
- Pixel wordmark, compact score/scene and song/BPM rows, fixed album region, Pause/Mute/Jump ordering and expandable soundtrack selector. At 360dp width: stage 328×152dp, photo 328×136dp, controls 79/79/158×64dp with 6dp gaps. On short/narrow screens the enclosing page scrolls; controls do not reorder.
- Each safely passed obstacle is a photo checkpoint. Five readable photos start at 1/5, reach 5/5 after four crossings, then retain the last image. Retry resets; paused and failed runs cannot advance. Playback loop time does not independently advance photos.
- Only image translation animates, 140ms and at most 2dp. Animation scale zero uses immediate replacement. Photos never receive a scene tint. Album-name art replaces absent/unreadable photos, retaining identical geometry and hiding counter/progress. Names come from MediaStore or MediaMetadataRetriever, with the localized unknown-album fallback.
- Album photo reads use only the selected album's existing PhotoScopeRepository sources and grants; no broad image-library scan. Up to five decodable images are retained. The generated APK does not include acceptance photographs (they are test-APK assets).

## Verification

Production/test source commit: `234eeeaf7bb2f9f6391438a33ada4ed6b0657547`. Later evidence/scope-only commits do not change the APK source.

Environment: Windows, JDK 17.0.20.1, Gradle 8.0, AGP 8.0.2, Kotlin 1.8.21, compile SDK 33 / Build Tools 30.0.3. Used the pre-existing offline dependency cache (including ONNX AAR) and local init script. The init script changes only the debug application ID to `com.iven.musicplayergo.raptor.finalui.debug`, allowing side-by-side installation; the ordinary debug ID had a signing conflict. Existing installation/data were not deleted.

Executed `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest`. All 157 JVM tests passed. API 33 x86_64 emulator, 720×1600 px at density 320 (360×800dp): all 18 focused Raptor instrumentation tests passed. The device was started without audio output, so playback state and clock were tested but sound was not audited by ear.

Acceptance uses normal song-menu launch and the existing photo-source dialog plus Android DocumentsUI consent. It observes all counter values in order (1/5 through 5/5), collision, retry, pause, frame stability, actual geometry, and removal of photo sources. The no-photo fixture's actual MediaStore album is `A`, distinct from its `VibeRegression_…` song title; that `A` is the runtime fallback screenshot, not a hard-coded app label. Separate tests check all theme/photo color combinations, unknown metadata, final-image clamping and animator-scale zero. Existing tests cover real bundled analysis (86/113/145 BPM), song changes, music loops, physics, audio focus, unavailable audio and library launch. Manual 320×720dp check confirms Jump stays rightmost and largest; soundtrack selection can require scrolling at that height.

Evidence is in the sibling `output/raptor-radio-final-ui-20261129/` delivery directory, with build/device logs in `verification/raptor-ui-build/`. Screenshots are captured from the emulator with UiAutomation/ADB, not design images. Early acceptance failures were test synchronization and stale fixture album identity; the final test derives album identity from MediaStore. Earlier failed logs are retained.

Coverage inventory was regenerated without exclusions. Full cumulative coverage/whole-repository CI was not run for this local UI delivery; focused passing tests are not a claim of passing the cumulative 80% gate.

## Outstanding integration limitation

The requested v2 `Raptor-Photo-Checkpoints.patch` was absent from the available worktrees/downloads. Initial attempts to read its Library page timed out; on November 30 a longer browser timeout opened the page and revealed a signed-out ChatGPT session, so the file remained unavailable. Therefore this branch implements the requested photo behavior against the available album-scope APIs; it is **not a verified recovery or merge of that v2 patch**, and equivalence with its additional behavior/tests is unverified. Retain this limitation until that exact artifact is available for a diff and integration check. No other worktree's photo implementation was overwritten.

Technical review: Pass for the implemented/tested local scope; v2 patch reconciliation remains unverified.
Tests: Passed (157 JVM, 18 focused device).
CI: Not run.
Ready for peer review: No — exact v2 patch reconciliation and current-branch CI remain.

## Decision

Use one stable album region and animate the ImageView alone, because photo/metadata availability must not move the jump control. Owner: user-directed, Codex-assisted implementation. Action: this source commit, related PR #82. Verification: RaptorFinalUiTest and RaptorMotionTest. The independent branch preserves the beat course and the latest analysis fixes rather than assuming the historical PR base is current.

## November 30 continuation

- The user's connected physical device identifies as model `25102RKBEC`, Android 17 / API 37, 1200×2608 at density 480. Both the delivered APK and its test APK installed successfully under the isolated preview package. Audio access was granted through the system prompt. Launch attempts did not keep the app in the foreground; the user then explicitly selected **checks that do not operate the phone**. No subsequent phone interaction was performed. Physical-device gameplay, screenshots and audible playback remain **Not run**; installation is not reported as runtime acceptance.
- Desktop APK inspection confirmed the original SHA-256 `FEB45326EFE156201A3279606F0CA70BC989AC223F52DF651BDF15D259F7C855`, min SDK 21, target SDK 33 and packaged `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` native libraries. This is not a claim that API 37 behavior has passed.
- Strengthened `RaptorFinalUiTest`: compare actual screen rectangles for the stage, photo frame and all three controls before/after photo progression and metadata fallback. The previous child-relative Jump `top` assertion could miss movement of its whole parent row. Also cover blank/whitespace/MediaStore-unknown album names and retain a real album name across all four themes without counter/progress.
- The first rerun exposed a test-only fixed-360dp assumption on the emulator's default 411dp width. Replaced it with responsive width/aspect assertions, 136dp photo height, 64dp controls and 6dp gaps. Retained the failed log at `verification/raptor-ui-build/stability-device.log`.
- Rebuilt the test APK successfully. Test source: `9078dc66503d0a67969d6902b089a210bc15fa1e`. Both acceptance methods passed on the disposable API 33 emulator at **360×800dp** and again at **320×720dp** (four successful test executions). Each normal-entry run traversed 1/5, 2/5, 3/5, 4/5, 5/5, pause, collision, retry and no-photo metadata fallback. Restored the emulator's original size/density after the runs. Production source/APK are unchanged, so the earlier 157 JVM and 18 focused instrumentation results remain applicable; these additional executions are not 4 new distinct tests.
- New actual emulator captures and logs: `output/raptor-radio-final-ui-20261129/stability-20261130/{360dp,320dp}/`. Inspected the 360dp 5/5 and 320dp no-photo images; Jump is visible, rightmost and largest. The no-photo album `A` is still actual fixture metadata. No design image is used as execution evidence.

Next: reconcile the exact v2 patch when accessible; finish phone runtime acceptance when the user makes the device available; run current-branch CI before formal peer review.
