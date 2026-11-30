package com.example.musicplayer.download

import java.io.File
import java.io.IOException

/**
 * Publishes completed downloads by renaming a same-directory temporary file.
 * The final name is chosen only after the transfer succeeds, avoiding visible partial media files.
 */
internal object DownloadFilePublisher {
    private val publishLock = Any()

    fun createTemporaryFile(directory: File, workId: String): File {
        if (!directory.exists() && !directory.mkdirs()) {
            throw IOException("Could not create download directory")
        }
        return File.createTempFile(".musicplayer-" + workId.take(12) + "-", ".part", directory)
    }

    fun publish(tempFile: File, directory: File, baseName: String, extension: String): File =
        synchronized(publishLock) {
            if (!tempFile.isFile || tempFile.length() <= 0L) {
                throw IOException("Downloaded media is empty or missing")
            }
            if (tempFile.parentFile?.canonicalFile != directory.canonicalFile) {
                throw IOException("Temporary media must be on the destination filesystem")
            }

            val safeExtension = extension.trimStart('.')
                .filter(Char::isLetterOrDigit)
                .take(8)
                .ifBlank { "mp4" }
            var destination = File(directory, baseName + "." + safeExtension)
            var suffix = 1
            while (destination.exists()) {
                destination = File(directory, baseName + "_" + suffix + "." + safeExtension)
                suffix++
            }
            if (!tempFile.renameTo(destination)) {
                throw IOException("Could not atomically publish completed download")
            }
            destination
        }
}
