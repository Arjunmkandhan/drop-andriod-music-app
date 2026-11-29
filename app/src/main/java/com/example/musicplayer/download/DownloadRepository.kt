package com.example.musicplayer.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.musicplayer.data.youtube.StreamKind
import com.example.musicplayer.data.youtube.YouTubeStreamOption
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.mapNotNull

/**
 * UI-friendly snapshot of a download job tracked by WorkManager.
 */
data class DownloadItemState(
    val workId: UUID,
    val title: String,
    val formatLabel: String,
    val stage: String,
    val progressPercent: Int,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val outputPath: String?,
    val errorMessage: String?,
    val workState: WorkInfo.State,
)

/**
 * Coordinates WorkManager download requests and exposes reactive [WorkInfo] streams for the UI.
 */
class DownloadRepository(private val workManager: WorkManager) {

    /**
     * Enqueues a background download for [option] under [title].
     *
     * Metadata tags (`title:...`, `label:...`) are attached to the [OneTimeWorkRequest] so the
     * Downloads UI can display the track name and quality even while the job is `ENQUEUED` or
     * across process restarts.
     */
    fun enqueueDownload(option: YouTubeStreamOption, title: String): UUID {
        val isAudioOnly = option.kind == StreamKind.AUDIO_ONLY
        val inputData = MediaDownloadWorker.buildInputData(
            videoUrl = if (isAudioOnly) null else option.streamUrl,
            audioUrl = if (isAudioOnly) option.streamUrl else null,
            title = title,
            label = option.label,
            extension = option.extension,
            isAudioOnly = isAudioOnly,
            pairedAudioUrl = option.pairedAudioUrl,
        )

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<MediaDownloadWorker>()
            .setConstraints(constraints)
            .setInputData(inputData)
            .addTag(MediaDownloadWorker.WORK_TAG)
            .addTag("$TAG_TITLE_PREFIX${title.take(100)}")
            .addTag("$TAG_LABEL_PREFIX${option.label.take(60)}")
            .build()

        workManager.enqueue(request)
        return request.id
    }

    /** Observes a single download request by its [workId]. */
    fun observeDownload(workId: UUID): Flow<WorkInfo> =
        workManager.getWorkInfoByIdFlow(workId).mapNotNull { it }

    /** Observes all queued, active, completed, and failed downloads ordered newest-first. */
    fun observeAllDownloads(): Flow<List<DownloadItemState>> =
        workManager.getWorkInfosByTagFlow(MediaDownloadWorker.WORK_TAG)
            .mapNotNull { infos ->
                infos.map { info -> info.toDownloadItemState() }.reversed()
            }

    /** Cancels an active or queued download. */
    fun cancelDownload(workId: UUID) {
        workManager.cancelWorkById(workId)
    }

    /** Clears finished (succeeded/failed/cancelled) download history entries from WorkManager. */
    fun clearCompletedHistory() {
        workManager.pruneWork()
    }

    private fun WorkInfo.toDownloadItemState(): DownloadItemState {
        val data = if (state.isFinished) outputData else progress
        val tagTitle = tags.firstOrNull { it.startsWith(TAG_TITLE_PREFIX) }
            ?.removePrefix(TAG_TITLE_PREFIX)
        val tagLabel = tags.firstOrNull { it.startsWith(TAG_LABEL_PREFIX) }
            ?.removePrefix(TAG_LABEL_PREFIX)

        val title = data.getString(MediaDownloadWorker.KEY_TITLE) ?: tagTitle ?: "Media Download"
        val label = data.getString(MediaDownloadWorker.KEY_LABEL) ?: tagLabel.orEmpty()
        val stage = data.getString(MediaDownloadWorker.KEY_STAGE) ?: when (state) {
            WorkInfo.State.ENQUEUED -> MediaDownloadWorker.STAGE_QUEUED
            WorkInfo.State.RUNNING -> MediaDownloadWorker.STAGE_DOWNLOADING
            WorkInfo.State.SUCCEEDED -> MediaDownloadWorker.STAGE_COMPLETED
            WorkInfo.State.FAILED -> MediaDownloadWorker.STAGE_FAILED
            WorkInfo.State.CANCELLED -> "Cancelled"
            WorkInfo.State.BLOCKED -> MediaDownloadWorker.STAGE_QUEUED
        }
        val pct = data.getInt(
            MediaDownloadWorker.KEY_PROGRESS_PERCENT,
            if (state == WorkInfo.State.SUCCEEDED) 100 else 0,
        )

        return DownloadItemState(
            workId = id,
            title = title,
            formatLabel = label,
            stage = stage,
            progressPercent = pct,
            bytesDownloaded = data.getLong(MediaDownloadWorker.KEY_BYTES_DOWNLOADED, 0L),
            totalBytes = data.getLong(MediaDownloadWorker.KEY_TOTAL_BYTES, 0L),
            outputPath = data.getString(MediaDownloadWorker.KEY_OUTPUT_PATH),
            errorMessage = data.getString(MediaDownloadWorker.KEY_ERROR_MESSAGE),
            workState = state,
        )
    }

    companion object {
        private const val TAG_TITLE_PREFIX = "title:"
        private const val TAG_LABEL_PREFIX = "label:"

        fun create(context: Context): DownloadRepository =
            DownloadRepository(WorkManager.getInstance(context.applicationContext))
    }
}
