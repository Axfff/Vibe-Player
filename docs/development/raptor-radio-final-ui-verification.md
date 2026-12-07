# Raptor Radio final UI — local verification, 2026-11-29–30

The final November 30 playback/photo-actions delivery at the end of this record supersedes earlier phone-access limitations and APK hashes. Earlier results and failed attempts remain historical evidence.

## Scope

Implement the two approved November 29 designs on the existing Android runner. The user's current approval supersedes the older HANDOFF.txt waiting-for-selection status. Related work: [PR #81](https://github.com/Axfff/Vibe-Player/pull/81), [PR #82](https://github.com/Axfff/Vibe-Player/pull/82).

Implementation assistance: Codex, directed by the user. No teammate approval is claimed. A new estimate was not recorded before this continuation; do not backdate one.

## Implemented

- Independent branch `feat/raptor-radio-final-ui`, starting from the clean beat-obstacle worktree at `f0eb3c42c6a33d987ae540fbc7f365dd91c2240c`. That worktree remains untouched. Integrated current analysis branch `7bef4fe8a94fc4ed8d593915a4f3537e7ec38cff` with merge `622027b5`. Main was `fcd113351a306915087aa3550cad68b7663ac57a`; PR #82 was still `8d474dc11278a30349a7b922b1b41f64c0dd108c`.
- Four dark radio scenes: cyan waves/low hills, apricot beat columns/sunset, lilac slashes/sharp mountains, gray-blue lines/flat horizon. Scene selection still comes from the existing analyzer timeline. Original 480×222 physics, ground 177 and collision inequalities remain intact.
- Pixel wordmark, compact score/scene and song/BPM rows, fixed album region, Pause/Mute/Jump ordering and expandable soundtrack selector. At 360dp width: stage 328×152dp, photo 328×136dp, controls 79/79/158×64dp with 6dp gaps. On short/narrow screens the enclosing page scrolls; controls do not reorder.
- Each safely passed obstacle is a photo checkpoint. Five readable photos start at 1/5, reach 5/5 after four crossings, then retain the last image. Retry resets; paused and failed runs cannot advance. Playback loop time does not independently advance photos.
- Only image translation animates, 140ms and at most 2dp. Animation scale zero uses immediate replacement. Photos never receive a scene tint. Album-name art replaces absent/unreadable photos, retaining identical geometry and hiding counter/progress. Names come from MediaStore or MediaMetadataRetriever, with the localized unknown-album fallback.
- Album photo reads use only the selected album's existing PhotoScopeRepository sources and grants; no broad image-library scan. After v2 reconciliation, references retain the original ordering and images are decoded on demand, without capping the album at five. The progress row displays at most five numbered positions. The generated APK does not include acceptance photographs (they are test-APK assets).

## Verification

Historical November 29 production/test source commit: `234eeeaf7bb2f9f6391438a33ada4ed6b0657547`. The integrated November 30 source and delivery supersede that APK as described below.

Environment: Windows, JDK 17.0.20.1, Gradle 8.0, AGP 8.0.2, Kotlin 1.8.21, compile SDK 33 / Build Tools 30.0.3. Used the pre-existing offline dependency cache (including ONNX AAR) and local init script. The init script changes only the debug application ID to `com.iven.musicplayergo.raptor.finalui.debug`, allowing side-by-side installation; the ordinary debug ID had a signing conflict. Existing installation/data were not deleted.

Executed `:app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest`. All 157 JVM tests passed. API 33 x86_64 emulator, 720×1600 px at density 320 (360×800dp): all 18 focused Raptor instrumentation tests passed. The device was started without audio output, so playback state and clock were tested but sound was not audited by ear.

Acceptance uses normal song-menu launch and the existing photo-source dialog plus Android DocumentsUI consent. It observes all counter values in order (1/5 through 5/5), collision, retry, pause, frame stability, actual geometry, and removal of photo sources. The no-photo fixture's actual MediaStore album is `A`, distinct from its `VibeRegression_…` song title; that `A` is the runtime fallback screenshot, not a hard-coded app label. Separate tests check all theme/photo color combinations, unknown metadata, final-image clamping and animator-scale zero. Existing tests cover real bundled analysis (86/113/145 BPM), song changes, music loops, physics, audio focus, unavailable audio and library launch. Manual 320×720dp check confirms Jump stays rightmost and largest; soundtrack selection can require scrolling at that height.

Evidence is in the sibling `output/raptor-radio-final-ui-20261129/` delivery directory, with build/device logs in `verification/raptor-ui-build/`. Screenshots are captured from the emulator with UiAutomation/ADB, not design images. Early acceptance failures were test synchronization and stale fixture album identity; the final test derives album identity from MediaStore. Earlier failed logs are retained.

Coverage inventory was regenerated without exclusions. Full cumulative coverage/whole-repository CI was not run for this local UI delivery; focused passing tests are not a claim of passing the cumulative 80% gate.

## v2 patch reconciliation — resolved November 30

Initial in-app-browser attempts timed out or reached a signed-out session. The user's exact Library link was subsequently opened in the existing signed-in Chrome profile and downloaded successfully. No authentication credentials or permissions were changed. The original file is retained in the November 30 delivery as `Raptor-Photo-Checkpoints-v2-original.patch`, SHA-256 `393C01FA62BFF6EC9C4AEB6FC71712C5897B8B1F1A105B6439212B4D9C5B10C5`.

The four patch commits (`ed31c7cd`, `68761d02`, `37b8961f`, `ec7bc99a`) were applied with `git am` to a separate detached reference worktree at the stated `8d474dc11278a30349a7b922b1b41f64c0dd108c` base. The replayed tip `c0c8dfdf` was merged into the UI branch. A dry application to the UI branch correctly reported add/add and context conflicts; no blind application or rewrite of the beat worktree occurred.

Reconciliation decisions:

| v2 behavior | Integrated result |
| --- | --- |
| Ordered album references and on-demand decoding | Retained in `RaptorAlbumPhotos`; sources follow saved scope order, directories sort by URI, duplicates/exclusions are respected. |
| Compilation album artist snapshot resolution | Retained; only tracks with the same album ID and title may resolve the bound identity. |
| Scope/grant validation and foreground reload | Retained; the v2 controller is adapted as `RaptorPhotoSession`, clearing stale images when the activity stops and reloading the earned position on return. |
| Successful-obstacle counting | Keep the beat-aware `clearedCheckpoints` implementation; port the original four-crossing and long-run unit assertions to that field. Collision geometry is unchanged. |
| Original photo widget/layout and tilt | Superseded by the approved fixed region and image-only 140ms/2dp translation. The frame, counter, stage and buttons stay stationary. |
| Hide the whole panel without photos | Updated to the user's current requirement: real album-name art in the same region, counter/progress invisible. Missing and wholly undecodable sources are both tested. |
| Original five-color gameplay test | Retained and adapted to the final view, current MediaStore identity and beat-aware jump timing. Adds foreground source removal/restoration; its old hidden-panel assertion now checks the visible album fallback. |

The November 30 integrated build passes **158 JVM tests and 19 focused API 33 instrumentation tests**, including the recovered v2 test. The final-UI pair also passes at 320×720dp. Production coverage inventory now contains **106 files**, including the session controller, without exclusions. Whole-repository CI and cumulative measured coverage were not run for this local delivery.

Integrated source/merge commit: `60002adb727ddfbd5be2f1058d1ab2b6acc8e42c`. APK SHA-256: `44958806443AA81C0EE8AE57FB24A4580A8BCECF52B2E58FE69EF41DCA9F1B42`. Delivery directory: `output/raptor-radio-final-ui-20261130/`. The final screenshot capture test waits for rendered frames before capture; the pair passes again at 360×800dp. The 19-test run, narrow pair and final capture pair are logged separately rather than presented as 23 distinct tests. Actual captures show a running game with a full-color photo, the fifth photo, retry, real album metadata with no source or wholly corrupt photos, and the 320dp layout.

The final capture follow-up exposed a test-navigation defect after repeated fixtures left many empty directories: DocumentsUI exposed the target folder's off-screen bounds underneath its pinned consent button. The helper now scrolls the folder fully into view, filters to DocumentsUI, and verifies both the opened-folder header and the exact folder in the consent title before granting access. No Pictures-root grant was accepted in the failed attempt. The failed navigation logs are retained as `narrow-*-initial-failure.log`; the corrected final pair passes at both 320dp and 360dp. This test-only follow-up does not change the APK.

Technical review: Pass for the implemented/tested local scope; v2 reconciliation completed.
Tests: Passed (158 JVM, 19 focused device; additional narrow-screen acceptance).
CI: Not run.
Ready for peer review: No — current-branch CI remains unexecuted.

## Decision

Use one stable album region and animate the ImageView alone, because photo/metadata availability must not move the jump control. Owner: user-directed, Codex-assisted implementation. Action: this source commit, related PR #82. Verification: RaptorFinalUiTest and RaptorMotionTest. The independent branch preserves the beat course and the latest analysis fixes rather than assuming the historical PR base is current.

## November 30 continuation

- The user's connected physical device identifies as model `25102RKBEC`, Android 17 / API 37, 1200×2608 at density 480. Both the delivered APK and its test APK installed successfully under the isolated preview package. Audio access was granted through the system prompt. Launch attempts did not keep the app in the foreground; the user then explicitly selected **checks that do not operate the phone**. No subsequent phone interaction was performed. Physical-device gameplay, screenshots and audible playback remain **Not run**; installation is not reported as runtime acceptance.
- Desktop APK inspection confirmed the original SHA-256 `FEB45326EFE156201A3279606F0CA70BC989AC223F52DF651BDF15D259F7C855`, min SDK 21, target SDK 33 and packaged `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64` native libraries. This is not a claim that API 37 behavior has passed.
- Strengthened `RaptorFinalUiTest`: compare actual screen rectangles for the stage, photo frame and all three controls before/after photo progression and metadata fallback. The previous child-relative Jump `top` assertion could miss movement of its whole parent row. Also cover blank/whitespace/MediaStore-unknown album names and retain a real album name across all four themes without counter/progress.
- The first rerun exposed a test-only fixed-360dp assumption on the emulator's default 411dp width. Replaced it with responsive width/aspect assertions, 136dp photo height, 64dp controls and 6dp gaps. Retained the failed log at `verification/raptor-ui-build/stability-device.log`.
- Rebuilt the test APK successfully. Test source: `9078dc66503d0a67969d6902b089a210bc15fa1e`. Both acceptance methods passed on the disposable API 33 emulator at **360×800dp** and again at **320×720dp** (four successful test executions). Each normal-entry run traversed 1/5, 2/5, 3/5, 4/5, 5/5, pause, collision, retry and no-photo metadata fallback. Restored the emulator's original size/density after the runs. Production source/APK are unchanged, so the earlier 157 JVM and 18 focused instrumentation results remain applicable; these additional executions are not 4 new distinct tests.
- New actual emulator captures and logs: `output/raptor-radio-final-ui-20261129/stability-20261130/{360dp,320dp}/`. Inspected the 360dp 5/5 and 320dp no-photo images; Jump is visible, rightmost and largest. The no-photo album `A` is still actual fixture metadata. No design image is used as execution evidence.

The counts above describe the earlier pre-reconciliation APK. The v2 reconciliation section supersedes them for the new November 30 build. The phone still has the earlier installed preview: the new build has only been installed and tested on the emulator, since the user has not yet made the phone foreground available again.

Next: finish phone runtime acceptance when the user makes the device available; run current-branch CI before formal peer review.

## November 30 playback modes and song-photo actions

Scope: the user subsequently authorized physical-device testing and requested default Playback mode, a separate Play mode, airborne repeat jumps, continuous playlist transitions, and photo-frame actions using the existing recommendation workflow. The older no-phone-interaction instruction was explicitly superseded. Related implementation remains PR #82, with analysis from PR #81; no remote PR or main branch was modified.

Implemented:

- Playback mode keeps audio running on collision and resumes the runner after three seconds at the current musical position. Play mode pauses audio and waits for retry. Pause and mode changes cancel recovery. The default is Playback; subsequent choices persist.
- Two airborne jumps, replenished on landing. Original collision geometry remains unchanged. Following the library observes its prepared player without replacing its queue or callbacks; natural completion and manual/rapid skips update the runner atomically after analysis, with a 180ms stage fade. Leaving an attached Playback session keeps library audio playing.
- The photo frame opens song rename, source selection and AI recommendation. Rename changes the app's display name, updates library reads/current playback metadata, and leaves embedded album tags intact. Song-specific source scopes override album sources; otherwise existing album photos remain available. A recommendation moves the chosen original image to the front, retains other photos and rejects stale callbacks. Playback audio continues through dialogs, the real system picker and model inference.
- Foreground running/recovery/editing keeps the screen awake; it does not alter the phone's lock settings. Test fixtures create and delete only their own media and restore the individual preferences they change. The reset-based regression fixture is guarded to run only on an emulator.

Decision: select two jumps to keep airborne timing predictable; use the existing player for a running playlist to avoid audio gaps; store song photos separately to avoid changing other songs' album bindings. Owner: user-directed, Codex-assisted implementation. Action: this independent branch, related PR #82. Verification: `RaptorModesTest`, `RaptorPlaylistDeviceTest`, `RaptorPhotoActionsDeviceTest` and the retained final-UI/checkpoint tests.

Device compatibility: the original ONNX Runtime 1.20.0 preview repeatedly triggered an Android 17 native-page compatibility dialog. The optional `-PmodernOnnxPreview=true` build uses ONNX Runtime 1.22.0 (AAR manifest min SDK 24) and compressed JNI libraries; inspected arm64 ELF LOAD alignment is 16KB. The default build retains API 21 / ONNX 1.20.0. No AGP/Gradle/SDK upgrade or warning suppression was used. The delivered modern preview runs on the connected API 37 phone, whose actual page size is 4096 bytes; this is not a 16KB-hardware test. References: [Android page-size guidance](https://developer.android.com/guide/practices/page-sizes), [ONNX Runtime compatibility report](https://github.com/microsoft/onnxruntime/issues/25859).

The APK does not bundle recommendation models. For actual phone inference, the existing evaluated audio and photo ONNX files were staged into this isolated app's external test directory and imported through `PhotoModelStore` checksum validation. The verified models remain installed for the user's experience. A fresh installation on another device still needs the existing model setup. No photos or audio were sent to a network AI service.

Delivery directory: `output/raptor-radio-playback-20261130/`. Package: `com.iven.musicplayergo.raptor.finalui.debug`. APK SHA-256: `60FEFABFA576E2C6368D8A1CBADD59AAC1B10FB67AE17ABFB33C50E40B7F5E71`. Local toolchain/cache is as recorded above. Both modern-preview and default builds, including all **160 JVM tests**, passed. Build logs: `verification/raptor-ui-build/photo-actions-modern-build-v4.log` and `photo-actions-default-build.log`.

Physical acceptance uses the normal MainActivity → Raptor Radio entry on the authorized API 37 phone. Its runtime captures are actual UiAutomation screenshots. The no-photo label is the real ID3 TALB of an owned test MP3, different from its song title. Music continuity assertions check the actual MediaPlayer playing flag and advancing position; audible quality was not independently audited by ear.

Final production source: `7f6c2a95bbaedbbe3ebbb03eafbb154966f9e3cb` (photo actions `422bfade`, modes/playlist `3fababbe`). Final test-only synchronization follow-up: `dc5d6dd6`. The installed phone base.apk SHA-256 was read through ADB and exactly matches the delivery APK above. The beat worktree remains clean at `f0eb3c42c6a33d987ae540fbc7f365dd91c2240c`.

| Check | Observed result and evidence |
| --- | --- |
| Physical playback/play modes | Both `RaptorModesTest` methods pass in `verification/raptor-phone/phone-final-v4.log`: actual audio clock advances during collision, recovery is approximately three seconds, Play mode stops, retry resets, pause/mode changes cancel recovery. MIUI's one-time test-helper launch confirmation was accepted; no persistent security setting was changed. |
| Physical playlist and rename | `RaptorPlaylistDeviceTest` passes in the same log: two jumps and rejected third tap; airborne A→B, recovery B→C, rapid C→B→A, natural A→B; same Jump rectangle; actual album metadata; rename updates game/player/library without seeking; library keeps playing after leaving. |
| Physical five photos and real AI | `photo-actions-phone-v5.log`: one complete passing test, 19.214s. Real DocumentsUI folder consent, all five counter values, collision/retry, active audio during rename/picker/inference, verified local ONNX inference and confirmed first-photo selection. Screenshots: `phone-photos-running.png`, `phone-photos-1-of-5.png`, `phone-photos-5-of-5.png`, `phone-photos-retry.png`, `phone-ai-recommendations.png`. |
| API 33 Raptor regression | The 360dp cold-start batch passes 21 of 22 tests; its one fixed-delay MediaPlayer sampling assertion is superseded by the complete passing `photo-actions-emulator-final-v6.log` (21.313s). All **22 distinct Raptor methods** have final passing evidence. This is not described as one clean 22-test batch. |
| Existing album-source and playlist regressions | Both `PhotoAuthorizedFlowTest` methods and all 12 `PlaylistRecoveryRegressionTest` methods pass in `related-emulator-final.log`. The extra photo-actions method in that 15-test batch initially fails at the same clock sample; the v6 rerun resolves it. **36 distinct emulator methods** have passing final evidence across these runs. |
| Small screen and themes | Both `RaptorFinalUiTest` methods pass at 360×800dp in the cold batch and at 320×720dp in `narrow-final-320dp.log`. Actual image/frame/stage/control rectangles stay stable through 1/5→5/5, retry, absent and corrupt photos. Four themes retain photo colors; missing album metadata uses Unknown Album. The emulator's original 1080×2400 / density 420 settings were restored. |
| Inventory | `scope-final.log`: 108 production files, no new exclusions (83 Android, 12 backend, 9 runner, 4 web). This validates inventory, not measured coverage. |

Retained failures and fixes: the phone's DocumentsUI places the folder name in its message rather than title, and animates the consent button. The test now validates the exact owned folder anywhere in the consent dialog, waits for idle and uses the visible button's accessibility click. A missed coordinate tap in the v4 combined phone run is retained; v5 passes the entire photo flow. Long-lived emulator runs accumulated empty owned photo directories and produced inconsistent audio position samples. Only empty test directories were removed, the emulator was cold-booted without `-no-audio`, and modes/UI were rerun. The photo-actions harness now observes an advancing clock within a bounded two-second window while asserting `isPlaying` on every sample, rather than assuming one sample after exactly 500ms is fresh. No product assertion or audio behavior was removed. Initial batch/focused failures remain in the delivery logs.

Technical review: Pass for local implemented scope; source identity, grant/revision validation, lifecycle/audio ownership, rename metadata isolation and original collision bounds reviewed.
Tests: Passed for 160 JVM methods, 36 distinct focused emulator methods (with documented reruns), four physical acceptance methods and the additional 320dp pair.
CI: Not run; whole-repository CI and the cumulative measured 80% gate remain unexecuted.
Ready for peer review: No — current-branch CI remains unexecuted.

Next: run current-branch CI before formal peer review. No further phone action is needed for this local delivery.
