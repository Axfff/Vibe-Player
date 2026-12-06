# Automatic photo model preparation

Scope (2026-11-30): first-use verified downloads and an optional offline educational APK, following the user's approved proposal. Baseline `802d7636`; independent branch `feat/automatic-photo-model-setup`. Related #41 and #82. Main remains `fcd113351a306915087aa3550cad68b7663ac57a`; PR #82 remains open with its older head. No prior UI or beat worktree is modified.

Owner: user-directed, Codex-assisted implementation; team owner/reviewer/sprint to confirm. Estimate before implementation: 2 engineering hours assuming existing models, GitHub asset hosting and the existing Android toolchain. [Issue #89](https://github.com/Axfff/Vibe-Player/issues/89) records the story and AC. The GitHub connector returned HTTP 403; the authenticated GitHub CLI created the issue successfully.

AC: first recommendation prepares missing models, shows progress, asks before metered downloads, supports cancel/retry, validates exact bytes/hash, preserves active models and scoped photo grants, resumes recommendation and leaves Playback-mode audio running. A fresh offline APK can prepare without network. Installed valid models are reused.

Tasks: transport and verified installer integration; first-use UI; versioned model artifact/provenance/license notices; build both APKs and verify failure and fresh-install paths.

Decision: use the existing private atomic installer and immutable model hashes. Cancelled partial files are discarded; completed models are retained and skipped on retry. HTTPS redirects are bounded and cannot downgrade to HTTP. A network change to metered interrupts downloads unless explicitly accepted. Background/rotation behavior follows the existing fragment-scoped ViewModel; process death can restart unfinished files, not resume a byte range. No songs/photos are uploaded. All three models are hosted as a resource prerelease, not an application release. The unchanged MTG music files are mirrored with their attribution and CC BY-NC-SA license because the original hostname failed DNS resolution on both host and emulator during testing; original source URLs remain in metadata.

Build offline with `-PphotoModelsDir=/absolute/path/to/pinned/models`; the task verifies all three model hashes. Default builds never include weights. Preserve model license/attribution assets. The offline APK includes noncommercial CC BY-NC-SA music weights and is intended for educational demonstration; commercial distribution requires appropriate model rights or replacements.

## Implemented and verified

Production commit: `a14a85b6631d808d4d3a6e1b411455cce9597cb2`; final device test correction: `3fa256e3`. Code lives in the independent `Vibe-Player-model-setup` worktree. The prior UI and beats worktrees remain clean. No application release, merge or source-branch push was performed. The [model resource prerelease](https://github.com/Axfff/Vibe-Player/releases/tag/photo-models-v4) is published separately with all three exact model digests verified against GitHub's asset metadata; the application's latest release is unchanged.

Build uses the existing offline toolchain wrapper (`verification/raptor-ui-build/run.ps1` in the parent workspace), JDK 17, AGP 8.0.2, Kotlin 1.8.21 and SDK 33. Both deliverables use the existing `-PmodernOnnxPreview=true` option (ONNX Runtime 1.22.0, minimum API 24); this feature does not upgrade those versions. Commands passed:

```text
-PmodernOnnxPreview=true :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest
-PmodernOnnxPreview=true -PphotoModelsDir=<pinned local model directory> :app:assembleDebug
```

- JVM: **162 tests, zero failures/errors**. Reports retained under parent-workspace `verification/photo-model-setup/junit-results`.
- API 33 x86_64 emulator `emulator-5554`: **four PhotoModelSetupTest methods passed**, covering atomic replacement, malformed/truncated/oversized/unreadable inputs, cancellation, interrupted staging cleanup, picker cancellation and rotation.
- **Fresh online flow passed (133.463 seconds)** through normal Main → Raptor entry, real DocumentsUI selection of a folder containing five photos, 1/5–5/5 checkpoints, retry, rename, model download, metered confirmation, cancel/retry, hash-verified readiness, automatic real ONNX recommendation, featured-photo selection and return to the running game. No model files were manually supplied to this fresh store. Final run used direct public HTTPS connections, without a proxy.
- **Fresh offline flow passed (28.202 seconds)** with the bundled APK and an empty model store. Wi-Fi and mobile data were both `0`; Android reported `Active default network: none`. It exercised cancellation/retry and automatically produced a real recommendation. The test backs up/restores the existing model store and only runs its fresh-store path on a disposable emulator.
- Both flows check that the app never requests a playback pause during preparation/inference. The final online run's longest observed native excerpt-loop transition was **38 ms**. Native completion can precede its main-thread seek callback, so the test rejects app pauses immediately and bounds a native transition to two seconds instead of equating every instantaneous `MediaPlayer.isPlaying == false` with an app pause. These are player-state checks, not a claim of human listening.
- APK contents verified: default build contains **zero model weights**, offline build contains **all three exact matching hashes**, and both include attribution/license files. A missing offline model directory correctly fails `verifyOfflinePhotoModels` instead of silently creating an incomplete offline APK.

Earlier attempts are preserved: `online-device.log` and `online-device-final.log` failed on instantaneous native loop assertions; `online-device-v2.log` timed out after the upstream DNS failure. The automatic first-use handoff also received a self-review fix: the completed inspection job is cleared before publishing readiness so a LiveData observer can start preparation immediately. Accepted evidence is `online-device-accepted.log`, `offline-device.log`, `installer-device.log`, `offline-network-state.json`, and the final build logs under parent-workspace `verification/photo-model-setup/`.

The connected physical phone was **not available in this round** (ADB listed only the emulator). These new APKs were installed and tested on the emulator; the earlier physical-phone verification does not certify this new automatic setup flow.

## Deliverables

Parent-workspace directory: `output/photo-model-setup-20261130/`.

| APK | Bytes | SHA-256 |
| --- | ---: | --- |
| `VibePlayer-AI-auto-download-debug.apk` | 42,644,800 | `9178f0a48741c026c459700306fd415104ec585a686b8d34196d724c4d2fcc4f` |
| `VibePlayer-AI-offline-demo-debug.apk` | 161,863,711 | `6f021ba1393414ca007dc0cfb89a36ae487a89247b364d024ff56c0637d927bc` |

Both use package `com.iven.musicplayergo.raptor.finalui.debug` and the existing debug signing identity. They are alternative installations of the same app. Install with `adb -s <device> install -r <apk>` without clearing data. Open MPGO debug → Raptor Radio → tap the photo frame → AI 推荐照片. Existing valid models are reused; only missing/invalid files are prepared. Actual emulator captures include `automatic-download.png`, `online-ai-recommendations.png`, `online-photos-running.png`, `offline-model-preparation.png`, and `offline-ai-recommendations.png`.

Technical review: Pass (in-scope defects fixed).
Tests: Passed (targeted builds, 162 JVM tests, five distinct instrumentation methods / six accepted executions).
CI: Not run (whole-repository CI and the measured cumulative 80% gate remain unverified; inventory includes all 110 production files without new exclusions).
Ready for peer review: No (current-SHA full CI checks have not run).

Next: run branch CI before formal peer review; verify this new setup flow on a connected physical device. Neither prevents installing the provided debug APKs for local evaluation.
