package com.example.musicplayer.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Environment
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.musicplayer.R
import com.example.musicplayer.data.local.MediaLibraryRepository
import com.example.musicplayer.data.youtube.OkHttpDownloader
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * Background [CoroutineWorker] that downloads YouTube audio or video streams and, for adaptive
 * high-resolution streams (>= 480p/720p/1080p/4K), remuxes video + M4A audio losslessly via
 * [NativeMediaMuxer].
 *
 * Promotes itself to a `dataSync` foreground notification, emits incremental progress every 512 KB,
 * and inserts completed files into [MediaLibraryRepository] so they show up immediately offline.
 */
class MediaDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val title = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "YouTube_Media" }
        val label = inputData.getString(KEY_LABEL).orEmpty()
        val extension = inputData.getString(KEY_EXTENSION).orEmpty().ifBlank { "mp4" }
        val isAudioOnly = inputData.getBoolean(KEY_IS_AUDIO_ONLY, false)
        val videoUrl = inputData.getString(KEY_VIDEO_URL)
        val audioUrl = inputData.getString(KEY_AUDIO_URL)
        val pairedAudioUrl = inputData.getString(KEY_PAIRED_AUDIO_URL)

        val sanitizedTitle = sanitizeFilename(title)
        val safeId = id.toString().take(8)
        val tempVideoFile = File(applicationContext.cacheDir, "vid_$safeId.mp4")
        val tempAudioFile = File(applicationContext.cacheDir, "aud_$safeId.m4a")

        try {
            ensureNotificationChannel()
            setForeground(createForegroundInfo(title, STAGE_DOWNLOADING, 0))
            emitProgress(title, label, STAGE_DOWNLOADING, 0, 0L, 0L)

            val outputFile: File = if (isAudioOnly) {
                val sourceUrl = audioUrl ?: return@withContext failureData(title, label, "Missing audio URL")
                val targetDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                    APP_SUBFOLDER,
                ).apply { mkdirs() }
                val dest = uniqueFile(targetDir, sanitizedTitle, extension)
                downloadToFile(
                    url = sourceUrl,
                    targetFile = dest,
                    title = title,
                    label = label,
                    progressStart = 0,
                    progressSpan = 100,
                )
                dest
            } else if (pairedAudioUrl.isNullOrBlank()) {
                // Muxed or raw single video stream.
                val sourceUrl = videoUrl ?: return@withContext failureData(title, label, "Missing video URL")
                val targetDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    APP_SUBFOLDER,
                ).apply { mkdirs() }
                val dest = uniqueFile(targetDir, sanitizedTitle, extension)
                downloadToFile(
                    url = sourceUrl,
                    targetFile = dest,
                    title = title,
                    label = label,
                    progressStart = 0,
                    progressSpan = 100,
                )
                dest
            } else {
                // High-res DASH: download video-only + M4A audio into cacheDir, then mux to MP4.
                val sourceVideoUrl = videoUrl ?: return@withContext failureData(title, label, "Missing video URL")
                downloadToFile(
                    url = sourceVideoUrl,
                    targetFile = tempVideoFile,
                    title = title,
                    label = label,
                    progressStart = 0,
                    progressSpan = 70,
                )
                downloadToFile(
                    url = pairedAudioUrl,
                    targetFile = tempAudioFile,
                    title = title,
                    label = label,
                    progressStart = 70,
                    progressSpan = 20,
                )

                setForeground(createForegroundInfo(title, STAGE_MUXING, 92))
                emitProgress(title, label, STAGE_MUXING, 92, tempVideoFile.length() + tempAudioFile.length(), 0L)

                val targetDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    APP_SUBFOLDER,
                ).apply { mkdirs() }
                val dest = uniqueFile(targetDir, sanitizedTitle, "mp4")

                val muxOk = NativeMediaMuxer.mux(tempVideoFile, tempAudioFile, dest)
                if (!muxOk) {
                    return@withContext failureData(title, label, "Native MP4 muxing failed")
                }
                dest
            }

            // Immediately register the completed download in Room so it appears in Songs/Library.
            MediaLibraryRepository.create(applicationContext).insertDownloadedMedia(outputFile)

            val successData = workDataOf(
                KEY_TITLE to title,
                KEY_LABEL to label,
                KEY_PROGRESS_PERCENT to 100,
                KEY_STAGE to STAGE_COMPLETED,
                KEY_BYTES_DOWNLOADED to outputFile.length(),
                KEY_OUTPUT_PATH to outputFile.absolutePath,
            )
            Result.success(successData)
        } catch (e: Exception) {
            failureData(title, label, e.message ?: "Download failed")
        } finally {
            runCatching { tempVideoFile.delete() }
            runCatching { tempAudioFile.delete() }
        }
    }

    private suspend fun downloadToFile(
        url: String,
        targetFile: File,
        title: String,
        label: String,
        progressStart: Int,
        progressSpan: Int,
    ) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", OkHttpDownloader.DESKTOP_USER_AGENT)
            .build()

        OkHttpDownloader.sharedClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} while downloading stream")
            }
            val body = response.body ?: throw IllegalStateException("Empty response body")
            val totalBytes = body.contentLength().coerceAtLeast(0L)

            targetFile.parentFile?.mkdirs()
            body.byteStream().use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(IO_BUFFER_BYTES)
                    var downloaded = 0L
                    var lastEmitted = 0L

                    while (true) {
                        if (isStopped) throw InterruptedException("Download cancelled")
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read

                        if (downloaded - lastEmitted >= PROGRESS_EMIT_INTERVAL_BYTES) {
                            lastEmitted = downloaded
                            val fraction = if (totalBytes > 0L) {
                                (downloaded.toDouble() / totalBytes.toDouble()).coerceIn(0.0, 1.0)
                            } else {
                                0.5
                            }
                            val pct = (progressStart + (fraction * progressSpan).toInt()).coerceIn(0, 99)
                            emitProgress(title, label, STAGE_DOWNLOADING, pct, downloaded, totalBytes)
                            setForeground(createForegroundInfo(title, STAGE_DOWNLOADING, pct))
                        }
                    }
                    output.flush()
                }
            }
        }
    }

    private suspend fun emitProgress(
        title: String,
        label: String,
        stage: String,
        percent: Int,
        bytesDownloaded: Long,
        totalBytes: Long,
    ) {
        setProgress(
            workDataOf(
                KEY_TITLE to title,
                KEY_LABEL to label,
                KEY_PROGRESS_PERCENT to percent,
                KEY_STAGE to stage,
                KEY_BYTES_DOWNLOADED to bytesDownloaded,
                KEY_TOTAL_BYTES to totalBytes,
            ),
        )
    }

    private fun failureData(title: String, label: String, message: String): Result =
        Result.failure(
            workDataOf(
                KEY_TITLE to title,
                KEY_LABEL to label,
                KEY_PROGRESS_PERCENT to 0,
                KEY_STAGE to STAGE_FAILED,
                KEY_ERROR_MESSAGE to message,
            ),
        )

    private fun createForegroundInfo(title: String, stage: String, percent: Int): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText("$stage ($percent%)")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, percent, percent == 0)
            .build()

        val notificationId = id.hashCode()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private fun ensureNotificationChannel() {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Media Downloads",
                NotificationManager.IMPORTANCE_LOW,
            )
            manager.createNotificationChannel(channel)
        }
    }

    private fun sanitizeFilename(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().take(80).ifBlank { "download" }

    private fun uniqueFile(dir: File, baseName: String, ext: String): File {
        val cleanExt = ext.trimStart('.').ifBlank { "mp4" }
        var candidate = File(dir, "$baseName.$cleanExt")
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "${baseName}_$counter.$cleanExt")
            counter++
        }
        return candidate
    }

    companion object {
        const val CHANNEL_ID = "download_channel"
        const val WORK_TAG = "musicplayer_download"
        const val APP_SUBFOLDER = "MusicPlayer2"

        const val KEY_VIDEO_URL = "key_video_url"
        const val KEY_AUDIO_URL = "key_audio_url"
        const val KEY_TITLE = "key_title"
        const val KEY_LABEL = "key_label"
        const val KEY_EXTENSION = "key_extension"
        const val KEY_IS_AUDIO_ONLY = "key_is_audio_only"
        const val KEY_PAIRED_AUDIO_URL = "key_paired_audio_url"

        const val KEY_PROGRESS_PERCENT = "key_progress_percent"
        const val KEY_STAGE = "key_stage"
        const val KEY_BYTES_DOWNLOADED = "key_bytes_downloaded"
        const val KEY_TOTAL_BYTES = "key_total_bytes"
        const val KEY_OUTPUT_PATH = "key_output_path"
        const val KEY_ERROR_MESSAGE = "key_error_message"

        const val STAGE_QUEUED = "Queued"
        const val STAGE_DOWNLOADING = "Downloading"
        const val STAGE_MUXING = "Muxing"
        const val STAGE_COMPLETED = "Completed"
        const val STAGE_FAILED = "Failed"

        private const val IO_BUFFER_BYTES = 16 * 1024
        private const val PROGRESS_EMIT_INTERVAL_BYTES = 512 * 1024L

        fun buildInputData(
            videoUrl: String?,
            audioUrl: String?,
            title: String,
            label: String,
            extension: String,
            isAudioOnly: Boolean,
            pairedAudioUrl: String?,
        ): Data = workDataOf(
            KEY_VIDEO_URL to videoUrl,
            KEY_AUDIO_URL to audioUrl,
            KEY_TITLE to title,
            KEY_LABEL to label,
            KEY_EXTENSION to extension,
            KEY_IS_AUDIO_ONLY to isAudioOnly,
            KEY_PAIRED_AUDIO_URL to pairedAudioUrl,
        )
    }
}
