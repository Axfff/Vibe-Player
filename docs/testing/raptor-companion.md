# Music companion verification — 2026-12-03

Scope: [Issue #100](https://github.com/Axfff/Vibe-Player/issues/100), based on full-song PR #99 (`c43d2700736da6acfd26719fd956f5f6384492ea`). Production/test implementation: `d4430cb60451433c5665d8de1efe39a8cf151082`. The PR owns the final head, full CI and review evidence.

Implemented: the [approved round character and differentiated pose atlas](../design/raptor-companion/README.md), opt-in app Settings and game shortcut, full-frame/corner/optional alternating presentation, real timeline inputs and score settlement. See the [behavior/architecture decision](../development/raptor-radio-game.md#optional-music-companion--2026-12-03).

Verified locally on the disposable `PhotoScopes_CI_API_33` x86_64 emulator at 1080×2400 pixels / 480dpi (360×800dp). JDK 17, SDK 33 and pinned Gradle/AGP; an offline init script supplies only the already-pinned ONNX dependency from the local Maven mirror. The release application ID is unchanged; the installable build is `com.iven.musicplayergo.debug`.

| Check | Actual result |
| --- | --- |
| `:app:testDebugUnitTest :app:assembleDebug` | 168 JVM tests passed; debug APK built and installed. |
| `RaptorCompanionDeviceTest` | 3 passed: app Settings dependency/defaults, normal library → Raptor shortcut and persisted game settings, advancing player through settings/playlist skip/reopen, real collision/new-best and encouragement, retry reset, pause/detach, all six sprite poses, original-color photo layers, alternating/reduced-motion/unknown-album/lazy-photo fallback. |
| `RaptorFinalUiTest` | 2 passed with companion enabled after initial baseline: real DocumentsUI photo-folder consent, 1/5→5/5, collision/retry, real album name after corrupt/absent photos, fixed geometry and rightmost Jump. All themes preserve original photo colors. |
| Existing modes, playlist and motion regressions | 4 passed: both mode tests now enable companion, including explicit pause during settlement; unchanged playlist and reduced-motion regressions pass. |
| Process contracts | 13 coverage-contract and 13 integration-contract tests passed. Cumulative inventory contains 113 production files, with no exclusions added. This is inventory validation, not measured line coverage. |

There are **9 distinct device methods** with passing evidence across two relevant final batches: eight methods in `device-final.log` and five companion/mode methods in `companion-final.log`. The latter follows the explicit-recovery-pause fix and addition of the app Settings test. Full CI reruns the complete suite against the PR head. The earlier test compilation issue and `KotlinNothingValueException` on a mutable activity reference remain in `device.log` / `device-2.log`; an explicitly typed reopened Activity value fixes the harness without dropping any assertion.

Local evidence: workspace `verification/raptor-companion-20261203/`; delivery `output/raptor-companion-20261203/`. The APK is `VibePlayer-Raptor-Companion-debug.apk`, SHA-256 `0a76259ad6ffe260e5386eea59ff74a4ebf35f5e88d6ac8a0189b9ca2186c76c`.

Actual runtime captures: `companion-no-photos.png`, `companion-photos-corner.png`, `companion-photos-5-of-5.png`, `companion-new-record.png`, `companion-encouragement.png`, `photos-retry.png`, `unreadable-photos-real-album.png`. Album captions A/B come from owned fixture metadata, not hardcoded product strings. The encouragement case deliberately sets a high test-only previous best, then restores it. Screenshots are UiAutomation captures of the running app; the design reference is separate.

No physical phone was connected. Audio continuity checks observed the real MediaPlayer's playing flag and advancing position; audible quality was not assessed. Independent human review is represented only by genuine GitHub Review records.

Technical review: Pass for local scope; fixed explicit pause continuing a short settlement animation before final checks.

Tests: Passed as detailed above.

CI: Pending in this local record; use the PR's current-head run and raw-report audit.

Ready for peer review: No at this local checkpoint; the PR records the result after complete CI.
