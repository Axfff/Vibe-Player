package com.iven.musicplayergo.covers

import com.squareup.moshi.Moshi

interface CoverRecordStorage {
    fun read(): String?
    fun write(json: String): Boolean
}

/** Pure Kotlin metadata repository. Image files are committed separately by the Android importer. */
class CoverRecordRepository(
    private val storage: CoverRecordStorage,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private val adapter = Moshi.Builder().build().adapter(CustomCoverCollection::class.java)

    /** Recovery must use the whole validated document, never treat a read failure as no covers. */
    @Synchronized
    internal fun allCovers(): CoverResult<List<CustomCover>> =
        withCollection { CoverResult.Success(it.covers.toList()) }

    /** Caller must establish that no existing files need protection before initializing. */
    @Synchronized
    internal fun prepareForWrite(allowInitialization: Boolean): CoverResult<List<CustomCover>> =
        when (val snapshot = readCollection()) {
            is CoverResult.Failure -> snapshot
            is CoverResult.Success -> {
                val collection = snapshot.value
                when {
                    collection != null -> CoverResult.Success(collection.covers.toList())
                    allowInitialization -> persist(CustomCoverCollection(1, emptyList()), emptyList())
                    else -> failure(CoverError.STORAGE_READ_FAILED)
                }
            }
        }

    @Synchronized
    fun getCover(target: CoverTarget): CoverResult<CustomCover?> {
        if (!target.isValid()) return failure(CoverError.INVALID_TARGET)
        return withCollection(allowMissing = true) { collection ->
            CoverResult.Success(collection.covers.find { it.key() == target.storageKey })
        }
    }

    @Synchronized
    fun hasCover(target: CoverTarget): Boolean =
        (getCover(target) as? CoverResult.Success)?.value != null

    @Synchronized
    fun putCover(
        target: CoverTarget,
        localFileName: String,
        source: CoverSource
    ): CoverResult<CustomCover> {
        if (!target.isValid()) return failure(CoverError.INVALID_TARGET)
        if (!isSafeFileName(localFileName)) return failure(CoverError.STORAGE_WRITE_FAILED)
        return withCollection { collection ->
            val previous = collection.covers.find { it.key() == target.storageKey }
            val now = clock()
            if (now < 0) return@withCollection failure(CoverError.STORAGE_WRITE_FAILED)
            val cover = target.toRecord(
                localFileName = localFileName,
                source = source,
                createdAt = previous?.createdAtEpochMs ?: now,
                updatedAt = maxOf(now, previous?.updatedAtEpochMs ?: now)
            )
            val updated = collection.copy(
                covers = collection.covers.filterNot { it.key() == target.storageKey } + cover
            )
            persist(updated, cover)
        }
    }

    @Synchronized
    fun removeCover(target: CoverTarget): CoverResult<CustomCover> {
        if (!target.isValid()) return failure(CoverError.INVALID_TARGET)
        return withCollection { collection ->
            val existing = collection.covers.find { it.key() == target.storageKey }
                ?: return@withCollection failure(CoverError.COVER_NOT_FOUND)
            persist(collection.copy(covers = collection.covers - existing), existing)
        }
    }

    private fun readCollection(): CoverResult<CustomCoverCollection?> {
        return try {
            val json = storage.read() ?: return CoverResult.Success(null)
            val decoded = adapter.fromJson(json)
            if (decoded == null || !isValid(decoded)) return failure(CoverError.STORAGE_READ_FAILED)
            CoverResult.Success(decoded)
        } catch (_: Exception) {
            failure(CoverError.STORAGE_READ_FAILED)
        }
    }

    private fun <T> withCollection(
        allowMissing: Boolean = false,
        action: (CustomCoverCollection) -> CoverResult<T>
    ): CoverResult<T> {
        return when (val snapshot = readCollection()) {
            is CoverResult.Failure -> snapshot
            is CoverResult.Success -> {
                val collection = snapshot.value ?: if (allowMissing) CustomCoverCollection(1, emptyList())
                    else return failure(CoverError.STORAGE_READ_FAILED)
                action(collection)
            }
        }
    }

    private fun <T> persist(collection: CustomCoverCollection, value: T): CoverResult<T> = try {
        if (storage.write(adapter.toJson(collection))) CoverResult.Success(value)
        else failure(CoverError.STORAGE_WRITE_FAILED)
    } catch (_: Exception) {
        failure(CoverError.STORAGE_WRITE_FAILED)
    }

    private fun isValid(collection: CustomCoverCollection): Boolean {
        if (collection.schemaVersion != 1) return false
        if (collection.covers.map { it.key() }.distinct().size != collection.covers.size) return false
        return collection.covers.all { record ->
            record.schemaVersion == 1 && record.targetId.isNotBlank() &&
                isSafeFileName(record.localFileName) && record.createdAtEpochMs >= 0 &&
                record.updatedAtEpochMs >= record.createdAtEpochMs && when (record.targetType) {
                    CoverTargetType.ALBUM -> record.targetId.toLongOrNull()?.let { it > 0 } == true
                    CoverTargetType.PLAYLIST -> CoverTarget.Playlist(record.targetId).isValid()
                    CoverTargetType.TRACK -> record.targetId.matches(Regex("[0-9a-f]{64}"))
                }
        }
    }

    private fun isSafeFileName(value: String): Boolean =
        value.isNotBlank() && value == java.io.File(value).name &&
            !value.contains('/') && !value.contains('\\') && value.length <= 128

    private fun CustomCover.key() = when (targetType) {
        CoverTargetType.ALBUM -> "album:$targetId"
        CoverTargetType.PLAYLIST -> "playlist:$targetId"
        CoverTargetType.TRACK -> "track:$targetId"
    }

    private fun CoverTarget.toRecord(
        localFileName: String,
        source: CoverSource,
        createdAt: Long,
        updatedAt: Long
    ) = when (this) {
        is CoverTarget.Track -> CustomCover(targetType = CoverTargetType.TRACK, targetId = id,
            localFileName = localFileName, source = source, createdAtEpochMs = createdAt, updatedAtEpochMs = updatedAt)
        is CoverTarget.Album -> CustomCover(
            targetType = CoverTargetType.ALBUM,
            targetId = albumId.toString(),
            localFileName = localFileName,
            source = source,
            createdAtEpochMs = createdAt,
            updatedAtEpochMs = updatedAt,
            artistSnapshot = artistSnapshot,
            albumTitleSnapshot = albumTitleSnapshot
        )
        is CoverTarget.Playlist -> CustomCover(
            targetType = CoverTargetType.PLAYLIST,
            targetId = playlistId,
            localFileName = localFileName,
            source = source,
            createdAtEpochMs = createdAt,
            updatedAtEpochMs = updatedAt
        )
    }

    private fun <T> failure(error: CoverError): CoverResult<T> = CoverResult.Failure(error)
}

