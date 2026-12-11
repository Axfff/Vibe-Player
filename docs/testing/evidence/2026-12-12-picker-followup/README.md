# Populated DocumentsUI follow-up — 12 December 2026

Scope: share the corrected real DocumentsUI folder driver between the Raptor and
shared song/album photo acceptance tests. This follows the [recorded finding in
#127](https://github.com/Axfff/Vibe-Player/issues/127#issuecomment-7630057251).

Implemented: #129 exposed three reproducible driver failures on a populated
picker: a folder hidden by the toolbar, scrolling the wrong container, and a
coordinate selecting a different recycled row. The common helper now scrolls the
actual directory list, checks the refreshed row against the usable viewport,
clicks the exact folder node, and verifies its name before the separate real
consent action. Source commits `3a793649` and `2928c9be` were cherry-picked with
provenance; `5cd4438e` also uses that helper in SharedSongPhotosDeviceTest.

The [source evidence](https://github.com/Axfff/Vibe-Player/blob/ed6a35c1a617e5ddf77c14b0ce3297c4f1e1f86e/docs/testing/evidence/2026-12-12-raptor-theme/README.md)
retains all failed runs, intermediate repair failures, exact replay and final
source-branch verification. They have not been relabelled as passes. Only the
picker driver changes here; production code, the 137-file coverage manifest,
photo progression, permission, playback, metadata and geometry assertions are
unchanged from `b3d216d4`. No app/provider state or retained directories were
cleared to make a test pass.

Verified at test head `5cd4438ea7065df478a1e41a289ca89a0fa1f042`:

- Pinned local test APK build passed. The installed integrated application is
  unchanged from the previously built APK; its SHA-256 is recorded in
  [local-verification.json](local-verification.json).
- API 33, 360x800dp: [six tests passed in 74.527s](shared-final-device.txt):
  SharedSongPhotosDeviceTest (2), RaptorFinalUiTest (2),
  RaptorPhotoActionsDeviceTest (1), and the standalone Raptor dialog contrast
  regression (1).
- API 33, 320x640dp: [both shared-photo tests passed in 48.855s](shared-small-screen.txt).
  This checks ordered song/album union, real folder consent, natural rotation,
  pause/seek, same-player edits and the drawn Raptor window with Jump rightmost.
- Screens below were pulled after these runs and inspected. The solid green and
  red images are intentionally generated test fixtures that make song/album
  identity unambiguous. In the 320dp image, the playback-mode collision countdown
  is expected and the temporarily disabled Jump remains fully visible.

| Runtime evidence | Image |
| --- | --- |
| Raptor fifth photo, original colors | [360dp](screens/photos-5-of-5-360.png) |
| No photos; actual fixture album name `A` with companion | [360dp](screens/no-photos-real-album-360.png) |
| Shared song photo in player | [360dp](screens/shared-player-song-photo-360.png) |
| Shared album photo in player | [360dp](screens/shared-player-album-photo-360.png) |
| Same collection in Raptor, short window | [320dp](screens/shared-raptor-same-photos-320.png) |
| Real-model recommendations, readable actions | [360dp](screens/phone-ai-recommendations-360.png) |

The [previous integration evidence](../2026-12-11-shared-photo-ui/README.md) and
its 675-pass full CI certify `b3d216d4`, not this later test-driver candidate.
Fresh current-head full CI and raw-report audit are recorded in the PR Review
after execution. No physical phone was connected; audible output and a fresh
model download are not claimed. Local AI checks used the installed models.

Contribution: Shiyuan LIN / @CroissantXinny owns the requested integration;
Codex performed this implementation and verification. Existing authors and
Reviews remain intact. This record does not claim teammate approval.
