package com.example.musicplayer.ui.browse

import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.clickable
import androidx.activity.compose.BackHandler
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.musicplayer.data.local.entity.MediaItemModel
import com.example.musicplayer.player.PlayerController
import com.example.musicplayer.ui.songs.AddToPlaylistDialog
import com.example.musicplayer.ui.songs.LibraryFoldersList
import com.example.musicplayer.ui.songs.LibraryTracksList
import com.example.musicplayer.ui.songs.SongsViewModel
import com.example.musicplayer.ui.components.SortChipBar
import java.io.File

/**
 * Device folder browser moved from Songs. It reuses the same media state, sorting,
 * search, scan action, folder grouping, and track actions as the former Folders tab.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    viewModel: SongsViewModel,
    playerController: PlayerController,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val currentPlaying by playerController.currentMediaItem.collectAsState()
    val isPlaying by playerController.isPlaying.collectAsState()
    val sortPreferences = LocalContext.current.getSharedPreferences("section_sort_preferences", android.content.Context.MODE_PRIVATE)
    var descending by remember { mutableStateOf(sortPreferences.getBoolean("direction:browse", false)) }
    var browseSort by remember { mutableStateOf(sortPreferences.getString("selected:browse", "NAME") ?: "NAME") }
    val displayedFolderSongs = remember(state.folderSongs, browseSort, descending) {
        val sorted = when (browseSort) {
            "DATE_MODIFIED" -> state.folderSongs.sortedBy { it.dateAddedSec }
            "SIZE" -> state.folderSongs.sortedBy { it.sizeBytes }
            "TYPE" -> state.folderSongs.sortedBy { it.mediaType.name }
            else -> state.folderSongs.sortedBy { it.title.lowercase() }
        }
        if (descending) sorted.reversed() else sorted
    }
    val snackbarHostState = remember { SnackbarHostState() }
    var trackForPlaylistDialog by remember { mutableStateOf<MediaItemModel?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedTrackIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selectedFolderPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBulkPlaylistDialog by remember { mutableStateOf(false) }
    BackHandler(enabled = isSelectionMode || selectedFolderPaths.isNotEmpty() || state.selectedFolderPath != null || state.searchQuery.isNotBlank()) {
        if (isSelectionMode) { isSelectionMode = false; selectedTrackIds = emptySet() }
        else if (selectedFolderPaths.isNotEmpty()) selectedFolderPaths = emptySet()
        else if (state.selectedFolderPath != null) viewModel.clearSelectedFolder()
        else viewModel.onSearchQueryChange("")
    }

    LaunchedEffect(state.folderSongs) { selectedTrackIds = selectedTrackIds.intersect(state.folderSongs.map { it.id }.toSet()) }

    LaunchedEffect(state.statusMessage) {
        val message = state.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearStatusMessage()
    }

    PullToRefreshBox(isRefreshing = state.isScanning, onRefresh = viewModel::quickScanLibrary, modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Browse",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                ) {
                    Text(
                        text = state.folders.size.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            IconButton(
                onClick = viewModel::fullScanLibrary,
                enabled = !state.isScanning,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Full storage scan",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (state.isScanning) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = MaterialTheme.colorScheme.primary,
            )
        }

        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = viewModel::onSearchQueryChange,
            placeholder = { Text("Search folders and media...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                        Icon(Icons.Rounded.Clear, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        )

        SortChipBar(
            sectionKey = "browse",
            options = listOf("NAME" to "Name", "DATE_MODIFIED" to "Date Modified", "SIZE" to "Size", "TYPE" to "Type"),
            selectedKey = browseSort,
            descending = descending,
            onSelect = { key -> browseSort = key; sortPreferences.edit().putString("selected:browse", key).apply() },
            onToggleDirection = {
                descending = !descending
                sortPreferences.edit().putBoolean("direction:browse", descending).apply()
            },
        )

        if (isSelectionMode || selectedFolderPaths.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { isSelectionMode = false; selectedTrackIds = emptySet(); selectedFolderPaths = emptySet() }) { Text("Close") }
                Text(
                    "${if (state.selectedFolderPath == null) selectedFolderPaths.size else selectedTrackIds.size} selected",
                    style = MaterialTheme.typography.titleSmall,
                )
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                if (state.selectedFolderPath == null) {
                    TextButton(onClick = {
                        selectedFolderPaths = if (selectedFolderPaths.size == state.folders.size) emptySet() else state.folders.map { it.path }.toSet()
                    }) { Text("Select all") }
                    TextButton(
                        enabled = selectedFolderPaths.size == 1,
                        onClick = { selectedFolderPaths.firstOrNull()?.let(viewModel::selectFolder); selectedFolderPaths = emptySet() },
                    ) { Text("Open") }
                } else {
                    TextButton(onClick = { selectedTrackIds = if (selectedTrackIds.size == state.folderSongs.size) emptySet() else state.folderSongs.map { it.id }.toSet() }) { Text("Select all") }
                    TextButton(enabled = selectedTrackIds.isNotEmpty(), onClick = { showBulkPlaylistDialog = true }) { Text("Add to playlist") }
                }
            }
        }

        val selectedFolder = state.selectedFolderPath
        if (selectedFolder == null) {
            LibraryFoldersList(
                folders = state.folders,
                onFolderClick = viewModel::selectFolder,
                onScanRequested = viewModel::fullScanLibrary,
                selectionMode = selectedFolderPaths.isNotEmpty(),
                selectedPaths = selectedFolderPaths,
                onToggleSelection = { path -> selectedFolderPaths = if (path in selectedFolderPaths) selectedFolderPaths - path else selectedFolderPaths + path },
                onLongPressSelection = { path -> selectedFolderPaths = selectedFolderPaths + path },
            )
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.clearSelectedFolder() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to folders",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = File(selectedFolder).name.ifBlank { selectedFolder },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                LibraryTracksList(
                    tracks = displayedFolderSongs,
                    currentTrackId = currentPlaying?.id,
                    isPlaying = isPlaying,
                    onPlay = { track -> viewModel.playSong(track, displayedFolderSongs) },
                    onPlayNext = viewModel::playNext,
                    onAddToQueue = viewModel::addToQueue,
                    onAddToPlaylist = { track -> trackForPlaylistDialog = track },
                    onScanRequested = viewModel::fullScanLibrary,
                    selectionMode = isSelectionMode,
                    selectedIds = selectedTrackIds,
                    onToggleSelection = { id -> selectedTrackIds = if (id in selectedTrackIds) selectedTrackIds - id else selectedTrackIds + id },
                    onLongPressSelection = { id -> isSelectionMode = true; selectedTrackIds = selectedTrackIds + id },
                )
            }
        }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 12.dp),
        )
        }
    }

    if (showBulkPlaylistDialog) {
        AddToPlaylistDialog(
            trackTitle = "${selectedTrackIds.size} selected files",
            playlists = state.playlists,
            onSelectPlaylist = { playlist ->
                viewModel.addTracksToPlaylist(playlist.playlistId, playlist.name, selectedTrackIds.toList())
                selectedTrackIds = emptySet(); isSelectionMode = false; showBulkPlaylistDialog = false
            },
            onDismiss = { showBulkPlaylistDialog = false },
        )
    }

    trackForPlaylistDialog?.let { selectedTrack ->
        AddToPlaylistDialog(
            trackTitle = selectedTrack.title,
            playlists = state.playlists,
            onSelectPlaylist = { playlist ->
                viewModel.addToPlaylist(playlist.playlistId, playlist.name, selectedTrack.id)
                trackForPlaylistDialog = null
            },
            onDismiss = { trackForPlaylistDialog = null },
        )
    }
}
