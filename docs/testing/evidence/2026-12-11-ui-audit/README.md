# Whole-app action audit — 11 December 2026

Scope: follow-up to [#122](https://github.com/Axfff/Vibe-Player/issues/122) and [#123](https://github.com/Axfff/Vibe-Player/pull/123). Baseline `62782d851877ffcc397e15abfcd2aa92ac7060cd` includes current main `d10fb2aa52cac26ef1ee3ac76dad37b91b4698e7`. This follow-up is stacked on #123; it does not replace its author's work or peer review. [Pre-work owner, estimate and verification plan](https://github.com/Axfff/Vibe-Player/issues/122#issuecomment-7619118318).

Implemented: reuse the app's readable accent for primary/Discovery actions, checked controls and active player values/icons; distinguish disabled Raptor controls; align the photo-source action row without clipping a target. No playback, photo authorization, collision, scoring or model-download behavior changes.

## Findings and fixes

| Severity / location | Actual trigger and evidence | Correction |
| --- | --- | --- |
| P2 — `res/values/styles.xml`, `discovery_styles.xml` | Light Yellow: New playlist text contrast 1.656:1; Discovery outlined/text actions 1.614:1. All three original regression methods failed. | Primary fill uses readable accent with surface-colored text/icons. Discovery inherits the common primary/outlined styles and readable text-action tint. |
| P2 — `dialogs/NowPlaying.kt`, `drawable/button_tint.xml`, `layout/activity_discovery.xml` | Actual seek/volume drags and Favorite selection turned text/icons pale yellow (1.614:1); checked continue-on-end was equally faint. | Resolve readable accent in the five player callbacks; state-aware checkbox tints including the platform Discovery checkboxes. |
| P2 — `res/values/raptor_ui.xml` | Ready screen disabled Pause/Jump retained the same cream text as enabled controls. | Disabled text/stroke and Jump fill now use distinct state colors. |
| P2 — `photos/PhotoSourcesDialogFragment.kt` | 320×640dp source dialog: Add photos visible bounds `[40,393][160,437]` (44dp); More `[160,389][280,437]` (48dp). Repeated fresh hierarchy captures confirmed the mismatch. | Disable baseline alignment on this weighted horizontal row. Verify visible bounds after asynchronous status loading, rather than only declared minimum height. |

The initial photo-row test explicitly remeasured the row and passed before the fix; this was **not** a successful negative control. The final test inspects the actual window layout because an extra measurement can hide first-pass clipping. Runtime before/after captures are the reproduction evidence.

## Screen and state inventory

“Runtime” below means actual emulator views/actions or instrumentation; source inspection alone is called out. This is an inventory of reachable app screen families and relevant action states, not a claim to have manually viewed every combination of device, permission and theme.

| Family / actions | Audit and regression evidence |
| --- | --- |
| Library: Artists, Albums, Songs, Folders; search, selection, overflow, shortcuts, mini-player | `LibraryChromeTest`, `LibraryRowsTest`, `SelectionModeTest`, `SecondaryScreensAccessibilityTest`; empty/populated library runtime captures. Tabs and primary icon targets keep labels and 48dp targets. |
| Artist/album/folder details; queue and favorites sheets | Details navigation/focus and add-to-queue descriptions in `SecondaryScreensAccessibilityTest`; source inventory of `DetailsFragment` and `RecyclerSheet`; playback/library interaction regressions in full CI. Decorative cover/volume images are not independent touch targets. |
| Playlists: list, empty/populated detail, picker, create/rename/delete/remove | Runtime create and add-song flow; `PlaylistCoverageBehaviorTest` verifies scan, name/IME validation, ordered add/remove/re-add, corruption recovery; `PlaylistLibraryRegressionTest#rg06_successfulEmptyScanPreservesMembershipAndManagement` exercises rename/delete/create. Destructive labels and confirmation dialogs remain. |
| Now Playing: transport, repeat/favorite, position/volume, continue-on-end | `NowPlayingLayoutTest` and three new `NowPlayingActionContrastTest` methods, using real playback and widget interactions. Text restores after drag release; Repeat actually becomes enabled. |
| Settings, language/accent/theme pickers, sleep timer | Runtime theme/accent selection; `SecondaryScreensAccessibilityTest` checks option selection, one focus stop per setting, names, readability and targets; `EnglishUiTest`. Standard dialog conventions retained. |
| Equalizer and secondary-screen toolbars | Portrait/landscape names, back/search labels in `SecondaryScreensAccessibilityTest`; source inspection of equalizer and toolbar layouts. No audio-quality claim. |
| Photo sources, recommendations, crop/pickers, models | Runtime source dialog; `PhotoUiTest` traverses menus, invalid/empty sources, manual mood, cancellation and recreation; `PhotoModelSetupTest` exercises setup routes and picker cancellation; `RaptorFinalUiTest` uses actual folder authorization. Full CI retains authorized crop/revocation and recommendation tests. |
| Discovery form, options, consent, results, details, collection, errors | `DiscoveryLayoutTest` verifies first-use/disabled search, edit resetting consent, results/details/save/collection/recreation, shortages/503 and 1.3× text. Uses a **synthetic transport fixture**, not a live catalog/model verification. New contrast tests inflate actual form/result layouts for all 19 accents in light/night. |
| Raptor entry, Ready/running/paused/retry, photos/no photos, companion | `RaptorFinalUiTest` verifies normal entry, five-photo checkpoints, retry, actual album fallback and original photo colors across themes; actual screenshots saved by that test. Disabled Pause/Jump regression added. Existing English action cleanup is tracked separately in #125. |

## Verification and boundaries

- Owned Android API 33 emulator `UiRaptor_Integration_API_33` / `emulator-5556`, x86_64, installed debug and test APKs. Physical phone not connected during this audit; audible output not observed.
- Small viewport: 320×640dp (160dpi); standard viewport: 360×800dp. Raptor is scrollable on the smaller viewport; initial screenshots show the bottom of its control row below the viewport. Screenshots must not be described as fixed-position controls. Jump remains the rightmost/largest action.
- New resource tests check text ≥4.5:1 and icon/outline ≥3:1 across 19 accents × light/night, enabled/pressed tint lists, distinct disabled states and declared target height. These do not constitute pixel-level contrast measurement of every transient ripple frame. Actual playback callback tests cover the Yellow/light failure case.
- Local baseline failures and correction results are retained under `logs/`. The initial 55-test UI batch had 53 passes and two scan failures because two manually imported screenshot songs were present. MediaStore query identified exactly those two owned files. Removing them restored an empty test library; all seven tests in `PlaylistCoverageBehaviorTest` then passed. Assertions and fixtures were not relaxed. Separate CRUD test passed.
- Gradle uses pinned JDK 17 / SDK 33 / wrapper 8.0. Both debug APKs and JVM tests are built. Coverage scope stays cumulative (135 production files, ≥80% in each module); new executable changes remain included.
- The PR records the final head, APK hash, focused results, full CI/raw-report audit and GitHub COMMENT Review. Historical failed runs remain visible; only current-head results establish readiness for peer review.
- An old emulator custom Discovery endpoint pointed at a stopped fixture server. Its connection error is not evidence that a deployed catalog service failed. No live service, large model download, OEM picker, physical screen-reader speech or sound-effect acceptance is claimed here.

## Captures

Files under `screens/` are unedited emulator screenshots, not design mockups. `before-*` are the #123 baseline; `after-*` are this follow-up. Raptor screenshots use disposable test photos and metadata. The matrix distinguishes screenshots from behavior verified by instrumentation.

The photo-target **before** image was taken after the contrast fix but before the row-alignment correction. It is not the original #123 APK. Raptor photo captures preceded only the unrelated photo-dialog row correction; the final Raptor scroll capture is from the final APK. The populated-playlist capture likewise precedes that row-only correction.

| Evidence | Before | After |
| --- | --- | --- |
| Discovery enabled actions | [Light Yellow](screens/before-discovery-yellow.png) | [Light](screens/after-discovery-light.png), [dark](screens/after-discovery-dark.png) |
| Playlist primary and management actions | [Light Yellow](screens/before-playlist-yellow.png) | [Populated light](screens/after-playlist-populated-light.png), [dark](screens/after-playlist-dark.png) |
| Photo source row | [44dp Add photos](screens/before-photo-targets.png) | [Both targets 48dp](screens/after-photo-targets-dark.png) |
| Raptor disabled state / small viewport | [Ready](screens/before-raptor-ready.png) | [Scrolled: full 64dp controls and 48dp Soundtrack](screens/after-raptor-small-scrolled.png) |
| Player small viewport | — | [Scrolled: full 48dp volume target](screens/after-player-small-dark.png) |
| Existing photo/companion behavior | — | [1/5](screens/after-raptor-photo-1.png), [5/5](screens/after-raptor-photo-5.png), [no photos](screens/after-raptor-no-photos.png) |

Final local focused run: **12 passed, 0 failed** (`ActionContrastTest`, `NowPlayingActionContrastTest`, `PhotoUiTest`). [APK hash, JVM counts and final executable source hashes](local-verification.json). Integration/coverage contract unit checks: **13 + 18 passed**. These results supplement, rather than replace, full current-head CI.

Next: current-head full CI/raw-artifact audit; retain technical Review and request the identified non-author reviewer; integrate with #123 only after the required reviews and checks. The PR is the live status source.

Contribution: Shiyuan LIN / `@CroissantXinny` authorized the audit. Codex performed implementation, emulator operation and automated checks. Peihan ZENG's #123 work is retained. This record does not claim human device validation or teammate approval.
