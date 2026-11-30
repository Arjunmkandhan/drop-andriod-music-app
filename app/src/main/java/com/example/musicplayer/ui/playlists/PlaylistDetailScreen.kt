package com.example.musicplayer.ui.playlists

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.musicplayer.data.local.entity.MediaItemModel
import com.example.musicplayer.ui.components.LocalMediaArtwork
import com.example.musicplayer.ui.components.formatDurationMs

/**
 * Playlist track listing with lightweight drag-and-drop reordering on the handle icon.
 * Dragged changes commit atomically to Room via [PlaylistViewModel.reorderTracks] and sync live
 * with the active Media3 queue.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlistId: Long,
    viewModel: PlaylistViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dbTracks by remember(playlistId) { viewModel.observeTracks(playlistId) }
        .collectAsState(initial = emptyList())
    val summary by remember(playlistId) { viewModel.observePlaylistSummary(playlistId) }
        .collectAsState(initial = null)
    val isRefreshing by viewModel.isRefreshing.collectAsState()

    var localTracks by remember { mutableStateOf(dbTracks) }
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var initialDragIndex by remember { mutableIntStateOf(-1) }

    LaunchedEffect(dbTracks) {
        if (draggingIndex == -1) {
            localTracks = dbTracks
        }
    }

    val rowStepPx = with(LocalDensity.current) { 68.dp.toPx() }

    PullToRefreshBox(isRefreshing = isRefreshing, onRefresh = { viewModel.refreshPlaylist(playlistId) }, modifier = modifier.fillMaxSize(), enabled = !isRefreshing && draggingIndex == -1) {
        Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary?.name ?: "Playlist",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${localTracks.size} tracks • Drag ≡ to reorder",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (localTracks.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = { viewModel.playPlaylist(localTracks, 0, shuffle = false) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Play All")
                }
                OutlinedButton(
                    onClick = { viewModel.playPlaylist(localTracks, 0, shuffle = true) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = null)
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Shuffle")
                }
            }
        }

        if (localTracks.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No tracks yet. Add songs from the Library tab.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(
                    items = localTracks,
                    key = { _, item -> item.id },
                ) { index, track ->
                    val isDragging = index == draggingIndex
                    PlaylistTrackRow(
                        track = track,
                        isDragging = isDragging,
                        translationY = if (isDragging) dragOffsetY else 0f,
                        onPlay = { viewModel.playPlaylist(localTracks, index, shuffle = false) },
                        onRemove = { viewModel.removeTrackFromPlaylist(playlistId, track.id) },
                        dragModifier = Modifier.pointerInput(track.id) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    draggingIndex = localTracks.indexOfFirst { it.id == track.id }
                                    initialDragIndex = draggingIndex
                                    dragOffsetY = 0f
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    val current = draggingIndex
                                    if (current !in localTracks.indices) return@detectVerticalDragGestures
                                    dragOffsetY += dragAmount
                                    if (dragOffsetY > rowStepPx * 0.65f && current < localTracks.lastIndex) {
                                        val mutable = localTracks.toMutableList()
                                        mutable.add(current + 1, mutable.removeAt(current))
                                        localTracks = mutable
                                        draggingIndex = current + 1
                                        dragOffsetY -= rowStepPx
                                    } else if (dragOffsetY < -rowStepPx * 0.65f && current > 0) {
                                        val mutable = localTracks.toMutableList()
                                        mutable.add(current - 1, mutable.removeAt(current))
                                        localTracks = mutable
                                        draggingIndex = current - 1
                                        dragOffsetY += rowStepPx
                                    }
                                },
                                onDragEnd = {
                                    val finalIdx = draggingIndex
                                    val startIdx = initialDragIndex
                                    draggingIndex = -1
                                    initialDragIndex = -1
                                    dragOffsetY = 0f
                                    if (startIdx >= 0 && finalIdx >= 0 && startIdx != finalIdx) {
                                        viewModel.reorderTracks(
                                            playlistId = playlistId,
                                            fromIndex = startIdx,
                                            toIndex = finalIdx,
                                            orderedMediaIds = localTracks.map { it.id },
                                        )
                                    }
                                },
                                onDragCancel = {
                                    draggingIndex = -1
                                    initialDragIndex = -1
                                    dragOffsetY = 0f
                                    localTracks = dbTracks
                                },
                            )
                        },
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun PlaylistTrackRow(
    track: MediaItemModel,
    isDragging: Boolean,
    translationY: Float,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    dragModifier: Modifier,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .zIndex(if (isDragging) 1f else 0f)
            .graphicsLayer {
                this.translationY = translationY
                scaleX = if (isDragging) 1.02f else 1f
                scaleY = if (isDragging) 1.02f else 1f
            }
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isDragging) {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                } else {
                    MaterialTheme.colorScheme.surface
                },
            )
            .clickable(onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LocalMediaArtwork(
            filePath = track.filePath,
            mediaType = track.mediaType,
            size = 44.dp,
            cornerRadius = 8.dp,
        )

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${track.artist} • ${formatDurationMs(track.durationMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "Remove from playlist",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }

        Box(
            modifier = dragModifier
                .size(36.dp),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = "Drag to reorder",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
