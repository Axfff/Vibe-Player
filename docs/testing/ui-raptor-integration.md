# Refreshed library / Raptor integration — 2026-12-06

Scope: [Issue #115](https://github.com/Axfff/Vibe-Player/issues/115), [candidate PR #116](https://github.com/Axfff/Vibe-Player/pull/116). The PR owns the final SHA, current CI results, technical Review and merge disposition.

The subsequent [Discovery #97 integration record](discovery-ui-raptor-integration.md) extends this candidate. The checkpoints below predate that extension.

## Candidate and resolution

History-preserving merges combine main `636e8478cd867f444f0b208d5bc1fd8df623e7cc` (including #61 cover fixes), UI #102–#109/#111 at `5b63ba4185715306e83e750e126ecb96c820a0d5`, wording #110 at `fa9d4a8e146a1dc926dd34c8d2b02d4478157ee1`, and Raptor/companion ancestry through #101 at `6f691b292bd70bd84ef84eb946be8f63ceb30ca7`. Original authorship and Review history remain intact. Challenge #112 and playlist-navigation #70 are outside scope. The single test-only fix from #114 (`2637340b`) is cherry-picked with its original author and source SHA as `965ebc11`; its challenge parent is not merged.

Decision: put Raptor second in the new horizontal shortcut row, retaining a fully visible 48dp target at 360dp width. Preserve the new compact chrome and remove the obsolete wrapping routine. Reason: choosing either conflicting file wholesale would lose the game entrance or the new layout. Owner: Shiyuan LIN / @CroissantXinny directed integration; Codex implemented it. Verification: the new cross-feature test checks the actual visible rectangle and injects a real touch at its center before checking the actual player. The untouched Raptor layout/preferences/physics remain those of #101. Regenerate the complete 125-file cumulative scope, including current cover fixes and UI changes; no exclusions or threshold changes.

## Local verification

Windows, JDK 17.0.20.1, Gradle 8.0, AGP 8.0.2, SDK 33. An untracked init script supplies only the existing pinned ONNX 1.20.0 dependency from the local Maven cache. Disposable `UiRaptor_Integration_API_33`, Android 13 / API 33 x86_64, 1080x2400 at 480dpi (360x800dp). App: `com.iven.musicplayergo.debug`.

Earlier title-fix checkpoint: `f06016913408d3798a1d16ab8d445ccc503ae942`. The expanded cross-feature test reproduced a stale mini-player title on `73ab6eb6`: renaming B through Raptor updated the active song but left the stopped library's existing mini player unchanged. On return, `MainActivity.onResume` now refreshes its title when the saved-name revision changes, without preparing/seeking the player or resetting the progress bar. The same test now passes, checking both player surfaces, unchanged album, same Android player and advancing playback while the rename dialog is open. All screenshots below were recaptured after this production fix.

Latest production fix: `af21a981`, tested with `4df8361e`. Full cloud run [47640921774](https://github.com/Axfff/Vibe-Player/actions/runs/47640921774) exposed a null assertion when saved history disappeared while a restored session still existed, including service shutdown. `playerPosition` now falls back to that session's in-memory offset, or zero for an empty session. A new regression fails with the original NPE on the previous APK and passes after the fix. The empty-library regression no longer restores a preference merely to avoid the shutdown crash. Rebuilt APKs and all 184 JVM tests pass; 19 affected Android methods pass, including both saved-history paths, all LibraryChrome tests, real cross-feature navigation/rename, five-photo UI, jump/pause/retry and display-setting playback preservation. Scope remains 125 production files; 13 integration and 13 coverage contracts pass. Complete current-head CI is still required.

The same failed run recorded two real-time game-test failures and a display-setting position assertion. #114 removes synchronous screenshot work during photo auto-play. The jump driver now consults the live run's jump state, so a playback reanchor cannot leave a stale one-click flag suppressing all further input, and reports premature collision details. The display-setting test reaches five seconds through natural playback instead of injecting a setup seek; the same stable-clock, player identity, no-rewind and forward-progress bounds remain. Production physics, timing, collision and playback control are unchanged by these test adjustments. The failed cloud run remains failed and incomplete; its missing coverage is not reused.

Current delivery: `VibePlayer-UI-Raptor-Companion-upgrade-debug.apk`, SHA-256 `25cc04e0a322cf36359ae56605a6253ebd534a631e64959368f351cf0169a3f9`; original tested APK SHA-256 `6eff073f44ba35c4c0ab89e7c379ad4da8d3817916c37618236315ae758ff54b`. Both are in workspace `output/ui-raptor-integration-20261206/`. The earlier table/package receipts below describe the title-fix checkpoint, not a full-suite certification of this shutdown fix. Current-head CI, Review and merge status are recorded on #116.

| Executed check | Result |
| --- | --- |
| `:app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest` | Debug/test APKs built; 184 JVM tests passed, no failures/errors/skips. |
| Integration and coverage contracts | 13 + 13 passed; 125-file scope validates; exact full-SHA clean-head guard passes against main. |
| Device package `com.iven.musicplayergo.ui` | All 49 passed: chrome, rows, title defaults, player layout, exit behavior, selection, contrast and secondary-screen accessibility. |
| `RaptorRefreshedPlayerTest` | Passed: Now Playing Next, fully visible Raptor shortcut touched on screen, same track and advancing actual player position, persisted companion/default playback mode, rightmost Jump, actual Raptor rename and matching new name in the mini player and reopened Now Playing. |
| Seven focused Raptor test classes | All 11 methods passed: companion (3), final UI (2), modes (2), playlist (1), full-song (1), motion (1), photo actions (1). |
| `PlaylistPlaybackRegressionTest` | All 5 passed, including playing/paused rotation, background return, saved playlist snapshots and natural completion. |
| Final bounded-clock test revision | The companion and playlist classes (4 methods, already counted above) were rebuilt and rerun successfully after the observation correction. |
| Earlier full local run, before the title fix | 214 executed: 209 passed, 5 optional model/reference tests skipped, no failures/errors. Android 5997/6564 executable lines (91.3619744%). This is historical coverage, not reused as coverage of the title fix; final coverage belongs to current-head CI. |

The **66 distinct device methods** above cover 1/5→5/5 photo checkpoints, final-photo retention, retry, unreadable/no-photo real-album fallback, original colors across scenes, stable geometry, companion corner/alternation/result poses, pause/reduced-motion lifecycle, natural playlist completion/rapid skips, later-song timing and lifecycle continuity. Photo-action acceptance performs real ONNX recommendation using the three hash-verified staged model fixtures; this local run does not claim a fresh network download. CI retains the `freshModels=true` acceptance path.

No physical phone connected. Continuity means the actual player's playing flag, track identity and advancing clock were checked; no human audible-quality verification is claimed. Local Python is 3.14; CI retains the pinned Python 3.12 environment. Original source-UI limitations remain in [its record](../development/library-presentation-refresh.md), including unfinished accent coverage outside its tested surfaces and human TalkBack/RTL validation.

## Runtime evidence and APK

These are new, unedited emulator captures of the integrated app. Synthetic track names and album A/B come from actual fixture metadata. Photo asset attribution stays in the [test asset provenance](../../project/app/src/androidTest/assets/raptor-photo-attribution.md).

- [Library with Raptor shortcut](evidence/ui-raptor-integration-2026-12-06/integrated-library.png)
- [Refreshed Now Playing](evidence/ui-raptor-integration-2026-12-06/integrated-now-playing.png)
- [Returning to Now Playing after renaming in Raptor](evidence/ui-raptor-integration-2026-12-06/integrated-return-to-player.png)
- [No-photo companion with actual album B](evidence/ui-raptor-integration-2026-12-06/integrated-raptor-companion.png)
- [Original-color photo 5/5 with corner companion](evidence/ui-raptor-integration-2026-12-06/companion-photos-5-of-5.png)
- [Retry resets photo](evidence/ui-raptor-integration-2026-12-06/photos-retry.png)
- [Unreadable photos use actual album metadata](evidence/ui-raptor-integration-2026-12-06/unreadable-photos-real-album.png)

Superseded title-fix delivery (retained with `pre-shutdown-fix-` prefix): SHA-256 `eaf273dde72240cd3a1f4c115fad883761333eefe2334027078b00f0c247a128`. Build/log receipts: workspace `verification/ui-raptor-integration-20261206/`. Full CI publishes its own APK and reports for the PR head.

Its upgrade-compatible copy uses the existing debug certificate: SHA-256 `18e87d9657fddc48cd4e53237ec77a1dad17f196939d227b8d106d87a5dac49b`. All 1068 non-signature APK entries match the tested copy. On a second disposable API 33 emulator, both earlier candidates successfully upgraded the December 3 companion APK, retained their owned app-private marker and launched the library normally with no Android runtime error. This checks installation and marker retention, not every persisted user setting or a physical phone upgrade.

## Preserved execution history

- An existing emulator rejected installation because its debug signing key differed. A new disposable AVD was created; the old installation/data were preserved.
- The first device invocation used the test APK built before the new test was discovered. Rebuilding exposed unavailable UIAutomator imports; the test now uses Android's built-in touch injection without adding dependencies. Final compilation and execution passed.
- Model preparation initially selected a directory containing only one weight, then encountered a TLS download error. Retrying against the complete existing fixture directory verified all three hashes and staged them successfully.
- The initial library capture caught the sheet's previous compositor frame after Fragment removal. A brief capture-only settling interval fixes the evidence; player assertions stay unchanged.
- The superseded first cloud run was cancelled. [Run 47634376495](https://github.com/Axfff/Vibe-Player/actions/runs/47634376495) passed scope/contracts, but Maven Central returned HTTP 429 during Gradle configuration. Android build/device/coverage did not execute there; it is a failed run, not a pass. The PR records subsequent current-head execution.
- [Run 47634980370](https://github.com/Axfff/Vibe-Player/actions/runs/47634980370) completed all suites: 184 JVM, 208 Android, 166 backend and 57 JavaScript passes; 5 Android skips and one RG03 rotation position failure. The coverage percentages passed but the overall gate correctly failed. The per-test log shows no player reset/reprepare between rotations; it does not contain the failing positions, so it cannot establish the cause. RG03 now logs both checkpoints and includes before/after/elapsed values in its failure message, with the same 300ms no-rewind and elapsed-time forward bounds. All 5 playlist regression methods passed locally with this diagnostic change. The PR owns the subsequent full-run result; this earlier failure is not erased or relabeled a pass.
- [Run 47638061271](https://github.com/Axfff/Vibe-Player/actions/runs/47638061271) passed RG03 rotation (5000→6040→6510→7789ms) but failed two Raptor single-sample clock assertions. The companion test required a newer position immediately after changing switches; the playlist test assumed a fresh clock read after 400ms. Its log even records a 2080ms metadata reading followed by a 1236ms pause reading during cleanup, without an intervening app seek/reset. These acceptance checks now observe advancement within 2 seconds, asserting playing state and unchanged song identity on every poll; the playlist's original 150ms advancement threshold remains. Pauses, skips and timeout still fail, and the independent RG03 no-rewind bounds are unchanged. The preceding failure and raw reports remain available; final CI must rerun the complete suite after this correction and the mini-player fix.

Contribution: original UI directed by Jingyao ZHAO / @Axfff; Raptor contributors remain in parent histories. Shiyuan LIN directed this integration; Codex performed integration, test implementation/execution, evidence capture and technical self-review.
