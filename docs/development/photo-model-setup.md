# Local model setup

The current experimental photo slot uses **tinyclip-atmospheres-v4.onnx** (159 MB); see the
[pinned artifact and preparation instructions](photo-scene-model.md). Existing
MobileNet, scenes-v2 and atmospheres-v3 imports show an update-required message; the music slots and saved
covers are retained. The earlier setup verification below used the original
MobileNet version and does not certify the new model's recommendation quality.

Entry: **选择封面 → 推荐设置**, or the same button in **推荐封面**. Available without granting a photo source first.

1. First recommendation automatically opens setup and downloads missing files (about 180 MB total). Metered networks require confirmation. The optional offline educational APK prepares bundled files without downloading. See [automatic setup / Issue #89](automatic-photo-model-setup.md).
2. **自动准备推荐功能** retries cancelled/failed preparation and keeps completed files. Manual imports remain available under **更多 → 推荐设置**. Filenames may differ; exact bytes and SHA-256 establish identity. Review source/license details under each model's **文件说明** button. The photo model is exported from pinned official TinyCLIP weights, not an upstream ONNX artifact.
3. Observe per-model validation and progress. Three ready models enable the complete music-to-photo flow. Manually choosing an atmosphere still requires the photo model. Missing or invalid models lead back to setup or manual cover selection.
4. First-use setup automatically returns to recommendations and continues analyzing the current song (or asks for a representative playlist track). Model readiness certifies the installed version, not the relevance of the resulting recommendations.

## Storage and recovery

- All three pinned versions are listed in `PhotoModel`. Music hashes are shared with `MoodAnalyzer`; photo hash is shared with `OnnxPhotoFeatureExtractor`. Weights stay outside Git and default APKs. Only builds with `-PphotoModelsDir=...` include the three verified models.
- Files are streamed on the I/O dispatcher into bounded private staging files. Exact size and digest are checked, data is synced, then `android.system.Os.rename` atomically replaces the destination on the same filesystem (API 21+). Wrong, truncated, oversized, unreadable or cancelled imports do not replace the existing model. No file is accepted based on its display name or MIME type.
- A process-wide mutex coordinates imports, inspection and cleanup. Staging files left by process death are removed during the next inspection. Existing models remain inspectable and import can be retried. Closing the setup screen requests cancellation; a commit already completed remains valid and is reflected by the next inspection.
- A fragment-scoped ViewModel preserves work and its result across rotation. The pending model role is saved while DocumentsUI is open. Source URI access is temporary; the app retains its own validated copy and does not persist file-selection grants or URI history.
- Storage is `no_backup/photo-models/`: shared by the app's playlists/albums, excluded from app backup, removed with app data/uninstall. Model setup neither changes photo scopes nor sets a cover. Importing a model never grants access to photographs.
- Progress cancellation is cooperative between reads. Some external document providers may delay opening/reading or closing a stream; an incomplete import remains inactive and bounded. Cloud-provider outages and actual API 21–23 runtime behavior remain separately unverified.

## Scope and licensing

Automatic setup adds network-state access to the existing Internet permission, without changing SDK/Gradle versions or coverage exclusions. The two MTG music models retain CC BY-NC-SA 4.0 terms. Their unmodified mirrors and the MIT-licensed TinyCLIP project export are available in the [model resource prerelease](https://github.com/Axfff/Vibe-Player/releases/tag/photo-models-v4). License text, attribution and provenance accompany the APK. Model redistribution and the optional bundled APK are for noncommercial educational use; commercial use requires appropriate music-model rights or replacements. The earlier MobileNet artifact retains its Apache 2.0 terms.

Installer regression tests use isolated tiny known byte sequences to verify atomic replacement and failures, not to claim model inference. Actual official-file imports and system-search behavior are recorded separately in the device verification report.
