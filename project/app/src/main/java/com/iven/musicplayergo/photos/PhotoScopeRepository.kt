package com.iven.musicplayergo.photos

import com.iven.musicplayergo.R
import com.iven.musicplayergo.preferences.UiText
import com.iven.musicplayergo.covers.CoverTarget
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import java.util.UUID

enum class PhotoSourceKind { SELECTED, DIRECTORY }
@JsonClass(generateAdapter = true)
data class ScopedPhoto(val id: String, val uri: String)
@JsonClass(generateAdapter = true)
data class PhotoSource(val id: String, val name: String, val kind: PhotoSourceKind,
    val uris: List<String>, val recursive: Boolean = false) {
    /** Old generated labels are displayed in the current locale without rewriting stored records. */
    fun displayName(): UiText = when (name) {
        "Photo folder", "\u7167\u7247\u6587\u4ef6\u5939" -> UiText.of(R.string.photo_folder_name)
        "Selected photos", "\u5df2\u9009\u7167\u7247\u7ec4" -> UiText.of(R.string.photo_group_name)
        else -> UiText.Literal(name)
    }
}
@JsonClass(generateAdapter = true)
data class PhotoScope(val key: String, val identity: String, val revision: Long = 0,
    val sources: List<String> = emptyList(), val excluded: List<String> = emptyList(), val featured: String? = null)
@JsonClass(generateAdapter = true)
data class PhotoScopeCollection(val schemaVersion: Int = 1,
    val sources: List<PhotoSource> = emptyList(), val scopes: List<PhotoScope> = emptyList())
data class PhotoRequest(val key: String, val identity: String, val revision: Long, val requestId: String = UUID.randomUUID().toString())
interface PhotoScopeStorage { fun read(): String?; fun write(value: String) }
open class PhotoScopeException(message: String) : IllegalStateException(message)
class PhotoScopeIdentityChanged(val previous: PhotoScope) : PhotoScopeException("Album identity changed. Rebind the photo sources.")

/** No global candidate query exists. Each operation starts with one stable target. */
class PhotoScopeRepository(private val storage: PhotoScopeStorage, private val invalidateFeatures: () -> Unit = {}) {
    @Synchronized fun feature(target: CoverTarget, request: PhotoRequest, photoId: String) {
        require(photoId.matches(Regex("[0-9a-f]{64}")))
        validate(target, request)
        val scope = snapshot(target).first
        val state = read()
        write(state, scope.copy(featured = photoId, revision = scope.revision + 1))
    }
    private val adapter = Moshi.Builder().build().adapter(PhotoScopeCollection::class.java)
    private fun read(): PhotoScopeCollection = try {
        val state = storage.read()?.let { adapter.fromJson(it) ?: error("invalid") } ?: PhotoScopeCollection()
        require(state.schemaVersion == 1 && state.scopes.map { it.key }.distinct().size == state.scopes.size)
        require(state.sources.map { it.id }.distinct().size == state.sources.size)
        require(state.scopes.all { scope -> scope.revision >= 0 && scope.sources.all { id -> state.sources.any { it.id == id } } })
        state
    } catch (_: Exception) { throw PhotoScopeException("Cannot read photo sources. Existing records are retained.") }
    private fun identity(target: CoverTarget): String = when (target) {
        is CoverTarget.Playlist -> target.storageKey
        is CoverTarget.Track -> target.uri
        is CoverTarget.Album -> adapterIdentity(target.artistSnapshot, target.albumTitleSnapshot)
    }
    private fun adapterIdentity(artist: String?, title: String?) = "${artist?.length ?: -1}:$artist:${title?.length ?: -1}:$title"
    private fun scope(state: PhotoScopeCollection, target: CoverTarget): PhotoScope {
        require(target.isValid())
        val existing = state.scopes.firstOrNull { it.key == target.storageKey }
        if (existing != null && existing.identity != identity(target)) throw PhotoScopeIdentityChanged(existing)
        return existing ?: PhotoScope(target.storageKey, identity(target))
    }
    @Synchronized fun snapshot(target: CoverTarget): Pair<PhotoScope, List<PhotoSource>> {
        val state = read(); val scope = scope(state, target)
        return scope to state.sources.filter { it.id in scope.sources }
    }
    @Synchronized fun request(target: CoverTarget): PhotoRequest = snapshot(target).first.let {
        PhotoRequest(it.key, it.identity, it.revision)
    }
    @Synchronized fun validate(target: CoverTarget, request: PhotoRequest) {
        val current = snapshot(target).first
        if (request.key != current.key || request.identity != current.identity || request.revision != current.revision)
            throw PhotoScopeException("Photo scope changed. Retry the operation.")
    }
    private fun write(state: PhotoScopeCollection, updated: PhotoScope) {
        val scopes = state.scopes.filterNot { it.key == updated.key } + updated
        val referenced = scopes.flatMap { it.sources }.toSet()
        try { storage.write(adapter.toJson(state.copy(scopes = scopes, sources = state.sources.filter { it.id in referenced }))); invalidateFeatures() }
        catch (_: Exception) { throw PhotoScopeException("Cannot save photo sources. Original scope retained.") }
    }
    @Synchronized fun attach(target: CoverTarget, request: PhotoRequest, source: PhotoSource) {
        validate(target, request)
        require(source.uris.isNotEmpty() && source.uris.size <= 500 && source.uris.all { it.startsWith("content://") })
        require(source.kind != PhotoSourceKind.DIRECTORY || source.uris.size == 1)
        val state = read(); val scope = scope(state, target)
        require(source.id in scope.sources || scope.sources.size < 20) { "At most 20 sources per target" }
        val existing = state.sources.firstOrNull { it.id == source.id }
        require(existing == null || existing == source)
        write(state.copy(sources = state.sources.filterNot { it.id == source.id } + source.copy(uris = source.uris.distinct())),
            scope.copy(revision = scope.revision + 1, sources = (scope.sources + source.id).distinct()))
    }
    @Synchronized fun remove(target: CoverTarget, sourceId: String) {
        val state = read(); val scope = scope(state, target)
        write(state, scope.copy(revision = scope.revision + 1, sources = scope.sources - sourceId))
    }
    @Synchronized fun exclude(target: CoverTarget, photoId: String) {
        val state = read(); val scope = scope(state, target)
        write(state, scope.copy(revision = scope.revision + 1, excluded = (scope.excluded + photoId).distinct()))
    }
    @Synchronized fun refresh(target: CoverTarget, restoreExcluded: Boolean = false) {
        val state = read(); val scope = scope(state, target)
        write(state, scope.copy(revision = scope.revision + 1, excluded = if (restoreExcluded) emptyList() else scope.excluded))
    }
    @Synchronized fun deleteTarget(target: CoverTarget) {
        val state = read(); val scope = scope(state, target)
        // Keep the revision tombstone: a delayed callback must never revive an old scope.
        write(state, scope.copy(revision = scope.revision + 1, sources = emptyList(), excluded = emptyList()))
    }
    @Synchronized fun shareableSources(): List<PhotoSource> = read().sources
    /** Explicitly confirmed empty rebind. Never inherit the old album's grants or
     * reset its revision: callbacks from either identity must remain stale. */
    @Synchronized fun rebindAlbum(target: CoverTarget.Album, previous: PhotoScope) {
        require(target.isValid())
        val state = read()
        val current = state.scopes.firstOrNull { it.key == target.storageKey }
        check(current == previous && previous.identity != identity(target)) { "Source changed. Reopen and confirm." }
        write(state, previous.copy(identity=identity(target), revision=previous.revision + 1, sources=emptyList(), excluded=emptyList()))
    }
    @Synchronized fun <T> guarded(target: CoverTarget, request: PhotoRequest, action: () -> T): T {
        validate(target, request)
        return action()
    }
}

/** Both cleanup operations are attempted after playlist deletion. Partial failure
 * is reported; it cannot undo an already committed playlist deletion. */
internal fun cleanupDeletedPlaylistPhotos(removeScope: () -> Unit, removeCover: () -> Unit): List<UiText> {
    val failed = mutableListOf<UiText>()
    for ((label, action) in listOf(UiText.of(R.string.photo_sources_label) to removeScope, UiText.of(R.string.photo_cover_label) to removeCover)) {
        try { action() }
        catch (e: java.util.concurrent.CancellationException) { throw e }
        catch (_: Exception) { failed += label }
    }
    return failed
}
