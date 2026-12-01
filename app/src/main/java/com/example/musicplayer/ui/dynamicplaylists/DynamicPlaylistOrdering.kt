package com.example.musicplayer.ui.dynamicplaylists

import com.example.musicplayer.data.local.entity.DynamicPlaylistEntryEntity

/** Playlist order is persistent; metadata sorts are temporary views and never rewrite either order. */
enum class DynamicPlaylistSort {
    PLAYLIST,
    TITLE,
    CREATOR,
    DURATION,
}

fun sortDynamicPlaylistEntries(
    entries: List<DynamicPlaylistEntryEntity>,
    orderedEnabled: Boolean,
    sort: DynamicPlaylistSort,
): List<DynamicPlaylistEntryEntity> = when (sort) {
    DynamicPlaylistSort.PLAYLIST -> if (orderedEnabled) {
        entries.sortedWith(compareBy<DynamicPlaylistEntryEntity> { it.sourcePosition }.thenBy { it.entryId })
    } else {
        entries.sortedWith(compareBy<DynamicPlaylistEntryEntity> { it.customPosition }.thenBy { it.entryId })
    }
    DynamicPlaylistSort.TITLE -> entries.sortedWith(
        compareBy<DynamicPlaylistEntryEntity> { it.title.lowercase() }
            .thenBy { it.sourcePosition }
            .thenBy { it.entryId },
    )
    DynamicPlaylistSort.CREATOR -> entries.sortedWith(
        compareBy<DynamicPlaylistEntryEntity> { it.creator.orEmpty().lowercase() }
            .thenBy { it.title.lowercase() }
            .thenBy { it.sourcePosition }
            .thenBy { it.entryId },
    )
    DynamicPlaylistSort.DURATION -> entries.sortedWith(
        compareBy<DynamicPlaylistEntryEntity> { it.durationMs ?: Long.MAX_VALUE }
            .thenBy { it.title.lowercase() }
            .thenBy { it.entryId },
    )
}
