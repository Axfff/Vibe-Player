# Cover recovery with missing metadata — November 30, 2026

Scope: [PR #61's remaining P2](https://github.com/Axfff/Vibe-Player/pull/61#discussion_r4597438107), supporting [Story #40](https://github.com/Axfff/Vibe-Player/issues/40). The dated pre-work plan and estimate are on that Story. Codex implemented and tested this repair using CroissantXinny's account at the user's request; this report supplies no human approval or acceptance. The [November 15 results](pr61-interrupted-save-2026-11-15.md) retain their original revision and limitations.

## Decision and implementation

Missing metadata previously became an empty collection, and Moshi's constructor defaults also accepted `{}` and `{"schemaVersion":1}`. Startup recovery could consequently delete every recognized image. The persisted collection now requires both `schemaVersion` and `covers`; recovery and metadata mutation require a valid, explicitly persisted collection. Read-only lookup still permits a fresh installation to have no cover without writing metadata.

Before a first image write, the importer durably writes a complete empty collection only when the private root is absent or contains only empty, direct album/playlist directories. Existing files, unknown/nested directories, redirected directories or an unenumerable root cannot authorize initialization. This prevents missing metadata from being overwritten around existing images. An explicitly persisted empty collection still authorizes orphan cleanup.

The empty record precedes image creation, so an interruption before the first image's metadata commit remains recoverable. Failed initialization creates no image. Existing serialization across repository instances, referenced/legacy-copy preservation and conservative filename rules remain in place. This is an in-process storage protocol, not a multi-process or physical power-loss guarantee.

Latest main `fcd113351a306915087aa3550cad68b7663ac57a` was merged into the existing PR lineage as `88f4e897`; the sole merge conflict was the generated coverage inventory, regenerated from the combined source. Production and direct tests are commit **`9e2c61edb6f4f56d2458904e68c0463beb02ffc6`**. Original worktrees and shared history were preserved.

## Verification performed

- Before the fix, both new JVM regressions failed against the integrated old implementation: missing metadata authorized recovery, and incomplete collections were accepted. The two failures are retained in the local verification receipt.
- After the fix, **144 JVM tests passed**, zero failures/errors/skips; debug app and Android-test APKs built successfully with JDK 17.0.20.1, Gradle 8.0, AGP 8.0.2, Kotlin 1.8.21 and SDK 33.
- **30 Android cover tests passed** in 27.283 seconds on disposable `emulator-5554`, API 33, x86_64, `ranchu`. The local-only package suffix `.cover.recovery.debug` isolates this installation from the existing Raptor app. CI uses the repository's normal `.debug` package. No personal phone was changed or tested.
- The storage regressions exercise null/missing metadata, missing required JSON fields, null `covers`, invalid JSON and thrown reads, preserving bytes on reopen/save/remove and retrying after valid metadata returns. A real malformed Android SharedPreferences XML file produces a missing key; the production repository preserves both files and the damaged XML until explicitly restored in the test.
- Controls cover an explicitly stored empty collection, interruption before/after the first image metadata commit, rejected initialization and retry, ordinary replacement/removal interruption, migration, concurrent reopen, symlinks and directory boundaries. Interruption is an injected escaping `Error` at commit boundaries with real private image files, not an actual process kill.
- Existing Android UI tests also execute crop/save, square crop export, refreshed artwork, fallback and default restoration. Their picker-return boundary is simulated as documented in the tests; no new manual system-picker or human listening claim is made.
- **13 integration/workflow checks and 12 coverage-contract checks passed** locally. The regenerated cumulative scope includes all **87 production files**, retaining the original baseline and separate 80% module gates. `git diff --check` passed.

Commands (from repository root; the cache init and isolated package override are local verification configuration):

```text
project/gradlew.bat -p project --offline --no-daemon --console=plain -I <local-cache-init> :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest
python scripts/test_pr_integration.py
python scripts/test_coverage_contract.py
python scripts/coverage/coverage.py scope
adb -s emulator-5554 install -r -g <isolated-app-debug.apk>
adb -s emulator-5554 install -r -g <isolated-app-debug-androidTest.apk>
adb -s emulator-5554 shell am instrument -w -r -e package com.iven.musicplayergo.covers com.iven.musicplayergo.cover.recovery.debug.test/androidx.test.runner.AndroidJUnitRunner
```

| Locally executed artifact | SHA-256 |
| --- | --- |
| Isolated debug app | `e2a332e42b564328445a6caac2a218eb136fa6be3b6d566a4e3f7350ef1513a2` |
| Isolated Android tests | `a45919b68ecac5b86618077e80f98b6134401a2f03477c3c71aa15f431a1d9d3` |

Full exact-head CI, original report audit and the new COMMENT Review are recorded on [PR #61](https://github.com/Axfff/Vibe-Player/pull/61). Local results above do not substitute for those checks or non-author human review. Original Story checkboxes, historical Review submissions and release tags remain unchanged.

## Migration follow-up — final tested production revision

While reviewing the same failure boundary, an additional Android regression demonstrated that an incomplete destination document could remove a valid legacy metadata copy before repository validation ran. This test failed at the previous revision; the failure is retained with the local verification receipts. The initial candidate's [full CI](https://github.com/Axfff/Vibe-Player/actions/runs/46443636723) passed, but does not certify this newly tested boundary or the final revision.

Commit **`3ef91522d5ff2eb4a98e8c499b0a58743bb55b06`** validates the destination through the existing read-only repository snapshot before deleting a legacy key. Invalid/incomplete destination metadata leaves both copies and image bytes untouched. Repairing the destination permits normal migration; an explicitly stored empty destination still removes stale legacy data so deleted covers do not return. No duplicate metadata-validation rules were introduced.

Rebuilt both APKs and reran all **144 JVM tests** and all **31 Android cover tests** on the same isolated API 33 emulator installation: zero failures/errors/skips. The Android package run completed in **18.492 seconds**, including five invalid-destination variants and successful migration after repair. The unchanged 25 process checks remain applicable; the 87-file coverage scope was regenerated and validated for this final production source. Full CI must pass again on the updated PR head.

Final locally executed APK SHA-256 values supersede the earlier artifacts for this revision:

| Artifact | SHA-256 |
| --- | --- |
| Isolated debug app | `5599b8b4ce3beca5148bf1634f7f4e5ce2cb1b80564ecf4f2a9347bfd5cf3ac9` |
| Isolated Android tests | `3ac42b8b673ec7e045a41fdea8e2bfd583ed74cd5d9030635dfaea117b425fb9` |
