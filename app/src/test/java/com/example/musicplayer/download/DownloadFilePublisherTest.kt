package com.example.musicplayer.download

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadFilePublisherTest {
    @Test
    fun publishesCompletedFileAndRemovesTemporaryName() {
        val directory = Files.createTempDirectory("download-publish-").toFile()
        try {
            val temp = DownloadFilePublisher.createTemporaryFile(directory, "work-123")
            temp.writeBytes(byteArrayOf(1, 2, 3))

            val published = DownloadFilePublisher.publish(temp, directory, "Track", "m4a")

            assertEquals("Track.m4a", published.name)
            assertTrue(published.isFile)
            assertEquals(3L, published.length())
            assertFalse(temp.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun choosesAnotherNameWithoutOverwritingExistingMedia() {
        val directory = Files.createTempDirectory("download-collision-").toFile()
        try {
            File(directory, "Track.mp4").writeBytes(byteArrayOf(9))
            val temp = DownloadFilePublisher.createTemporaryFile(directory, "work-456")
            temp.writeBytes(byteArrayOf(1, 2))

            val published = DownloadFilePublisher.publish(temp, directory, "Track", "mp4")

            assertEquals("Track_1.mp4", published.name)
            assertEquals(9, File(directory, "Track.mp4").readBytes().single().toInt())
            assertEquals(2, published.length())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun removesOnlyOldTemporaryFiles() {
        val directory = Files.createTempDirectory("download-cleanup-").toFile()
        try {
            val oldTemp = File(directory, ".musicplayer-old.part").apply {
                writeText("old")
                setLastModified(1L)
            }
            val recentTemp = File(directory, ".musicplayer-recent.part").apply { writeText("recent") }
            val finalMedia = File(directory, "Track.mp3").apply { writeText("keep") }

            DownloadFilePublisher.cleanupAbandonedTemporaryFiles(directory, nowMillis = 10L * 24 * 60 * 60 * 1000)

            assertFalse(oldTemp.exists())
            assertTrue(recentTemp.exists())
            assertTrue(finalMedia.exists())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test(expected = java.io.IOException::class)
    fun refusesToPublishAnEmptyFile() {
        val directory = Files.createTempDirectory("download-empty-").toFile()
        try {
            val temp = DownloadFilePublisher.createTemporaryFile(directory, "work-789")
            DownloadFilePublisher.publish(temp, directory, "Empty", "mp3")
        } finally {
            directory.deleteRecursively()
        }
    }
}
