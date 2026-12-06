# Mobile Discovery / refreshed UI / Raptor integration — 2026-12-06

Scope: extend [#115](https://github.com/Axfff/Vibe-Player/issues/115) and [#116](https://github.com/Axfff/Vibe-Player/pull/116) with mobile Discovery [#97](https://github.com/Axfff/Vibe-Player/pull/97). Merge `978e910ad35d20859958dbed2d1880ca41bf0aa7` preserves both parents: prior integration `33d1ac77` and Discovery `97f99a3d0adeb87062fcb9889134acc13d1c7aea`. The [earlier UI/Raptor record](ui-raptor-integration.md) remains historical; its passing CI does not certify this expanded candidate. #116 owns the latest full-head CI and technical Review.

## Implemented

- Retain #97's compact phone form, optional photo, collapsed advanced choices, fixed confirmation/search controls, explicit-query priority, standalone catalog and persistent collection.
- Resolve the shared photo dialogs around #116's song targets, five-photo selection, featured first photo and automatic model preparation. Keep localized errors, exact model hashes, download cancellation/retry and metered-network consent. File import errors retain their specific file-access/storage advice.
- Decision: Discovery photo-only setup prepares only the photo model; song-to-photo recommendation still prepares all three. Reason: importing the old setup dialog wholesale would lose automatic preparation, while preparing every model would add unnecessary audio downloads. Owner: Shiyuan LIN directed the integration; Codex implemented it under #115. A new regression uses the real verified photo model and rejects any audio download.
- Add `DiscoveryRefreshedPlayerTest`: actual library shortcut touch, 360×640dp constrained activity viewport, query/save, return to Now Playing and Raptor, same Android player/song, bounded no-rewind and observed forward progress, retained companion/default playback mode. Its controlled HTTP fixture is not live-catalog evidence.
- Preserve both prior production fixes: rename refresh in `MainActivity` and saved-history fallback in `MediaPlayerHolder`. Both files and the cover implementation are byte-unchanged from `33d1ac77`. Cumulative scope expands to **134 production files**, with the same 80% per-module gate and no exclusions.

## Verified locally

Pinned JDK 17 / Gradle 8.0 / AGP 8.0.2 / SDK 33. `:app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest` passed: **193 JVM tests**, zero failures/errors/skips. Integration/coverage contracts: **13 + 18** passed. Source scope regenerated and checked after the final production correction.

Two owned API 33 x86_64 emulators were used; no physical phone was connected. The initial 23-method focused run passed 21 methods, including cross-feature navigation, Discovery recovery/layout, five-photo progression and fresh automatic model download/cancel/retry/real ONNX recommendation. Two failures were corrected: file-import fallback advice had become generic; the new photo-only test read an external fixture path instead of the established app-private fixture. Both corrected methods passed after rebuilding. The next fresh-model attempt exceeded its five-minute preparation deadline while model downloads were still progressing; this is a failed attempt, not a pass. Functional tests are rerun with the established verified model fixtures, while full CI retains `freshModels=true`. Final results and any subsequent failure are retained on #116; earlier failures are not relabeled passes.

The new delivery successfully installed over the preceding UI/Raptor APK using the existing debug certificate. Existing private marker files and the enabled companion preference survived. Normal library → Discovery navigation, a live `piano` query (8 Apple catalog results), save, force-stop/reopen and restored collection were exercised. Normal return to the library, Raptor playback with the actual fixture title/album and return to Now Playing were captured. Display was also changed to an actual **360×640dp** screen: bottom confirmation/search remained visible; 360×800dp was restored afterward. Playback was paused through its control when finished. This checks player state and visible behavior, not human audible quality.

Delivery: `output/discovery-ui-raptor-integration-20261206/VibePlayer-Discovery-UI-Raptor-debug.apk`, SHA-256 `00dcc4ed8c11db7d9aab651f66af2d1bac1155ce9779b97f615cf16d1ab3e535`. All **1075 non-signature entries** match the tested APK (`55da96cbf474baa12596b7560c527f98f2f7064aa8d24ac5f5da69545c9b559a`). Local logs: workspace `verification/discovery-ui-integration-20261206/`.

Unedited runtime captures from normal entry on the upgraded installation:

- [Discovery form](evidence/discovery-ui-raptor-integration-2026-12-06/discovery-normal-entry.png)
- [Live catalog results](evidence/discovery-ui-raptor-integration-2026-12-06/discovery-live-results.png)
- [Actual 360×640dp screen](evidence/discovery-ui-raptor-integration-2026-12-06/discovery-small-screen.png)
- [Raptor / companion with fixture metadata](evidence/discovery-ui-raptor-integration-2026-12-06/raptor-real-track.png)
- [Refreshed player after returning](evidence/discovery-ui-raptor-integration-2026-12-06/player-after-discovery.png)

Additional captures from the combined device regression (test photos retain their [original attribution](../../project/app/src/androidTest/assets/raptor-photo-attribution.md)):

- [Original-color photo 5/5 and corner companion](evidence/discovery-ui-raptor-integration-2026-12-06/companion-photos-5-of-5.png)
- [Real ONNX recommendations with playback continuing](evidence/discovery-ui-raptor-integration-2026-12-06/ai-recommendations.png)

The full local suite completed **240 methods: 234 passed, 5 optional external model/reference skips, 1 failure**. The sole failure was the album-photo test's inherited Chinese button literals after #97's English-default UI. It now resolves the actual language resources, still checking the target-specific consent, five original-color photos, source removal/recovery and retry. After rebuilding, **both `PhotoAuthorizedFlowTest` methods passed**, including real DocumentsUI grant/crop revocation. No production behavior, fixture threshold or assertion was removed. The earlier full run remains recorded as failed; current-head cloud CI must execute all 240 methods again.

Next: complete current-head full CI; record the new technical Review on #116; use the existing non-author approval gate before any merge. Original source authorship/reviews and the earlier accent/TalkBack/RTL limitations remain preserved. Codex assisted conflict resolution, tests, execution and technical review; no teammate approval is implied.

Execution history: the first expanded CI run [47663925687](https://github.com/Axfff/Vibe-Player/actions/runs/47663925687) rejected stale source-commit attribution in the coverage inventory before running Android tests. Regeneration after completing the history-preserving merge includes #97's newly reachable original commits. Production file membership, source bytes and coverage thresholds are unchanged; the current candidate must pass a new full run.
