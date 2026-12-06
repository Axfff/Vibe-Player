# Refreshed library / Raptor integration — 2026-12-06

Scope: [Issue #115](https://github.com/Axfff/Vibe-Player/issues/115), [candidate PR #116](https://github.com/Axfff/Vibe-Player/pull/116). The PR owns the final SHA, current CI results, technical Review and merge disposition.

## Candidate and resolution

History-preserving merges combine main `636e8478cd867f444f0b208d5bc1fd8df623e7cc` (including #61 cover fixes), UI #102–#109/#111 at `5b63ba4185715306e83e750e126ecb96c820a0d5`, wording #110 at `fa9d4a8e146a1dc926dd34c8d2b02d4478157ee1`, and Raptor/companion ancestry through #101 at `6f691b292bd70bd84ef84eb946be8f63ceb30ca7`. Original authorship and Review history remain intact. Challenge #112/#114 and playlist-navigation #70 are outside scope.

Decision: put Raptor second in the new horizontal shortcut row, retaining a fully visible 48dp target at 360dp width. Preserve the new compact chrome and remove the obsolete wrapping routine. Reason: choosing either conflicting file wholesale would lose the game entrance or the new layout. Owner: Shiyuan LIN / @CroissantXinny directed integration; Codex implemented it. Verification: the new cross-feature test checks the actual visible rectangle and injects a real touch at its center before checking the actual player. The untouched Raptor layout/preferences/physics remain those of #101. Regenerate the complete 125-file cumulative scope, including current cover fixes and UI changes; no exclusions or threshold changes.

## Local verification

Windows, JDK 17.0.20.1, Gradle 8.0, AGP 8.0.2, SDK 33. An untracked init script supplies only the existing pinned ONNX 1.20.0 dependency from the local Maven cache. Disposable `UiRaptor_Integration_API_33`, Android 13 / API 33 x86_64, 1080x2400 at 480dpi (360x800dp). App: `com.iven.musicplayergo.debug`.

Production tree: integration merge `24955753c0976c60a3cb1a11fbd01002d7a156b7`; new cross-feature test at `20385c66f4d4b095387d0698934120a59e200e39` plus the adjacent capture-settling correction committed with this record. That correction was rebuilt and the test rerun successfully; screenshots below come from its final run.

| Executed check | Result |
| --- | --- |
| `:app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest` | Debug/test APKs built; 184 JVM tests passed, no failures/errors/skips. |
| Integration and coverage contracts | 13 + 13 passed; 125-file scope validates; exact full-SHA clean-head guard passes against main. |
| Device package `com.iven.musicplayergo.ui` | All 49 passed: chrome, rows, title defaults, player layout, exit behavior, selection, contrast and secondary-screen accessibility. |
| `RaptorRefreshedPlayerTest` | Passed: Now Playing Next, fully visible Raptor shortcut touched on screen, same track and advancing actual player position, persisted companion/default playback mode, rightmost Jump and return to Now Playing. |
| Seven focused Raptor test classes | All 11 methods passed: companion (3), final UI (2), modes (2), playlist (1), full-song (1), motion (1), photo actions (1). |

The **61 distinct device methods** above cover 1/5→5/5 photo checkpoints, final-photo retention, retry, unreadable/no-photo real-album fallback, original colors across scenes, stable geometry, companion corner/alternation/result poses, pause/reduced-motion lifecycle, natural playlist completion/rapid skips and later-song timing. Photo-action acceptance performs real ONNX recommendation using the three hash-verified staged model fixtures; this local run does not claim a fresh network download. CI retains the `freshModels=true` acceptance path.

No physical phone connected. Continuity means the actual player's playing flag, track identity and advancing clock were checked; no human audible-quality verification is claimed. Local Python is 3.14; CI retains the pinned Python 3.12 environment. Original source-UI limitations remain in [its record](../development/library-presentation-refresh.md), including unfinished accent coverage outside its tested surfaces and human TalkBack/RTL validation.

## Runtime evidence and APK

These are new, unedited emulator captures of the integrated app. Synthetic track names and album A/B come from actual fixture metadata. Photo asset attribution stays in the [test asset provenance](../../project/app/src/androidTest/assets/raptor-photo-attribution.md).

- [Library with Raptor shortcut](evidence/ui-raptor-integration-2026-12-06/integrated-library.png)
- [Refreshed Now Playing](evidence/ui-raptor-integration-2026-12-06/integrated-now-playing.png)
- [No-photo companion with actual album B](evidence/ui-raptor-integration-2026-12-06/integrated-raptor-companion.png)
- [Original-color photo 5/5 with corner companion](evidence/ui-raptor-integration-2026-12-06/companion-photos-5-of-5.png)
- [Retry resets photo](evidence/ui-raptor-integration-2026-12-06/photos-retry.png)
- [Unreadable photos use actual album metadata](evidence/ui-raptor-integration-2026-12-06/unreadable-photos-real-album.png)

Local delivery: `output/ui-raptor-integration-20261206/VibePlayer-UI-Raptor-Companion-debug.apk`, SHA-256 `4320fb0c5de21d288b03f16e4717f32b25dd53d2dcc7db976ef8eccf985422ce`. Build/log receipts: workspace `verification/ui-raptor-integration-20261206/`. Production bytes are unchanged by the later test/evidence commits. Full CI publishes its own APK and reports for the PR head.

## Preserved execution history

- An existing emulator rejected installation because its debug signing key differed. A new disposable AVD was created; the old installation/data were preserved.
- The first device invocation used the test APK built before the new test was discovered. Rebuilding exposed unavailable UIAutomator imports; the test now uses Android's built-in touch injection without adding dependencies. Final compilation and execution passed.
- Model preparation initially selected a directory containing only one weight, then encountered a TLS download error. Retrying against the complete existing fixture directory verified all three hashes and staged them successfully.
- The initial library capture caught the sheet's previous compositor frame after Fragment removal. A brief capture-only settling interval fixes the evidence; player assertions stay unchanged.
- The superseded first cloud run was cancelled. [Run 47634376495](https://github.com/Axfff/Vibe-Player/actions/runs/47634376495) passed scope/contracts, but Maven Central returned HTTP 429 during Gradle configuration. Android build/device/coverage did not execute there; it is a failed run, not a pass. The PR records subsequent current-head execution.

Contribution: original UI directed by Jingyao ZHAO / @Axfff; Raptor contributors remain in parent histories. Shiyuan LIN directed this integration; Codex performed integration, test implementation/execution, evidence capture and technical self-review.
