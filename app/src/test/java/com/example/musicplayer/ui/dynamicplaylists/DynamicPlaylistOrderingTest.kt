package com.example.musicplayer.ui.dynamicplaylists

import com.example.musicplayer.data.local.entity.DynamicPlaylistEntryEntity
import com.example.musicplayer.data.local.entity.DynamicPlaylistEntryState
import org.junit.Assert.assertEquals
import org.junit.Test

class DynamicPlaylistOrderingTest {
    @Test
    fun playlistModeUsesSourceOrderWhenEnabled() {
        val result = sortDynamicPlaylistEntries(entries(), orderedEnabled = true, sort = DynamicPlaylistSort.PLAYLIST)
        assertEquals(listOf(2L, 3L, 1L), result.map { it.entryId })
    }

    @Test
    fun playlistModeUsesCustomOrderWhenSourceOrderIsDisabled() {
        val result = sortDynamicPlaylistEntries(entries(), orderedEnabled = false, sort = DynamicPlaylistSort.PLAYLIST)
        assertEquals(listOf(3L, 1L, 2L), result.map { it.entryId })
    }

    @Test
    fun metadataSortDoesNotDependOnPersistedPlaylistOrder() {
        val sourceOrder = sortDynamicPlaylistEntries(entries(), true, DynamicPlaylistSort.TITLE)
        val customOrder = sortDynamicPlaylistEntries(entries(), false, DynamicPlaylistSort.TITLE)
        assertEquals(listOf(2L, 1L, 3L), sourceOrder.map { it.entryId })
        assertEquals(sourceOrder.map { it.entryId }, customOrder.map { it.entryId })
    }

    @Test
    fun unknownDurationsSortLastAndCreatorSortIsCaseInsensitive() {
        val values = entries()
        assertEquals(
            listOf(3L, 1L, 2L),
            sortDynamicPlaylistEntries(values, true, DynamicPlaylistSort.CREATOR).map { it.entryId },
        )
        assertEquals(
            listOf(2L, 1L, 3L),
            sortDynamicPlaylistEntries(values, true, DynamicPlaylistSort.DURATION).map { it.entryId },
        )
    }

    private fun entries() = listOf(
        entry(id = 1, source = 2, custom = 1, title = "Beta", creator = "zeta", duration = 200L),
        entry(id = 2, source = 0, custom = 2, title = "alpha", creator = "Alpha", duration = 100L),
        entry(id = 3, source = 1, custom = 0, title = "Gamma", creator = null, duration = null),
    )

    private fun entry(
        id: Long,
        source: Int,
        custom: Int,
        title: String,
        creator: String?,
        duration: Long?,
    ) = DynamicPlaylistEntryEntity(
        entryId = id,
        playlistId = 10,
        occurrenceKey = "occ-$id",
        providerTrackId = null,
        duplicateOrdinal = 0,
        sourcePosition = source,
        customPosition = custom,
        title = title,
        creator = creator,
        durationMs = duration,
        canonicalTrackUrl = null,
        matchSnapshotJson = null,
        mediaId = null,
        state = DynamicPlaylistEntryState.ACTIVE,
        archivedAt = null,
        lastSeenInRemoteAt = 1,
    )
}
