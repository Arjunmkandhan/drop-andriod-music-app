package com.example.musicplayer.data.local

import kotlinx.coroutines.sync.Mutex
import android.content.Context
import com.example.musicplayer.data.local.dao.MediaDao
import com.example.musicplayer.data.local.entity.MediaItemEntity
import com.example.musicplayer.data.local.entity.MediaItemModel
import com.example.musicplayer.data.local.entity.toModel
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers

/**
 * Single source of truth for the local media library.
 *
 * Filesystem discovery is reconciled with Room incrementally: metadata extraction only runs for
 * files whose size or modification time has changed, keeping later rescans fast.
 */
class MediaLibraryRepository(
    private val mediaDao: MediaDao,
    private val storageScanner: StorageScanner,
) {
    data class ScanSummary(
        val accessGranted: Boolean,
        val discoveredCount: Int,
        val updatedCount: Int,
        val removedCount: Int,
        val alreadyRunning: Boolean = false,
    )

    private val refreshMutex = Mutex()

    val mediaItems: Flow<List<MediaItemModel>> = mediaDao.observeAll().map { items ->
        items.map(MediaItemEntity::toModel)
    }

    val folders: Flow<List<String>> = mediaDao.observeFolders()

    fun mediaInFolder(folderPath: String): Flow<List<MediaItemModel>> =
        mediaDao.observeByFolder(folderPath).map { items -> items.map(MediaItemEntity::toModel) }

    fun search(query: String): Flow<List<MediaItemModel>> =
        mediaDao.search(query.trim()).map { items -> items.map(MediaItemEntity::toModel) }

    /** Scans storage on IO and writes the resulting incremental diff to Room. */
    suspend fun refreshLibrary(): ScanSummary {
        if (!refreshMutex.tryLock()) {
            return ScanSummary(true, 0, 0, 0, alreadyRunning = true)
        }
        return try {
            withContext(Dispatchers.IO) {
        val access = storageScanner.storageAccess()
        if (!access.canScan) {
            return@withContext ScanSummary(
                accessGranted = false,
                discoveredCount = 0,
                updatedCount = 0,
                removedCount = 0,
            )
        }

        val discovered = storageScanner.discoverFiles()
        val existingByPath = mediaDao.getAll().associateBy(MediaItemEntity::filePath)
        val discoveredPaths = discovered.mapTo(mutableSetOf()) { it.file.absolutePath }
        val changed = discovered.filter { candidate ->
            val current = existingByPath[candidate.file.absolutePath]
            current == null ||
                current.sizeBytes != candidate.sizeBytes ||
                current.dateAddedSec != candidate.dateAddedSec ||
                current.mediaType != candidate.mediaType
        }

        val updatedItems = changed.map { candidate ->
            storageScanner.readMetadata(candidate, existingByPath[candidate.file.absolutePath]?.id ?: 0)
        }
        if (updatedItems.isNotEmpty()) mediaDao.upsertAll(updatedItems)

        val stalePaths = existingByPath.keys - discoveredPaths
        if (stalePaths.isNotEmpty()) mediaDao.deleteByPaths(stalePaths.toList())

        ScanSummary(
            accessGranted = true,
            discoveredCount = discovered.size,
            updatedCount = updatedItems.size,
            removedCount = stalePaths.size,
        )
            }
        } finally {
            refreshMutex.unlock()
        }
    }

    /** Adds an app-created download immediately, without waiting for the next full scan. */
    suspend fun insertDownloadedMedia(file: File): MediaItemModel? = withContext(Dispatchers.IO) {
        if (!file.isFile || !file.canRead()) return@withContext null
        val type = when (file.extension.lowercase()) {
            in AUDIO_EXTENSIONS -> com.example.musicplayer.data.local.entity.MediaType.AUDIO
            in VIDEO_EXTENSIONS -> com.example.musicplayer.data.local.entity.MediaType.VIDEO
            else -> return@withContext null
        }
        val candidate = StorageScanner.DiscoveredFile(
            file = file,
            mediaType = type,
            sizeBytes = file.length(),
            dateAddedSec = file.lastModified() / 1_000L,
        )
        val entity = storageScanner.readMetadata(candidate, mediaDao.findByPath(file.absolutePath)?.id ?: 0)
        val id = mediaDao.upsert(entity)
        entity.copy(id = if (entity.id == 0L) id else entity.id).toModel()
    }

    companion object {
        /** Factory used by activities, workers, and later dependency injection wiring. */
        fun create(context: Context): MediaLibraryRepository {
            val database = AppDatabase.getInstance(context)
            return MediaLibraryRepository(database.mediaDao(), StorageScanner(context.applicationContext))
        }

        private val AUDIO_EXTENSIONS = setOf("mp3", "flac", "m4a", "wav", "ogg", "opus", "aac", "wma")
        private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v")
    }
}
