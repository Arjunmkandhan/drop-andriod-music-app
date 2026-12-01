package com.example.musicplayer.download

import com.example.musicplayer.data.local.AppDatabase
import com.example.musicplayer.data.source.PlaylistParseResult
import com.example.musicplayer.data.source.PlaylistSourceParser
import com.example.musicplayer.data.source.SourceUrlClassification
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface DynamicPlaylistSyncResult {
    data class Success(
        val commit: DynamicPlaylistSyncCommit,
        val enqueueWarning: String? = null,
    ) : DynamicPlaylistSyncResult
    data class Rejected(val reason: String) : DynamicPlaylistSyncResult
    data class Failed(val reason: String) : DynamicPlaylistSyncResult
}

/**
 * Runs only on an explicit user action. There is deliberately no periodic or background polling.
 * Provider I/O happens before the Room transaction; the batch repository commits the complete
 * reconciliation and any additions job atomically, then enqueues the worker.
 */
class DynamicPlaylistSyncRepository(
    private val database: AppDatabase,
    private val jobsRepository: BatchJobRepository,
    parsers: List<PlaylistSourceParser>,
) {
    private val parsersByProvider = parsers.associateBy { it.provider }

    suspend fun sync(playlistId: Long): DynamicPlaylistSyncResult {
        val mutex = locks.computeIfAbsent(playlistId) { Mutex() }
        return mutex.withLock {
            try {
                val playlist = database.dynamicPlaylistDao().getPlaylist(playlistId)
                    ?: return@withLock DynamicPlaylistSyncResult.Rejected("Remote playlist no longer exists.")
                if (!playlist.dynamicSyncEnabled) {
                    return@withLock DynamicPlaylistSyncResult.Rejected("Enable Dynamic Sync before syncing this playlist.")
                }
                val folder = File(playlist.directoryPath)
                if (!folder.isDirectory || !folder.canRead() || !folder.canWrite()) {
                    return@withLock DynamicPlaylistSyncResult.Rejected(
                        "The playlist folder is unavailable or not writable. No local playlist changes were made.",
                    )
                }
                val activeJob = database.batchJobDao().findActiveJob(playlistId)
                if (activeJob != null) {
                    return@withLock DynamicPlaylistSyncResult.Rejected(
                        "Wait for the current ${activeJob.status.name.lowercase().replace('_', ' ')} job to finish before syncing.",
                    )
                }
                val parser = parsersByProvider[playlist.provider]
                    ?: return@withLock DynamicPlaylistSyncResult.Rejected("No sync parser is available for this provider.")
                val source = SourceUrlClassification.Playlist(
                    provider = playlist.provider,
                    playlistId = playlist.remotePlaylistId,
                    canonicalUrl = playlist.canonicalUrl,
                )
                when (val parsed = parser.parse(source)) {
                    is PlaylistParseResult.Failure -> DynamicPlaylistSyncResult.Failed(
                        "Sync was not applied: ${parsed.error.message}",
                    )
                    is PlaylistParseResult.Incomplete -> DynamicPlaylistSyncResult.Rejected(
                        "Sync was not applied because the provider returned an incomplete manifest (${parsed.reason}).",
                    )
                    is PlaylistParseResult.Complete -> {
                        val manifest = parsed.manifest
                        if (manifest.completeness != com.example.musicplayer.data.source.ManifestCompleteness.COMPLETE ||
                            !manifest.paginationComplete || manifest.incompleteReason != null
                        ) {
                            return@withLock DynamicPlaylistSyncResult.Rejected(
                                "Sync was not applied because the provider could not prove the complete playlist.",
                            )
                        }
                        val commit = jobsRepository.reconcileSyncManifest(playlistId, manifest)
                        var enqueueWarning: String? = null
                        commit.downloadJob?.let { job ->
                            try {
                                jobsRepository.enqueueCommittedJob(job.jobId)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (error: Exception) {
                                enqueueWarning = error.message ?: "The additions job is saved and will be recovered by WorkManager reconciliation."
                            }
                        }
                        DynamicPlaylistSyncResult.Success(commit, enqueueWarning)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                DynamicPlaylistSyncResult.Failed(
                    error.message ?: "Sync failed. Existing playlist data was left unchanged.",
                )
            }
        }
    }

    companion object {
        private val locks = ConcurrentHashMap<Long, Mutex>()
    }
}
