# RG03 clock diagnosis, 2026-12-10

Refs [#119](https://github.com/Axfff/Vibe-Player/issues/119). Baseline main:
`d10fb2aa52cac26ef1ee3ac76dad37b91b4698e7`. Disposable emulator
`UiRaptor_Integration_API_33`, x86_64 API 33,
`google/sdk_gphone64_x86_64/emu64x:13/TE1A.240213.009/12342917:userdebug/dev-keys`.
JDK 17.0.20.1, Gradle 8.0, compile/target SDK 33. Host sound disabled; these
observations concern real MediaPlayer state/position, not audible verification.

## Retained failure and diagnosis

[#123 full CI](https://github.com/Axfff/Vibe-Player/actions/runs/48549226536/attempts/1)
failed the playing portrait/landscape regression with `before=7850, after=7475,
elapsed=1898` ms. The earlier #94 and #117 failures remain linked from #119.
No failure was dismissed or rewritten as a pass.

Temporary diagnostics sampled the actual player's position about every 40ms,
logged media-time discontinuities, player identity and application seek/reset/
source/release calls, and compared three trials with repeated rotation to three
without rotation. These are observation probes, not correctness tests; their
JUnit completion alone is not a playback pass.

- With the synthetic setup seek to 5000ms, non-rotating trials reported **42ms**
  and **39ms** backwards steps; a rotating trial reported **151ms** backwards.
  They occurred 1.62–1.89s after the seek, adjacent to a native media-clock
  discontinuity, after seek completion and without another application
  seek/reset/source/release call in that playback interval. The recorded player
  identity remained unchanged.
- With natural playback to the same 5000ms starting point, all six subsequent
  eight-second observation intervals had **no backwards sample**. Both sets
  used the same generated WAVs and production playback/lifecycle paths.
- This locally reproduces the clock-correction mechanism, not the exact 375ms
  historical CI jump. Historical runs alone cannot prove every underlying
  platform event. The correction removes the synthetic setup seek from the
  mid-song recreation test; it does not claim to repair Android's native clock.
- Android 13's [MediaPlayer implementation](https://android.googlesource.com/platform/frameworks/base/+/android-13.0.0_r1/media/java/android/media/MediaPlayer.java)
  constructs `getTimestamp()` from `getCurrentPosition()`, so the extra timestamp
  columns are diagnostic context, not an independent position oracle.

`clock-summary.json` recomputes minimum adjacent differences from the four raw
CSV files. Each minimum is `[position_delta_ms, elapsed_ms, sample_gap_ms]`;
elapsed time is relative to that trial's observation start. The column labelled
`orientation` uses application resources and is not proof of Activity recreation;
the permanent RG03 test separately checks new Activity identity and orientation.
The two `*-clock-calls.txt` files are tag-filtered raw logcat; no event values
were altered. SHA-256 values cover UTF-8 text normalized to LF line endings so
Windows checkout conversion does not invalidate them.

## Reproduction and final correction

For the observation probes only, use an isolated baseline checkout, apply
`diagnostic-holder.patch` with `git apply --unidiff-zero`, copy **one** of `PlaybackClockDiagnostic-seek.kt` or
`PlaybackClockDiagnostic-natural.kt` to the corresponding androidTest package as
`PlaybackClockDiagnosticTest.kt`, and build/install both debug APKs. Run:

```text
adb -s <disposable-api33> shell am instrument -w -r -e class com.iven.musicplayergo.regression.PlaybackClockDiagnosticTest com.iven.musicplayergo.debug.test/androidx.test.runner.AndroidJUnitRunner
```

Pull `clock-diagnostic-{true,false}.csv` or `clock-natural-{true,false}.csv` from
the debug app's external files directory and retain logcat. The diagnostic files
are archived here and are not in the shipped production or test source sets.
`diagnostic-apk-hashes.json` records the natural-observation stage's APKs; the
earlier seek probe's test APK hash was not separately captured.

The permanent change lets track A **actually play to 5 seconds** before rotating,
with a bounded 15s readiness wait. The 300ms backwards and elapsed+1000ms forward
bounds remain unchanged, as do same-player, track, paused rotation, background/
return and next-B checks. Three new negative-control tests invoke real rewind,
forward seek, player replacement and Pause operations; each must cause the
specific expected assertion to fail. Unexpected exceptions cannot pass them.

`natural-device.txt` records eight regression methods plus two observation
methods on the instrumented diagnostic build. Final clean-source build, repeat
checks and complete CI results belong to the current PR review and Actions
artifacts; do not substitute these exploratory observations for those checks.

Decision / owner: Shiyuan LIN authorized this follow-up; Codex inspected,
instrumented, implemented and ran the checks. No teammate approval is claimed.
