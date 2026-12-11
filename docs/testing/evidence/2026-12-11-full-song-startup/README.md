# Standalone repeat acceptance readiness, 2026-12-11

Refs [#128](https://github.com/Axfff/Vibe-Player/issues/128), partial follow-up in
[#123](https://github.com/Axfff/Vibe-Player/pull/123). At head
`05783d21c98f6dabf6f499e75362623f1848f49a`,
[complete CI](https://github.com/Axfff/Vibe-Player/actions/runs/48763364690/attempts/1)
recorded 662 passes, one standalone-repeat timeout and five skips. The repaired
photo acceptance and RG03 guards passed. The failed assertion and
[raw reports](https://github.com/Axfff/Vibe-Player/actions/runs/48763364690/artifacts/16511849462)
remain retained; ZIP SHA-256 is
`d89b12f7ad173134c9076701eb4323dd329ed3e553c708966c6310385e8af11d`.

## Established observations and limits

Nine local probes on the owned x86_64 API 33 emulator used the same full-song UI
flow and bundled 22.368-second Afterglow source. They observed the original
sequence once, a near-end seek in the same main-thread callback as Start four
times, and actual native playback reaching 300ms before the near-end seek four
times. All nine start samples show **RUNNING while nativePlaying=false and
pendingRewind=true**. Logical game readiness therefore does not establish that
the asynchronous startup rewind/audio start has completed.

All nine probes observed the near-end position followed by real playing
positions between 100 and 1500ms, 603–709ms after the seek request. **None
reproduced the historical 30-second CI timeout.** These observations establish a
test-readiness gap, not the exact cause of that historical timeout or a repaired
native MediaPlayer defect. #128 stays open for the unresolved historical cause
and any recurrence. Do not treat this evidence as proof that the prior failure
was harmless.

The CSVs contain native position/playing state, wrapper playing state, pending
rewind, game phase/time and duration. `summary.json` verifies the observations and
SHA-256 of each UTF-8/LF CSV. The archived probe source is outside compiled source
sets. To reproduce it in an isolated checkout of the baseline above, replace only
the Android-test `RaptorFullSongDeviceTest.kt` with the archived probe, build and
install both debug APKs, then run with `-e loopProbe original`, `immediate` or
`ready` and the class name
`com.iven.musicplayergo.raptor.RaptorFullSongDeviceTest`. Pull the resulting
`full-song-loop-<mode>.csv` from the debug app's external files directory. Native
state logging can affect scheduling; the archived observations are not identical
to the uninstrumented CI execution.

## Test correction

The permanent acceptance now waits for the actual native player and wrapper to
be playing, with native position at least 500ms, before issuing the unchanged
duration-minus-500ms seek. It must observe the near-end position within five
seconds before waiting for the natural wrap. Thus a pre-seek low startup
position cannot falsely satisfy the loop condition. The 30-second wrap deadline
and 100–1500ms window are unchanged. Successful wrap also requires actual native
and wrapper playback, the same native player, and the original RUNNING check.
Timeouts now report the last native/displayed position, playback states, looping
flag, duration and game phase for a future diagnosis.

The full 72-second source, library entry, 49-second non-modulo clock and backward
seek assertions remain. Production playback, game code, source selection and
coverage policy are unchanged. Current-head builds, focused/repeat results and
complete CI belong to the PR Review and Actions reports; the probes are not
substitutes for those checks.

Codex collected the observations and refined the test under Shiyuan LIN's
continuing authorization. No physical-phone, audible-listening or teammate
approval result is claimed.
