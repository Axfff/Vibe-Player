# Library, mini player and Now Playing presentation refresh — 2026-12-03 to 2026-12-05

Started from main `fcd113351a306915087aa3550cad68b7663ac57a` and committed as a stack of nine draft pull requests, listed [below](#pull-requests). No Issue is filed yet; the Story below is a draft for the team to file. Implementation is Claude-assisted and directed by Jingyao ZHAO ([Axfff](https://github.com/Axfff)). No estimate was recorded before this work; do not backdate one. No teammate review or approval is claimed.

*Update 2026-12-07 (Asia/Singapore):* the stack and [#110](https://github.com/Axfff/Vibe-Player/pull/110) reached `main` unchanged through [#116](https://github.com/Axfff/Vibe-Player/pull/116) (merge `01ed74d3`), together with Raptor Radio, its companion and mobile Discovery ([#97](https://github.com/Axfff/Vibe-Player/pull/97)). CI results are added under [Verification](#verification), and the status of PR #70 under [Merging with PR #70](#merging-with-pr-70).

The work ran in four rounds: the layout refresh (round 1), the behaviour changes it left open (round 2), fixes from a seven-dimension code review of both (round 3), and fixes from reviewing the split commits and PR descriptions before the PRs opened (round 4). Round 2's designs and the findings of rounds 3 and 4 were each checked by independent reviewers reading the code before anything was changed.

## Story draft

As a Vibe-Player listener, I want the library, mini player and Now Playing to show where I am, what is playing and what I can do at a glance, so that I can browse and control music without hunting for small, unnamed or unreadable controls.

- **AC1** The library shortcuts share one row no taller than 56dp. On narrow screens and large fonts the row scrolls sideways instead of wrapping. Each shortcut keeps a 48dp touch height.
- **AC2** Every tab announces its destination. In portrait each tab also shows its name under the icon up to 150% font size, and the selected tab is highlighted. No tab is narrower or shorter than 48dp.
- **AC3** The mini player shows artwork, title and artist; long titles scroll. Its icon controls are at least 48 × 48dp and have spoken labels. The artwork follows cover changes.
- **AC4** Artist, album and folder rows start with a tile. Counts read naturally in English and Simplified Chinese, for example `1 album · 3 songs`, and keep each other language's own wording.
- **AC5** In portrait, Now Playing reads cover, title, progress, transport, secondary actions, then volume. Play/pause is the largest control. Screen readers hear the track title; rewind and fast-forward have different spoken labels. Every control is at least 48dp, in landscape too.
- **AC6** Light, dark, black, landscape and tablet layouts stay usable, and the existing playback, playlist, search and cover tests still pass.
- **AC7** New installs label songs by their title. Folder pages keep file names, and sort and search by them. Album pages highlight the sort order actually applied.
- **AC8** Root tabs have no close button. Back on the first tab leaves the app and asks first while music plays. The empty/error state does nothing when tapped outside its controls.
- **AC9** Selection mode shows one bar in the toolbar's place with a counted title. It ends when the user leaves the tab or opens a details page, and scan progress stays visible while it is open.
- **AC10** Text and thin outlines drawn in the accent colour read at 4.5:1 for all 19 accents in the light, dark and black themes. Settings pickers announce the chosen option. The equalizer, Settings rows and sheets have spoken names and 48dp targets. *Partly met:* the library tabs' sort menus, the playback speed menu, Now Playing's position and volume values while dragging, the equalizer's value outlines, focused text-field labels and the stock Material text and outlined buttons on Discovery and the playlist screens (which PRs #97 and #70 rewrite) still use the raw accent (see Next).

Tasks: shared text, button and size styles; shortcut row, tabs and mini player; list rows and counts; Now Playing; empty state and spoken labels; default song label; selection mode; readable accent colours; secondary screens; device and JVM tests.

## Pull requests

Merge in this order; each PR is based on the one before it. Behaviour commits carry their device or JVM tests; the two style commits without a test (button shape, album cards) were checked on screenshots.

| PR | Scope | AC | Device tests added |
| --- | --- | --- | --- |
| [#102](https://github.com/Axfff/Vibe-Player/pull/102) | Buttons, shortcut row, labelled tabs, mini player artwork | AC1–AC3 | `LibraryChromeTest` |
| [#103](https://github.com/Axfff/Vibe-Player/pull/103) | List rows, plural-aware counts, shuffle label and totals | AC4 | `LibraryRowsTest` (+ JVM `DurationFormatTest`) |
| [#104](https://github.com/Axfff/Vibe-Player/pull/104) | Now Playing order, landscape targets, spoken title, off toggles | AC5 | `NowPlayingLayoutTest` |
| [#105](https://github.com/Axfff/Vibe-Player/pull/105) | Title as the default song label, and folder/album follow-ups | AC7 | `SongLabelDefaultTest` |
| [#106](https://github.com/Axfff/Vibe-Player/pull/106) | No close button on root tabs; calm empty state | AC8 | `LeavingTheAppTest` |
| [#107](https://github.com/Axfff/Vibe-Player/pull/107) | Selection bar in the toolbar's place, counted, ended on navigation | AC9 | `SelectionModeTest` |
| [#108](https://github.com/Axfff/Vibe-Player/pull/108) | Readable accent colour for text and outlines | AC10 | `AccentTextTest` |
| [#109](https://github.com/Axfff/Vibe-Player/pull/109) | Spoken names, chosen options and 48dp targets on secondary screens | AC10 | `SecondaryScreensAccessibilityTest` |
| this PR (`docs/ui-presentation-record`) | This record and its screenshots | — | — |

The wording fixes for the sleep-timer toast and the scan messages are a separate PR, [#110](https://github.com/Axfff/Vibe-Player/pull/110), based on `main`.

## What changed

### Round 1: layout

- **Library chrome.** The two rows of full-width outlined buttons and the help link became one row of icon pills. Tabs gained labels and a soft accent highlight in place of the thin underline. The mini player gained album artwork and uniform 48dp controls.
- **Rows.** Artist and folder rows show an icon tile, as album rows already showed a cover. Song rows lead with the title and move duration and date added to the trailing edge. Landscape rows reuse the portrait layouts with denser spacing, so three duplicate layout files were removed.
- **Copy.** `1 Albums, 1 Songs` became plural-aware counts. The sample rate is labelled `Hz` (it was printed as `44100 kHz`). Album totals read `7m 00s` and `1h 05m`. An unknown album year is left out of the album header and shown as `—` on album cards. Metadata separators in rows and headers are a middle dot; track numbers (`3 - Title`) and saved positions (`01:20 - 03:12`) keep their hyphen.
- **Now Playing.** The cover is larger and centred, the title is a headline, and the six secondary actions moved from a column beside the cover to a row under the transport controls. Landscape keeps its two-pane structure.
- **Buttons.** Buttons use sentence case and a 12dp corner through the base theme, which also reaches Discovery, playlists and dialogs without editing their layouts.

### Round 2: behaviour

- **Song titles by default.** The Settings default and the code default both became Title. Album and artist pages show a bare title instead of `0 - Title` when a file has no track number.
- **No close button on root tabs.** Artists, Albums, Songs, Folders and Settings lost the X that quit the app. Back on the first tab still leaves, and asks before stopping playback.
- **Selection mode.** Long-press selection hides the shortcut row so its bar replaces the toolbar instead of covering the pills. Changing tabs ends it, including after the activity is recreated.
- **Empty/error state.** Tapping it no longer quits the app. The icon is decorative and drawn in its own colour.
- **Shuffle button.** `10` became `Shuffle · 10 songs`, which is also its spoken name. Languages whose label is only the count are read as their own "Shuffle all songs" plus the count.
- **Secondary screens.** Toolbar search buttons, equalizer sliders and the equalizer switch have spoken names. The equalizer no longer reads as one unlabelled control. Settings rows, the queue, favourites and sleep-timer sheets use the shared text roles, and accent swatches are 48dp targets.
- **Tablets.** Portrait Now Playing keeps a large cover on tablets, and the tablet tab strip shows all five tabs.

### Round 3: review fixes

- **Readable accent colours.** Each accent theme now supplies a text variant (`accentTextColor`), darkened where the accent is too light: Yellow goes from 1.6:1 to 5.1:1 on the light background (4.6:1 on the selected-tab highlight). It colours the selected tab, the playing song in album and artist pages, the current queue row, the chosen sleep timer, the highlighted sort option on album and folder pages, popup headers, dialog buttons (keeping a faded disabled state), the selected album outline, "Missing songs?" and the placeholder artwork.
- **Languages.** Count strings for the 48 other shipped languages reuse each language's existing translation in a single form, so French no longer reads `0 song` and Traditional Chinese no longer reads `1 albums`.
- **Screen readers.**
  - Now Playing reads the track title, artist and rates, with "Open artist/folder's details" as the double-tap action.
  - The library list under an open details page is hidden from screen readers, and so is the toolbar under the selection bar.
  - Settings pickers announce which accent, tabs and notification actions are chosen.
  - Decorative covers and the volume icon are skipped, the playback seek bar has a name, and the enqueue button says "Enqueue".
- **Touch targets.** Landscape Now Playing controls and sliders and the toolbar overflow button are 48dp. Landscape tabs no longer shrink below 48dp; they scroll instead.
- **Behaviour.**
  - Opening a details page ends a selection.
  - A scan in progress keeps its feedback visible during selection.
  - The selection bar's title is counted (`1 selected`).
  - Folder and album pages highlight the sort order they apply.
  - Toggles that are off in Now Playing are drawn at full icon contrast.
- **Layout.**
  - The mini player title scrolls, and its artwork follows cover changes.
  - The landscape Songs grid has two columns, so titles keep their width.
  - The empty state scrolls when its message does not fit.
  - Tab labels give way to icons above 150% font size.
- **Copy.** Folder rows use middle dots. The sleep-timer toast ("Playback stops in 5min" instead of "Stop playback 5min after") and the quoted "Missing songs?" in scan messages are in the separate PR [#110](https://github.com/Axfff/Vibe-Player/pull/110).

### Round 4: review of the split commits

Before the PRs were opened, every commit and PR description was reviewed again by independent reviewers, and each finding was checked by a second reviewer trying to refute it. The confirmed findings changed the code as follows:

- Languages whose shuffle label is only the count also speak the action ("Shuffle all songs", translated where available).
- Landscape Now Playing sliders are 48dp tall, and the landscape details header's sort and enqueue buttons are vertically centred again.
- During a scan the selection bar covers only the shortcut pills, so the progress bar stays visible, and the toolbar stays reachable by screen readers.
- Dialog, sheet and help-pill buttons keep a faded disabled state, and the help pill's icon uses the readable accent too.
- Malay gets its own count strings instead of the English "1 albums".
- Several tests were tightened so they fail when the behaviour regresses: the accent tests switch to yellow, whose readable colour differs from the raw accent; the tab test measures against the accent wash; the transport-size and folder-order tests compare the right things.
- The wording fixes for the sleep-timer toast and scan messages moved to their own PR, [#110](https://github.com/Axfff/Vibe-Player/pull/110).

## Decisions

Owner for every row: Jingyao ZHAO (directing; Claude-assisted). Action: Issue not filed yet; each row's PR is listed above. Rows marked *proposed* change user behaviour and need confirmation from the team on their PR ([#105](https://github.com/Axfff/Vibe-Player/pull/105) and [#106](https://github.com/Axfff/Vibe-Player/pull/106)).

| Decision | Reason | Verification |
| --- | --- | --- |
| Keep the structure of `activity_discovery.xml`, `discovery_track.xml`, `playlist_sheet.xml` and the other playlist layouts | Open [PR #97](https://github.com/Axfff/Vibe-Player/pull/97) and [PR #70](https://github.com/Axfff/Vibe-Player/pull/70) rewrite them. The Playlists entry points are restyled here, so the PR #70 merge needs the resolution below | `git diff --stat` shows no change to those layout files |
| Remove the large-font branch that stacked the shortcuts vertically | The scrolling row never truncates a label, and four stacked pills would be taller than the old layout | Text widths measured with Roboto metrics at 200% font (round 1), not on a device; `LibraryChromeTest.shortcutsShareOneCompactRowOfTouchableControls` checks the single row at the device's font size only |
| Count plurals in English and Simplified Chinese; one form per count elsewhere, from each language's existing strings | Applying a language's plural rules to English fallback text produced `0 song` and `21 song`. The single form is what those languages showed before | `LibraryRowsTest.countsUseSingularAndPluralFormsInEnglishAndChinese`, `otherLanguagesKeepTheirOwnSingleForm` |
| Per-accent text colour in the theme instead of computing it in code | One theme attribute serves layouts, colour lists, dialogs and code, and the 19 values can be checked offline | `AccentTextTest.accentTextReadsOnEveryThemeBackground` (38 themes, light and dark) |
| *Proposed:* song titles are the default label, for new installs only | Titles are what listeners recognise. Earlier builds already stored `song_visual_pref="1"` when Settings first loaded, and a deliberate choice of File name cannot be told apart from that, so upgraded installs keep file names until changed in Settings | `SongLabelDefaultTest.songLabelDefaultsToTitleWhenNothingIsStored`, `PlaylistPresentationRegressionTest.titleFilenamePreference…` |
| *Proposed:* remove the close button from root tabs | The same X closed sheets and cancelled selection elsewhere, and here it quit without asking when idle. Back on the first tab and the notification's Close action remain | `LeavingTheAppTest.rootTabsHaveNoCloseButtonAndBackOnTheFirstTabLeaves`, `backWhilePlayingAsksBeforeLeaving`, `rootToolbarsHaveNoCloseButtonInEitherOrientation` |
| *Proposed:* tapping the empty/error state does nothing | Quitting on a stray tap hid the recovery shortcuts above it | `LeavingTheAppTest.emptyLibraryStateDoesNotQuitWhenTapped` |
| Hide the shortcut row during selection, unless a scan is running | The selection bar is drawn over the top of the window; without the row it sits exactly on the toolbar | `SelectionModeTest.selectionBarTakesTheToolbarsPlace`, `aScanKeepsItsFeedbackDuringASelection` |
| Hide tab labels above 150% font size | At 200% three of five labels are cut to an ellipsis on a 360dp phone. Icons keep their spoken names | Text widths measured with Roboto metrics at 200% font (round 1), not on a device. No automated test sets a font scale; `LibraryChromeTest.tabsNameTheirDestinationAndKeepFullTouchTargets` covers labels at the device's font size |
| Keep the translucent base window | Android picks the starting window from the manifest theme, and every activity inherits the translucent `BaseTheme.Default`. Making it opaque changes the quick-settings tile launch and the finish-and-restart used for accent, black theme, language, tab and filter changes, none of which has a test. The cost is that a cold start shows the launcher until the first frame | Not changed |
| Test edits in `PlaylistLibraryRegressionTest`, `PlaylistPresentationRegressionTest` and `AlbumRestoreSortingRegressionTest` | The first two asserted retired wording (`0 Songs`, a bare shuffle count) or the file-name default. `AlbumRestoreSortingRegressionTest` only gains assertions for the folder order under the title default. One Queue click raced the shared 500 ms click debounce: main passed 4 of 4 runs, this branch 1 of 3 before the wait, 5 of 5 after | See Verification |

## Rubric and self-assessment

No team or course UI rubric existed in the repository, so this 100-point rubric was written for the work. Scores are the implementer's own reading of emulator screenshots, accessibility-tree dumps and test results, not an independent review.

| Criterion | Weight | Main | Round 1 | Round 3 | What still costs points |
| --- | ---: | ---: | ---: | ---: | --- |
| Visual hierarchy and layout | 15 | 7 | 13.5 | 14 | The shortcut row stays above Settings and details pages. The Discovery form is one long stack (PR #97 owns it) |
| Consistency | 15 | 8 | 13 | 14 | Discovery and the playlist sheet keep their older structure (PRs #97 and #70) |
| Navigation and wayfinding | 10 | 5 | 8.5 | 9.5 | Leaving the app relies on Back from the first tab |
| Accessibility | 15 | 8 | 13.5 | 14.5 | Checked through accessibility-tree dumps and device tests, not by listening with TalkBack end to end |
| Feedback and status | 10 | 7 | 8.5 | 9.5 | Selecting the last unselected row is refused without a message |
| Empty, error and loading states | 10 | 6 | 7.5 | 8.5 | The permission state has no direct "Allow access" button (recovery goes through Scan and "Missing songs?"). Cold start shows the launcher first |
| Content and copy | 10 | 5 | 8.5 | 9.5 | Upgraded installs keep file names until changed in Settings |
| Adaptivity | 10 | 7 | 8.5 | 9.5 | Above 150% font size tabs are icon-only. Right-to-left layouts were reviewed in code, not on a device |
| Polish | 5 | 2 | 4 | 4.5 | |
| **Total** | **100** | **55** | **85.5** | **93.5** | |

The requested target was 95. Of the 6.5 points still open, about 2.5 sit in Discovery and playlist screens that open PRs own, about 2 need product decisions recorded above (cold-start window, permission action, quitting), and about 1 is verification that needs a person (a TalkBack session, a right-to-left device).

## Verification

Checked on 2026-12-05 on the committed stack, based on main `fcd113351a306915087aa3550cad68b7663ac57a`. macOS, JDK 17.0.14, the project's Gradle wrapper. Android emulator API 37, arm64, 1080 × 2400 at 420 dpi (411 × 914dp). This deviates from the workflow's API 33 emulator: no API 33 system image is installed on this machine. Device tests ran with `adb shell am instrument`, and the device library held only fixture audio.

- **Every PR head.** `python scripts/test_pr_integration.py`, `scripts/test_coverage_contract.py` and `scripts/coverage/coverage.py scope` passed, and `:app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest` built. The device `com.iven.musicplayergo.ui` package, which holds each PR's new test class and those of the PRs below it, passed in full:

| PR | Tested head | Device `ui` tests passed |
| --- | --- | --- |
| [#102](https://github.com/Axfff/Vibe-Player/pull/102) `feat/ui-library-chrome` | `69a8a78b` | 5 of 5 |
| [#103](https://github.com/Axfff/Vibe-Player/pull/103) `feat/ui-list-rows` | `f568b55a` | 11 of 11 |
| [#104](https://github.com/Axfff/Vibe-Player/pull/104) `feat/ui-now-playing` | `76296aae` | 16 of 16 |
| [#105](https://github.com/Axfff/Vibe-Player/pull/105) `feat/ui-title-default` | `60d651d9` | 21 of 21 |
| [#106](https://github.com/Axfff/Vibe-Player/pull/106) `feat/ui-leave-app` | `d1b0ee04` | 25 of 25 |
| [#107](https://github.com/Axfff/Vibe-Player/pull/107) `feat/ui-selection-mode` | `2b9ad19a` | 30 of 30 |
| [#108](https://github.com/Axfff/Vibe-Player/pull/108) `feat/ui-accent-text` | `5a204545` | 38 of 38 |
| [#109](https://github.com/Axfff/Vibe-Player/pull/109) `feat/ui-secondary-a11y` | `1345c2f2` | 49 of 49 |

- **JVM.** 136 tests, 0 failures, at the top of the stack (132 at [#102](https://github.com/Axfff/Vibe-Player/pull/102), before `DurationFormatTest`).
- **Full device suite** at the top of the stack (`1345c2f2`), one run: 152 tests, 151 passed. The failure, `PhotoUiTest.sourceUiShowsUncertainCountKeepsBindingsOnCancellationAndRecreation`, also fails on unmodified `main` on this emulator: it waits for a system photo picker this image does not show.
- **Coverage.** Exploratory, Android module only, not the CI gate. Device execution data from that full run with `-e coverage true`, JVM data from a clean `testDebugUnitTest`, then `teamCoverageReport`: the cumulative Android scope in `docs/testing/coverage-scope.json` is 3511/4130 = 85.01% (gate 80%). 88 of the 90 executable lines the stack adds or changes are covered; the two misses are the album header's known-year branch (no fixture has a year tag) and the fallback when the theme has no action bar size. Gradle's `connectedDebugAndroidTest` aborts before the first test on this API 37 emulator with AGP 8.0.2, so it was not used.
- **Landscape Now Playing** was checked on the emulator after its sliders became 48dp tall: every control fits ([screenshot](evidence/presentation-refresh-2026-12-03/after-land-nowplaying.png), retaken for this check).
- **Accessibility tree.** `uiautomator` dumps of the five tabs, an artist page and Now Playing showed no unnamed clickable control and none under 48dp (round 3, before the split).
- **Screens.** Captured from the emulator; library entries are synthetic test tones generated for this check.
  - [Before, light](evidence/presentation-refresh-2026-12-03/before-light.png), [after, light](evidence/presentation-refresh-2026-12-03/after-light.png), [after, dark](evidence/presentation-refresh-2026-12-03/after-dark.png).
  - [Yellow accent, light](evidence/presentation-refresh-2026-12-03/after-yellow-accent.png), [selection mode and Settings](evidence/presentation-refresh-2026-12-03/after-selection-settings.png).
  - [Landscape library](evidence/presentation-refresh-2026-12-03/after-land-library.png), [landscape Now Playing](evidence/presentation-refresh-2026-12-03/after-land-nowplaying.png), [tablet 800 × 1280dp](evidence/presentation-refresh-2026-12-03/after-tablet.png).
  - [130% font](evidence/presentation-refresh-2026-12-03/after-font-130.png), [empty library](evidence/presentation-refresh-2026-12-03/after-empty-state.png).
- **Not run.** The API 33 emulator suite, CI (pending on each PR), the full `coverage.py report` with backend and web reports, a TalkBack session, and any physical phone or tablet.

```text
Technical review: Pass (implementer's review; an AI-assisted seven-dimension review of the combined change; two AI-assisted review rounds of the split commits and PR descriptions, each finding checked by a second reviewer; all confirmed findings fixed or disclosed)
Tests: Failed (JVM 136 of 136; device 151 of 152 on API 37, the one failure also fails on main as described above)
CI: Pending
Ready for peer review: No
```

*Update 2026-12-07 (Asia/Singapore):* CI finished on every PR head on 2026-12-05, after this record was written, and passed, using the workflow's API 33 emulator. At the top of the stack, `1345c2f2`, [Android CI](https://github.com/Axfff/Vibe-Player/actions/runs/47511416042) ran:

- JVM: 136 tests, 0 failures.
- Device: 152 tests, 0 failures, 5 optional model/reference tests skipped. `PhotoUiTest.sourceUiShowsUncertainCountKeepsBindingsOnCancellationAndRecreation` passed there.
- The full `coverage.py report`: Android 3554/4130 = 86.05%, backend 954/992, web 812/825 (gate 80%).

Each PR links its own run. After the merges, two push runs failed once each, in tests this stack does not change:

- `PlaylistLibraryRegressionTest.rg06_successfulEmptyScanPreservesMembershipAndManagement` failed on `15777dc8`, #103's merge commit, which has the same tree as its head ([run](https://github.com/Axfff/Vibe-Player/actions/runs/47672636899)).
- `RaptorFinalUiTest.normalEntryPhotosRetryAndMetadataFallback` failed on `main` `01ed74d3` ([run](https://github.com/Axfff/Vibe-Player/actions/runs/47671704202)).

The combined build with Raptor Radio and Discovery is recorded in [#116](https://github.com/Axfff/Vibe-Player/pull/116), its [CI run](https://github.com/Axfff/Vibe-Player/actions/runs/47667048399) and its [integration evidence](../testing/discovery-ui-raptor-integration.md). Still not run: a TalkBack session, a right-to-left device and any physical phone or tablet. The block above is kept as found. For the committed stack it now reads:

```text
Technical review: Pass (unchanged; see the block above)
Tests: Passed (CI on API 33 at every PR head, 0 failures; the local API 37 result above is kept as found)
CI: Passed (Android CI and PR integration at every PR head, 2026-12-05)
Ready for peer review: Yes
```

## Merging with PR #70

*Update 2026-12-07 (Asia/Singapore):* PR #70 was merged on 2026-12-06 into `fix/cover-review-main-20261112` after that branch had already reached `main` through [#61](https://github.com/Axfff/Vibe-Player/pull/61). Its changes (`e8488df8`) are therefore not on `main` and need a new PR onto `main`. A trial merge of `e8488df8` into `main` `01ed74d3` (`git merge-tree`) conflicts in the five files listed below and in two more. Neither of the two comes from this stack:

- `LibraryActionsFragment.kt`, imports (from Raptor Radio's library entry, `e7dea534`, which reached `main` through #116): keep the `RaptorRadioActivity` import and drop the `MainActivity` import, which nothing uses once the Playlists listener merges out.
- `PlaylistsDialogFragment.kt`, playlist deletion (from Discovery, #97): both sides run the same photo and cover cleanup. PR #70 moves it into `cleanupPlaylistArtwork`, which its new `PlaylistsFragment` also calls, while `main`'s inline copy names the items that failed. Take PR #70's call. To keep `main`'s message, have the helper report the failed items with `photo_playlist_cleanup_failed`.

In step 1, "this branch" is now `main`. Its side of the hunk holds only the `HorizontalScrollView` attributes. The `library_raptor_radio` pill merges outside the markers, after `library_open_playlists`: keep it when you delete that element. Raptor Radio then becomes the first pill, so drop its `android:layout_marginStart="8dp"`, which the Playlists pill did not have. For step 4, regenerate the manifest after committing the merge and commit it on its own, as PR #70 did in `e8488df8`. A manifest written before the merge commit lacks PR #70's commits in `source_commits`, and CI's `coverage.py scope` check then fails.

[PR #70](https://github.com/Axfff/Vibe-Player/pull/70) removes the Playlists pill and the mini-player Playlists button, both restyled here. A three-way merge reports conflicts in `library_actions.xml`, the three `player_controls_panel.xml` files and `docs/testing/coverage-scope.json`.

1. In `library_actions.xml`, keep this branch's side of the marked hunk, then delete the `library_open_playlists` element by hand. It merges outside the markers and references a string PR #70 deletes.
2. In the three `player_controls_panel.xml` hunks, take PR #70's side (the deletion).
3. In `layout-land/player_controls_panel.xml`, check the tab count against `tabMinWidth`: with six tabs the landscape strip scrolls on phones narrower than 864dp, by design.
4. Regenerate `docs/testing/coverage-scope.json` with `python scripts/coverage/coverage.py scope --write`.

`LibraryChromeTest` finds the shortcuts and mini-player controls through their containers and asserts each has a click listener, so it compiles on both sides and fails if a removed control is left behind without one.

## Next

*Update 2026-12-07 (Asia/Singapore):* the earlier step to run the suite on the workflow's API 33 emulator and in CI is done; see [Verification](#verification). Its TalkBack session is now step 2.

1. File the Story as a GitHub Issue with the [Story form](../../.github/ISSUE_TEMPLATE/user_story.yml). Add what the draft lacks: Supporting Requirements with SR IDs for the AC to reference, a Reviewer and a Sprint. Use estimate "Not recorded before work". Link it from the nine stacked PRs, [#110](https://github.com/Axfff/Vibe-Player/pull/110) and [#116](https://github.com/Axfff/Vibe-Player/pull/116). Record there the team's decision on the three *proposed* behaviours, which are on `main` since 2026-12-07.
2. Do one TalkBack session over the library, Now Playing and Settings. Check one right-to-left language on a device by choosing Arabic or Persian with the Language button in the Settings toolbar: since #97 the app uses English unless a language is chosen there, whatever the system locale.
3. Move the remaining raw-accent text to the readable accent: library tabs' sort menus, playback speed menu, Now Playing drag values, equalizer value outlines and focused text-field labels. Apply the same row, header, button and accent-text roles to Discovery, on `main` from #97, and to the playlist page once PR #70's changes reach `main`.
