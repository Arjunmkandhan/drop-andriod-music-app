package com.example.musicplayer.ui.playlists

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pure contract tests for the playlist queue fallback policy:
 * keep the current item when it survives; otherwise take the next surviving old item,
 * then the closest previous survivor, then the first item in the new playlist.
 */
class PlaylistQueueReconciliationTest {
    private fun preferredCurrentId(
        previousIds: List<Long>,
        updatedIds: List<Long>,
        currentIndex: Int,
    ): Long? {
        if (updatedIds.isEmpty()) return null
        val current = previousIds.getOrNull(currentIndex)
        if (current != null && current in updatedIds) return current
        return (currentIndex + 1 until previousIds.size)
            .asSequence()
            .map { previousIds[it] }
            .firstOrNull { it in updatedIds }
            ?: (currentIndex - 1 downTo 0)
                .asSequence()
                .map { previousIds[it] }
                .firstOrNull { it in updatedIds }
            ?: updatedIds.first()
    }

    @Test
    fun reorderKeepsCurrentlyPlayingIdentity() {
        assertEquals(20L, preferredCurrentId(listOf(10, 20, 30), listOf(30, 20, 10), 1))
    }

    @Test
    fun removingCurrentPrefersNextSurvivingOldQueueItem() {
        assertEquals(30L, preferredCurrentId(listOf(10, 20, 30, 40), listOf(10, 30, 40), 1))
    }

    @Test
    fun removingCurrentAtEndFallsBackToNearestPreviousSurvivor() {
        assertEquals(20L, preferredCurrentId(listOf(10, 20, 30), listOf(10, 20), 2))
    }

    @Test
    fun emptyPlaylistLeavesNoCurrentItem() {
        assertEquals(null, preferredCurrentId(listOf(1, 2), emptyList(), 0))
    }
}
