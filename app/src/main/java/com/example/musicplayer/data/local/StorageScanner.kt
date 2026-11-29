package com.example.musicplayer.data.local

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Environment
import com.example.musicplayer.data.local.entity.MediaItemEntity
import com.example.musicplayer.data.local.entity.MediaType
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Discovers playable files beneath shared external storage without depending on MediaStore.
 *
 * This intentionally includes `.nomedia` folders so locally stored messaging and download files
 * behave like they do in VLC. Android-managed app data and thumbnail caches are excluded because
 * they are inaccessible or not user media.
 */
class StorageScanner(private val context: Context) {
    data class DiscoveredFile(
        val file: File,
        val mediaType: MediaType,
        val sizeBytes: Long,
        val dateAddedSec: Long,
    )

    data class StorageAccess(
        val audioAllowed: Boolean,
        val videoAllowed: Boolean,
    ) {
        val canScan: Boolean get() = audioAllowed || videoAllowed
    }

    fun storageAccess(): StorageAccess {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
            return StorageAccess(audioAllowed = true, videoAllowed = true)
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            StorageAccess(
                audioAllowed = context.hasPermission(Manifest.permission.READ_MEDIA_AUDIO),
                videoAllowed = context.hasPermission(Manifest.permission.READ_MEDIA_VIDEO),
            )
        } else {
            val allowed = context.hasPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
            StorageAccess(audioAllowed = allowed, videoAllowed = allowed)
        }
    }

    /** Performs filesystem traversal only on [Dispatchers.IO]. */
    suspend fun discoverFiles(): List<DiscoveredFile> = withContext(Dispatchers.IO) {
        val access = storageAccess()
        if (!access.canScan) return@withContext emptyList()

        val root = Environment.getExternalStorageDirectory()
        if (!root.exists() || !root.canRead()) return@withContext emptyList()

        root.walkTopDown()
            .onEnter { directory -> !shouldSkipDirectory(directory) }
            .onFail { _, _ -> /* A private directory can disappear or be unreadable during a scan. */ }
            .filter { it.isFile && it.canRead() }
            .mapNotNull { file ->
                val type = mediaTypeFor(file) ?: return@mapNotNull null
                if ((type == MediaType.AUDIO && !access.audioAllowed) ||
                    (type == MediaType.VIDEO && !access.videoAllowed)
                ) {
                    return@mapNotNull null
                }
                DiscoveredFile(
                    file = file,
                    mediaType = type,
                    sizeBytes = file.length(),
                    dateAddedSec = file.lastModified() / MILLIS_PER_SECOND,
                )
            }
            .toList()
    }

    /** Extracts metadata lazily for new or changed files only. */
    suspend fun readMetadata(discovered: DiscoveredFile, existingId: Long = 0): MediaItemEntity =
        withContext(Dispatchers.IO) {
            val fallbackTitle = discovered.file.nameWithoutExtension.ifBlank { discovered.file.name }
            val metadata = MediaMetadataRetriever()
            try {
                metadata.setDataSource(discovered.file.absolutePath)
                MediaItemEntity(
                    id = existingId,
                    filePath = discovered.file.absolutePath,
                    folderPath = discovered.file.parentFile?.absolutePath.orEmpty(),
                    title = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                        ?.takeIf(String::isNotBlank) ?: fallbackTitle,
                    artist = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                        ?.takeIf(String::isNotBlank) ?: UNKNOWN_ARTIST,
                    album = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                        ?.takeIf(String::isNotBlank) ?: UNKNOWN_ALBUM,
                    durationMs = metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L,
                    sizeBytes = discovered.sizeBytes,
                    dateAddedSec = discovered.dateAddedSec,
                    mediaType = discovered.mediaType,
                    isYouTubeDownload = discovered.file.absolutePath.contains(MUSIC_PLAYER_DIRECTORY),
                )
            } catch (_: Exception) {
                // A malformed but extension-matching file should not abort the rest of the scan.
                MediaItemEntity(
                    id = existingId,
                    filePath = discovered.file.absolutePath,
                    folderPath = discovered.file.parentFile?.absolutePath.orEmpty(),
                    title = fallbackTitle,
                    artist = UNKNOWN_ARTIST,
                    album = UNKNOWN_ALBUM,
                    durationMs = 0L,
                    sizeBytes = discovered.sizeBytes,
                    dateAddedSec = discovered.dateAddedSec,
                    mediaType = discovered.mediaType,
                    isYouTubeDownload = discovered.file.absolutePath.contains(MUSIC_PLAYER_DIRECTORY),
                )
            } finally {
                metadata.release()
            }
        }

    private fun shouldSkipDirectory(directory: File): Boolean {
        val normalized = directory.absolutePath.replace('\\', '/').lowercase(Locale.ROOT)
        return normalized.endsWith("/android/data") ||
            normalized.endsWith("/android/obb") ||
            normalized.endsWith("/.thumbnails")
    }

    private fun mediaTypeFor(file: File): MediaType? = when (
        file.extension.lowercase(Locale.ROOT)
    ) {
        in AUDIO_EXTENSIONS -> MediaType.AUDIO
        in VIDEO_EXTENSIONS -> MediaType.VIDEO
        else -> null
    }

    private fun Context.hasPermission(permission: String): Boolean =
        checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
        const val UNKNOWN_ARTIST = "Unknown artist"
        const val UNKNOWN_ALBUM = "Unknown album"
        const val MUSIC_PLAYER_DIRECTORY = "/MusicPlayer2/"
        val AUDIO_EXTENSIONS = setOf("mp3", "flac", "m4a", "wav", "ogg", "opus", "aac", "wma")
        val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v")
    }
}
