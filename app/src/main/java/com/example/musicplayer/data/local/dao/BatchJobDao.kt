package com.example.musicplayer.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.musicplayer.data.local.entity.BatchJobEntity
import com.example.musicplayer.data.local.entity.BatchJobItemEntity
import com.example.musicplayer.data.local.entity.BatchJobStatus
import com.example.musicplayer.data.local.entity.BatchJobItemStatus
import kotlinx.coroutines.flow.Flow

/** Durable batch job/item storage. Room remains authoritative across process restarts. */
@Dao
interface BatchJobDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertJob(job: BatchJobEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertJobItems(items: List<BatchJobItemEntity>)

    /**
     * Creates the parent and all child items atomically. Invalid ownership, duplicate occurrence
     * references, or unsafe limits are rejected before any row is inserted.
     */
    @Transaction
    suspend fun createJobWithItems(
        job: BatchJobEntity,
        items: List<BatchJobItemEntity>,
    ): Boolean {
        if (items.isEmpty()) return false
        if (job.concurrencyLimit !in 1..5 || job.maxItemAttempts !in 1..10) return false
        if (items.any { it.jobId != job.jobId }) return false
        if (items.map { it.entryId }.distinct().size != items.size) return false
        if (countEntriesBelongingToPlaylist(job.dynamicPlaylistId, items.map { it.entryId }) != items.size) {
            return false
        }

        insertJob(job)
        insertJobItems(items)
        return true
    }

    @Query("SELECT * FROM batch_jobs WHERE job_id = :jobId LIMIT 1")
    suspend fun getJob(jobId: String): BatchJobEntity?

    @Query("SELECT * FROM batch_jobs ORDER BY created_at DESC, job_id ASC")
    fun observeJobs(): Flow<List<BatchJobEntity>>

    @Query("SELECT * FROM batch_job_items WHERE job_id = :jobId ORDER BY item_id ASC")
    suspend fun getJobItems(jobId: String): List<BatchJobItemEntity>

    @Query("SELECT * FROM batch_job_items WHERE job_id = :jobId ORDER BY item_id ASC")
    fun observeJobItems(jobId: String): Flow<List<BatchJobItemEntity>>

    @Query("SELECT * FROM batch_job_items WHERE job_id = :jobId AND entry_id = :entryId LIMIT 1")
    suspend fun getJobItem(jobId: String, entryId: Long): BatchJobItemEntity?

    @Query("UPDATE batch_jobs SET status = :status, updated_at = :updatedAt, last_error = :lastError WHERE job_id = :jobId")
    suspend fun updateJobStatus(
        jobId: String,
        status: BatchJobStatus,
        updatedAt: Long,
        lastError: String?,
    )

    @Query(
        "UPDATE batch_job_items SET status = :status, attempt_count = :attemptCount, " +
            "last_error_code = :errorCode, last_error_message = :errorMessage, " +
            "next_retry_at = :nextRetryAt WHERE item_id = :itemId",
    )
    suspend fun updateItemProgress(
        itemId: Long,
        status: BatchJobItemStatus,
        attemptCount: Int,
        errorCode: String?,
        errorMessage: String?,
        nextRetryAt: Long?,
    )

    @Query(
        "SELECT COUNT(*) FROM dynamic_playlist_entries " +
            "WHERE playlist_id = :playlistId AND entry_id IN (:entryIds)",
    )
    suspend fun countEntriesBelongingToPlaylist(playlistId: Long, entryIds: List<Long>): Int

    /**
     * Records a published output only when the job and occurrence belong to the same playlist.
     * The caller wraps this with media insertion and occurrence mapping in one Room transaction.
     */
    @Query(
        "UPDATE batch_job_items SET output_media_id = :outputMediaId, output_path = :outputPath " +
            "WHERE job_id = :jobId AND entry_id = :entryId AND EXISTS (" +
            "SELECT 1 FROM batch_jobs " +
            "JOIN dynamic_playlist_entries ON dynamic_playlist_entries.entry_id = batch_job_items.entry_id " +
            "WHERE batch_jobs.job_id = batch_job_items.job_id " +
            "AND batch_jobs.dynamic_playlist_id = dynamic_playlist_entries.playlist_id)",
    )
    suspend fun recordItemOutput(
        jobId: String,
        entryId: Long,
        outputMediaId: Long,
        outputPath: String,
    ): Int

    @Query("SELECT COUNT(*) FROM batch_jobs")
    suspend fun countJobs(): Int

    @Query("SELECT COUNT(*) FROM batch_job_items WHERE job_id = :jobId")
    suspend fun countJobItems(jobId: String): Int
}
