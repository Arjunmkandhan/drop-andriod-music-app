package com.example.musicplayer.download

import androidx.room.withTransaction
import com.example.musicplayer.data.local.AppDatabase
import com.example.musicplayer.data.local.StorageScanner
import java.io.File

data class DynamicPlaylistArchiveStats(val archivedOccurrences: Int, val uniqueFiles: Int, val totalBytes: Long, val sharedFiles: Int, val missingFiles: Int, val storageAccessAvailable: Boolean)
data class DynamicPlaylistPurgeResult(val removedOccurrences: Int, val deletedFiles: Int, val detachedSharedFiles: Int, val failedFiles: Int)

/** Explicit cleanup; never deletes media outside the playlist directory or while another playlist references it. */
class DynamicPlaylistArchiveRepository(
    private val database: AppDatabase,
    private val storageScanner: StorageScanner,
    private val storageAccessOverride: StorageScanner.StorageAccess? = null,
) {
    private fun storageAccess() = storageAccessOverride ?: storageScanner.storageAccess()
    suspend fun preview(playlistId: Long): DynamicPlaylistArchiveStats {
        val access = storageAccess()
        val entries = database.dynamicPlaylistDao().getArchivedEntries(playlistId)
        val media = entries.mapNotNull { it.mediaId }.distinct().mapNotNull { database.mediaDao().findById(it) }
        val fullAccess = access.canScan && (storageAccessOverride != null || storageScanner.hasFullStorageAccess())
        var shared = 0
        var missing = 0
        media.forEach { item ->
            if (item.mediaType !in access.accessibleTypes) return@forEach
            if (database.dynamicPlaylistDao().countOtherActivePlaylistMappings(item.id, playlistId) > 0 ||
                database.mediaDao().countOrdinaryPlaylistReferences(item.id) > 0) shared++
            if (fullAccess) {
                val file = File(item.filePath)
                if (!file.exists() && nearestReadableAncestor(file) != null) missing++
            }
        }
        return DynamicPlaylistArchiveStats(entries.size, media.size, media.sumOf { it.sizeBytes.coerceAtLeast(0L) }, shared, missing, fullAccess)
    }

    /** Invoke only after explicit user confirmation. Each occurrence is isolated for retryable partial cleanup. */
    suspend fun purge(playlistId: Long): DynamicPlaylistPurgeResult {
        val playlist = database.dynamicPlaylistDao().getPlaylist(playlistId)
            ?: return DynamicPlaylistPurgeResult(0, 0, 0, 0)
        val access = storageAccess()
        val archived = database.dynamicPlaylistDao().getArchivedEntries(playlistId)
        if (storageAccessOverride == null && !storageScanner.hasFullStorageAccess()) {
            return DynamicPlaylistPurgeResult(0, 0, 0, archived.size)
        }
        var removed = 0; var deleted = 0; var detached = 0; var failed = 0
        for (entry in archived) {
            val mediaId = entry.mediaId
            if (mediaId == null) {
                removed += database.withTransaction {
                    val current = database.dynamicPlaylistDao().getEntry(entry.entryId)
                    if (current?.state == com.example.musicplayer.data.local.entity.DynamicPlaylistEntryState.ARCHIVED)
                        database.dynamicPlaylistDao().deleteArchivedEntry(playlistId, entry.entryId) else 0
                }
                continue
            }
            val media = database.mediaDao().findById(mediaId)
            if (media == null) {
                removed += database.withTransaction {
                    val current = database.dynamicPlaylistDao().getEntry(entry.entryId)
                    if (current?.state == com.example.musicplayer.data.local.entity.DynamicPlaylistEntryState.ARCHIVED)
                        database.dynamicPlaylistDao().deleteArchivedEntry(playlistId, entry.entryId) else 0
                }
                continue
            }
            if (!access.canScan || media.mediaType !in access.accessibleTypes) { failed++; continue }
            val file = File(media.filePath)
            val ownedFile = isChildOf(file, File(playlist.directoryPath))
            if (!file.exists() && nearestReadableAncestor(file) == null) { failed++; continue }
            val shared = database.dynamicPlaylistDao().countOtherActivePlaylistMappings(mediaId, playlistId) > 0 ||
                database.mediaDao().countOrdinaryPlaylistReferences(mediaId) > 0
            if (shared || !ownedFile) {
                val count = database.withTransaction {
                    val current = database.dynamicPlaylistDao().getEntry(entry.entryId)
                    if (current?.state == com.example.musicplayer.data.local.entity.DynamicPlaylistEntryState.ARCHIVED)
                        database.dynamicPlaylistDao().deleteArchivedEntry(playlistId, entry.entryId) else 0
                }
                removed += count
                if (count > 0 && (shared || !ownedFile)) detached++
                continue
            }
            try {
                val fileDeleted = database.withTransaction {
                    val stillShared = database.dynamicPlaylistDao().countOtherOccurrenceMappings(mediaId, entry.entryId) > 0 ||
                        database.mediaDao().countOrdinaryPlaylistReferences(mediaId) > 0
                    if (stillShared) {
                        database.dynamicPlaylistDao().deleteArchivedEntry(playlistId, entry.entryId)
                        false
                    } else {
                        if (storageAccessOverride == null && !storageScanner.hasFullStorageAccess()) {
                            throw IllegalStateException("Full storage access was lost during archive cleanup.")
                        }
                        if (file.exists() && (file.parentFile?.canWrite() != true || !file.delete())) {
                            throw IllegalStateException("Could not delete the archived file. Check storage access and retry.")
                        }
                        val count = database.dynamicPlaylistDao().deleteArchivedEntry(playlistId, entry.entryId)
                        if (count > 0 && database.dynamicPlaylistDao().countAllOccurrenceMappings(mediaId) == 0 &&
                            database.mediaDao().countOrdinaryPlaylistReferences(mediaId) == 0) database.mediaDao().deleteById(mediaId)
                        true
                    }
                }
                removed++
                if (fileDeleted) deleted++ else detached++
            } catch (_: Exception) { failed++ }
        }
        return DynamicPlaylistPurgeResult(removed, deleted, detached, failed)
    }

    private fun isChildOf(file: File, directory: File): Boolean = runCatching {
        val root = directory.canonicalFile.path.trimEnd(File.separatorChar) + File.separator
        file.canonicalFile.path.startsWith(root)
    }.getOrDefault(false)

    private fun nearestReadableAncestor(file: File): File? {
        var current = file.parentFile
        while (current != null) {
            if (current.exists()) return current.takeIf { it.isDirectory && it.canRead() }
            current = current.parentFile
        }
        return null
    }
            try {
                val fileWasPresent = file.exists()
                val outcome = database.withTransaction {
                    val current = database.dynamicPlaylistDao().getEntry(entry.entryId)
                    if (current?.state != com.example.musicplayer.data.local.entity.DynamicPlaylistEntryState.ARCHIVED) {
                        0
                    } else {
                        val stillShared = database.dynamicPlaylistDao().countOtherOccurrenceMappings(mediaId, entry.entryId) > 0 ||
                            database.mediaDao().countOrdinaryPlaylistReferences(mediaId) > 0
                        if (stillShared) {
                            database.dynamicPlaylistDao().deleteArchivedEntry(playlistId, entry.entryId)
                            1
                        } else {
                            if (storageAccessOverride == null && !storageScanner.hasFullStorageAccess()) {
                                throw IllegalStateException("Full storage access was lost during archive cleanup.")
                            }
                            if (file.exists() && (file.parentFile?.canWrite() != true || !file.delete())) {
                                throw IllegalStateException("Could not delete the archived file. Check storage access and retry.")
                            }
                            val count = database.dynamicPlaylistDao().deleteArchivedEntry(playlistId, entry.entryId)
                            if (count > 0 && database.dynamicPlaylistDao().countAllOccurrenceMappings(mediaId) == 0 &&
                                database.mediaDao().countOrdinaryPlaylistReferences(mediaId) == 0) database.mediaDao().deleteById(mediaId)
                            if (count == 0) 0 else if (fileWasPresent) 2 else 3
                        }
                    }
                }
                when (outcome) {
                    1 -> { removed++; detached++ }
                    2 -> { removed++; deleted++ }
                    3 -> removed++
                }
            } catch (_: Exception) { failed++ }
        }
        return DynamicPlaylistPurgeResult(removed, deleted, detached, failed)
    }

    private fun isChildOf(file: File, directory: File): Boolean = runCatching {
        val root = directory.canonicalFile.path.trimEnd(File.separatorChar) + File.separator
        file.canonicalFile.path.startsWith(root)
    }.getOrDefault(false)

    private fun nearestReadableAncestor(file: File): File? {
        var current = file.parentFile
        while (current != null) {
            if (current.exists()) return current.takeIf { it.isDirectory && it.canRead() }
            current = current.parentFile
        }
        return null
    }
}