# Raptor photo acceptance driver, 2026-12-11

Refs [#127](https://github.com/Axfff/Vibe-Player/issues/127), integrated into
[#123](https://github.com/Axfff/Vibe-Player/pull/123). The previous head
`854b0b51042cfbc15bc1472dc1beb8259b92bb9b` failed its
[complete CI](https://github.com/Axfff/Vibe-Player/actions/runs/48566012170/attempts/1)
at `RaptorFinalUiTest.normalEntryPhotosRetryAndMetadataFallback`: two cleared
checkpoints, photo 3/5, phase OVER. The independently audited
[raw reports](https://github.com/Axfff/Vibe-Player/actions/runs/48566012170/artifacts/16415838992)
contain 661 passes, one failure and five skips. The eight playback regressions
passed; this failure is separate from #119.

## Reproduction and correction

The photo test's input driver jumped when the next obstacle was at most 55 world
units away, sampled only when the integer score changed. A new test exercises
the actual production `RaptorRun`, with that same score-observation cadence and
repeating frame intervals `[1/90, 1/90, 1/30, 1/120, 1/30, 1/30]` seconds.

With the old 55-unit trigger, the Kotlin test on API 33 fails at **two cleared
checkpoints, time 5.8083334, player y 122.74499**: the dinosaur descends into the
third obstacle, whose width and height are both 32 units. The initial Android
runner output is retained in `old-driver-failure.txt`. The CI report did not log
its precise frame sequence, so this is a reproducible matching failure boundary,
not a claim that the CI renderer used that exact sequence.

`RaptorPhotoJumpDriver` moves the test's trigger to 45 units, centering the
crossing within the airborne interval. Both photo acceptance drivers use this
decision and still click the actual Jump button. Production physics, collisions,
music clocks, photo logic, controls and coverage policy are unchanged.

`RaptorPhotoJumpDriverTest` checks four actual crossings using this uneven frame
sequence and steady 30/60/120fps, for both the fallback course and measured-beat
course. To reproduce the retained failure, change only its helper threshold back
to 55, build/install the debug and Android-test APKs on a disposable API 33
emulator and run:

```text
adb -s <disposable-api33> shell am instrument -w -r -e class com.iven.musicplayergo.raptor.RaptorPhotoJumpDriverTest com.iven.musicplayergo.debug.test/androidx.test.runner.AndroidJUnitRunner
```

The normal-entry UI acceptance still requires ordered 1/5 through 5/5 after four
crossings, fixed geometry, a genuine later collision, retry to 1/5, unreadable
photos, and absent-photo fallback using real album metadata. Its failure must not
be waived or replaced by the simulation test. Current-head local and full CI
results are recorded in the PR Review and linked Actions artifacts.

## Retained picker setup failure

The first local six-test batch after the jump correction had five passes and one
folder-picker timeout, before gameplay (`picker-before-fix.txt`). DocumentsUI on
the populated, long-lived emulator retained the bottom-of-list position. The
captured directory view began at `RaptorPhotos_458677628400`, while the new owned
folder `RaptorPhotos_434804884700` sorts above it. The old helper only scrolled
forward. It now first scrolls the actual directory list back to its beginning,
then performs its bounded forward search and normal folder consent. Verification
uses the same populated device; no media or old directories are removed to make
the test pass. The issue comment records this additional finding before repair.

Codex performed the diagnosis and repair under Shiyuan LIN's continuing
authorization. Device execution uses the owned API 33 emulator, not a physical
phone or an audible-listening check. Human approval remains a GitHub Review.
