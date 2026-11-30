package com.example.musicplayer.data.local.dao

/** A reorder is valid only when it is a complete, duplicate-free permutation of current tracks. */
internal fun isValidPlaylistOrder(currentIds: List<Long>, proposedIds: List<Long>): Boolean =
    proposedIds.size == currentIds.size &&
        proposedIds.size == proposedIds.distinct().size &&
        proposedIds.toSet() == currentIds.toSet()
