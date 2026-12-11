# Shared photos with the audited UI — 11 December 2026

Scope: refresh [#117](https://github.com/Axfff/Vibe-Player/pull/117) for [#115](https://github.com/Axfff/Vibe-Player/issues/115), integrating the action audit from [#129](https://github.com/Axfff/Vibe-Player/pull/129), including its #123/#126 ancestry. [Pre-work plan, owner, reviewer and estimate](https://github.com/Axfff/Vibe-Player/issues/115#issuecomment-7624230683). Source PRs, original authors and all Review history remain intact; no merge approval is inferred.

## Candidate and conflict resolution

- Main: `d10fb2aa52cac26ef1ee3ac76dad37b91b4698e7`.
- Shared-photo parent: `178dcca2f3f58bf251b5fbd9328f585be25f74f2`.
- Audited UI parent: `fe462ec8a6e9f1cca578e8696102c99fb7cf432c`.
- Merge: `540213ec025837d8bbe8b6960edd50663cd9c7ae`; coverage-history refresh: `9a63a7c6b4f340330672f7d894cc443478f99d9b`; theme repair: `72e6a7babf076b79a0e5010022b50d3637aa85b6`; drawn-frame/usable-window checks: `d9e8242acc607a03624f38a0fc22d1774c8da01c`. The final PR head adds evidence only; PR/CI records carry that exact SHA.

Two files conflicted. `PhotoSourcesDialogFragment` keeps the Track-specific shared-photo explanation from #117 **and** `photoActionButton` from #129. Its non-baseline-aligned action row and state-aware styles remain. The coverage manifest was generated from the combined sources, then regenerated after the merge to include the complete ancestry. It contains **137 production files**, including Release 1 and both shared-photo classes; no exclusions, line ranges or thresholds were reduced.

Automatic merges were inspected: relative to #117, `NowPlaying` changes only the five audited readable-accent resolutions; relative to #129, it adds the existing captured-target photo editor and lifecycle-owned slideshow. The Raptor system-picker driver retains both the newer scroll-reset logic and #117's directory-viewport/settle checks. Existing natural playback, successful-crossing progression, retry, double jump, source ownership and permission checks remain.

### Additional P2 theme finding and repair

Actual AI-recommendation screenshots exposed magenta action text/outlines in Raptor. `Theme.RaptorRadio` inherits directly from Material rather than `BaseTheme` and did not define the `accentTextColor` required by #129's shared photo-button selector. The repair supplies the existing cream game accent in this standalone theme; playback and photo ownership are unchanged.

`standaloneRaptorPhotoActionsResolveReadableDialogColors` clears inherited application-theme attributes before applying the Raptor theme. It checks explicit accent resolution, text contrast >=4.5 and outline contrast >=3 against the dialog's floating background (not the darker game stage), plus a distinct disabled state. With the final test and pre-fix application resources at `9a63a7c6`, the negative control fails at the missing accent assertion; the corrected build passes. `theme-negative-control.txt` preserves that expected failure. Compare the unedited `screens/ai-recommendations-before-360.png` and `screens/ai-recommendations-after-360.png`; the latter is captured during real-model recommendation while music continues.

## Verification

Pinned Windows JDK17 / SDK33 / Gradle8 build: debug APK, test APK and **198 JVM tests passed**. Scope validation, **13 integration contracts and 18 coverage contracts passed**. The owned API33 emulator uses serial `emulator-5556`, 360x800dp at160dpi. An already-running separate emulator was left untouched; no physical phone was connected. Local model acceptance uses the installed real models; no new download or audible-output validation is claimed.

The focused device batch combines `SharedSongPhotosDeviceTest`, `ActionContrastTest`, `NowPlayingActionContrastTest`, `PhotoUiTest`, `RaptorFinalUiTest` and `RaptorPhotoActionsDeviceTest`: **18 passed after the repair** (140.644s). The same application APK was rechecked at **320x640dp** with both shared-photo tests and the visible photo-action target test. Results and APK identity are in `local-verification.json`, `focused-device-after-theme.txt` and `small-screen-after-theme.txt`. Earlier pre-repair batches passed 17 tests at360dp and three at320dp; those did not cover the newly discovered theme defect. A buffered PowerShell output file briefly appeared stalled at the seek test; live TestRunner logs showed normal progress, with no timeout or retry.

| Boundary | Runtime assertions |
| --- | --- |
| Shared song + album collection | Song photos first; duplicate URI removed; featured ordering; same-album track changes refresh player/mini-player; Raptor sees the same union. |
| Audio and editing | Actual folder consent from the player cover preserves the same playing MediaPlayer and captured song target; natural eight-second rotation, pause holding, seeking and returning from the game are checked. |
| Ownership and invalidation | Removing a song source leaves album ownership intact; source revisions reject old snapshots; revoked sources clear the display; unavailable configured collections do not reveal unrelated artwork. |
| Raptor/photo actions | Five-photo checkpoint progression and retry, actual album fallback, original colors across scenes, normal entry, rename/selection and real-model recommendation while music continues. |
| UI audit | 19 accents in light/night for action colors, actual selected/drag callbacks, disabled Raptor colors, the standalone Raptor photo-dialog theme, and the real source-dialog target bounds after loading. |

Screenshots in `screens/` are unedited captures from this combined APK. Solid-color shared-photo fixtures deliberately identify song/album membership; they are not camera-photo aesthetic examples. The Raptor photo-node screenshots use existing disposable fixture images. CI/raw artifact totals, exact-head fingerprint and source hashes are audited after publication and recorded in the PR's technical Review. Existing optional model/reference/live-service skips remain separate from passes.

### Screenshot and short-window correction

Visual inspection of the first320dp shared-game capture showed a transitional empty photo frame despite successful bitmap assertions, plus a partially clipped Jump control. A queue-idle wait does not guarantee that updated Views have been drawn; a root-relative visible rectangle also does not prove that a control is above the system navigation area. The retained `screens/shared-raptor-transition-before-320.png` is **not stable-UI acceptance evidence**.

The shared-photo test now waits for drawn frames, checks readiness, scrolls the existing game ScrollView if Jump extends below `getWindowVisibleDisplayFrame`, and asserts that both the complete runway and the complete64dp Jump target fit inside that actual window. It also checks Pause/Mute/Jump order and Jump's larger width. This changes the test/capture only, not application layout or playback. On320x640dp, a short scroll is needed; the screenshot does not claim that every header and footer fits at once. The corrected capture is `screens/shared-raptor-same-photos-after-320.png`.

Final viewport-test revision `d9e8242a`: **three cases passed at320x640dp in36.298s**, and **both shared-photo cases passed at360x800dp in32.252s**. See `window-small-screen.txt` and `window-standard-screen.txt`. These are targeted follow-ups to the18-case application regression above, not another full-suite run.

The first combined cloud run [48813813309](https://github.com/Axfff/Vibe-Player/actions/runs/48813813309) was deliberately cancelled before full verification to incorporate this test/evidence correction. Its partial checks are not a pass for the final candidate. Final current-head full CI is linked in the PR Review.

## Retained history and review boundary

- [Original #117 review and RG03 failure](https://github.com/Axfff/Vibe-Player/pull/117#pullrequestreview-6212491223) and [previous full CI](https://github.com/Axfff/Vibe-Player/actions/runs/47787044561) remain historical; their passes do not certify this combination.
- [Audited UI findings and before/after logs](../2026-12-11-ui-audit/README.md) are preserved, including the 44dp photo-row negative control and screenshot-track scan contamination.
- Existing #123 photo-driver and native-startup test repairs are inherited. The separately tracked historical standalone-loop timeout investigation (#128) remains open; this work does not establish its original cause.
- #125 English Raptor actions, #121 beat-gap policy and #112 challenge work are outside this combination.

Next: complete current-head CI/raw-report review; renew non-author review for the combined #117 diff; merge only when applicable reviews/checks are satisfied. Do not treat this integration as approval of any source PR.

Contribution: Shiyuan LIN / @CroissantXinny authorized continuation. Codex resolved the integration, executed checks and prepared evidence. Peihan ZENG's #123 UI work and all existing source history are retained. No human device validation or teammate approval is claimed.
