package com.example.musicplayer.ui.playlists

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.ui.platform.LocalContext
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.musicplayer.data.local.entity.PlaylistModel
import com.example.musicplayer.data.local.entity.PlaylistArtworkItem
import com.example.musicplayer.ui.components.LocalMediaArtwork
import com.example.musicplayer.ui.dynamicplaylists.DynamicPlaylistViewModel
import com.example.musicplayer.data.local.entity.DynamicPlaylistEntity
import com.example.musicplayer.ui.dynamicplaylists.PlaylistPreviewState
import com.example.musicplayer.data.source.isImportable
import com.example.musicplayer.ui.components.SortChipBar

/** Unified local/remote playlists destination. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PlaylistsScreen(
    viewModel: PlaylistViewModel,
    onPlaylistClick: (Long) -> Unit,
    onRemotePlaylistsClick: () -> Unit = {},
    remoteViewModel: DynamicPlaylistViewModel? = null,
    onRemotePlaylistClick: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val localPlaylists by viewModel.playlists.collectAsState()
    val localArtwork by viewModel.playlistArtwork.collectAsState()
    val localMessage by viewModel.message.collectAsState()
    val remotePlaylists by (remoteViewModel?.playlists ?: remember { MutableStateFlow(emptyList<DynamicPlaylistEntity>()) }).collectAsState()
    val remoteArtwork by (remoteViewModel?.playlistArtwork ?: remember { MutableStateFlow<Map<Long, List<PlaylistArtworkItem>>>(emptyMap()) }).collectAsState()
    val remoteSyncingIds by (remoteViewModel?.syncingPlaylistIds ?: remember { MutableStateFlow<Set<Long>>(emptySet()) }).collectAsState()
    val remoteMessage by (remoteViewModel?.message ?: remember { MutableStateFlow<String?>(null) }).collectAsState()
    val importPreview by (remoteViewModel?.preview ?: remember { MutableStateFlow(PlaylistPreviewState()) }).collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val context = LocalContext.current
    val displayPreferences = remember { context.getSharedPreferences("playlist_display_preferences", android.content.Context.MODE_PRIVATE) }
    var activeTab by remember { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
    val scope = rememberCoroutineScope()
    var isGrid by remember { mutableStateOf(displayPreferences.getBoolean("grid", true)) }
    var localSort by remember { mutableStateOf(displayPreferences.getString("local_sort", "NAME") ?: "NAME") }
    var remoteSort by remember { mutableStateOf(displayPreferences.getString("remote_sort", "NAME") ?: "NAME") }
    var localDescending by remember { mutableStateOf(displayPreferences.getBoolean("local_desc", false)) }
    var remoteDescending by remember { mutableStateOf(displayPreferences.getBoolean("remote_desc", false)) }
    val displayedLocal = remember(localPlaylists, localSort, localDescending) {
        sortLocalPlaylists(localPlaylists, localSort, localDescending)
    }
    val displayedRemote = remember(remotePlaylists, remoteSort, remoteDescending) {
        val sorted = when (remoteSort) {
            "PLATFORM" -> remotePlaylists.sortedBy { it.provider.name }
            "SYNC_STATUS" -> remotePlaylists.sortedBy { it.dynamicSyncEnabled }
            "RECENT" -> remotePlaylists.sortedBy { it.updatedAt }
            else -> remotePlaylists.sortedBy { it.displayName.lowercase() }
        }
        if (remoteDescending) sorted.reversed() else sorted
    }
    LaunchedEffect(activeTab) { if (pagerState.currentPage != activeTab) pagerState.animateScrollToPage(activeTab) }
    LaunchedEffect(pagerState.currentPage) { activeTab = pagerState.currentPage }
    var menuExpanded by remember { mutableStateOf(false) }
    var showCreate by remember { mutableStateOf(false) }
    var showImport by remember { mutableStateOf(false) }
    var importUrl by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<PlaylistModel?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedLocalIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selectedRemoteIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    LaunchedEffect(activeTab) { isSelectionMode = false; selectedLocalIds = emptySet(); selectedRemoteIds = emptySet() }
    var deleteRequest by remember { mutableStateOf<PlaylistDeleteRequest?>(null) }
    val selecting = isSelectionMode || if (activeTab == 0) selectedLocalIds.isNotEmpty() else selectedRemoteIds.isNotEmpty()
    BackHandler(enabled = selecting || activeTab == 1) {
        if (selecting) { isSelectionMode = false; selectedLocalIds = emptySet(); selectedRemoteIds = emptySet() }
        else scope.launch { pagerState.animateScrollToPage(0) }
    }
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(localMessage) {
        val message = localMessage
        if (!message.isNullOrBlank()) {
            snackbar.showSnackbar(message)
            viewModel.clearMessage()
        }
    }

    LaunchedEffect(remoteMessage) {
        val message = remoteMessage
        if (!message.isNullOrBlank()) snackbar.showSnackbar(message)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Playlists") },
                    actions = {
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Playlist display options")
                            }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                DropdownMenuItem(
                                    text = { Text("Grid") },
                                    leadingIcon = { Icon(Icons.Rounded.GridView, null) },
                                    trailingIcon = { if (isGrid) Text("✓") },
                                    onClick = { isGrid = true; displayPreferences.edit().putBoolean("grid", true).apply(); menuExpanded = false },
                                )
                                DropdownMenuItem(
                                    text = { Text("List") },
                                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.ViewList, null) },
                                    trailingIcon = { if (!isGrid) Text("✓") },
                                    onClick = { isGrid = false; displayPreferences.edit().putBoolean("grid", false).apply(); menuExpanded = false },
                                )
                                DropdownMenuItem(
                                    text = { Text("Select items") },
                                    onClick = { isSelectionMode = true; menuExpanded = false },
                                )
                            }
                        }
                    },
                )
                TabRow(selectedTabIndex = activeTab) {
                    Tab(selected = activeTab == 0, onClick = { scope.launch { pagerState.animateScrollToPage(0) } }, text = { Text("Playlists") })
                    Tab(selected = activeTab == 1, onClick = { scope.launch { pagerState.animateScrollToPage(1) } }, text = { Text("Remote playlists") })
                }
                SortChipBar(
                    sectionKey = if (activeTab == 0) "playlists-local" else "playlists-remote",
                    options = if (activeTab == 0) listOf("NAME" to "Name", "TRACK_COUNT" to "Track Count", "RECENT" to "Recent", "LAST_MODIFIED" to "Last Modified")
                        else listOf("NAME" to "Name", "PLATFORM" to "Platform", "SYNC_STATUS" to "Sync Status", "RECENT" to "Recent"),
                    selectedKey = if (activeTab == 0) localSort else remoteSort,
                    descending = if (activeTab == 0) localDescending else remoteDescending,
                    onSelect = { key ->
                        if (activeTab == 0) { localSort = key; displayPreferences.edit().putString("local_sort", key).apply() }
                        else { remoteSort = key; displayPreferences.edit().putString("remote_sort", key).apply() }
                    },
                    onToggleDirection = {
                        if (activeTab == 0) { localDescending = !localDescending; displayPreferences.edit().putBoolean("local_desc", localDescending).apply() }
                        else { remoteDescending = !remoteDescending; displayPreferences.edit().putBoolean("remote_desc", remoteDescending).apply() }
                    },
                )

                if (selecting) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { isSelectionMode = false; selectedLocalIds = emptySet(); selectedRemoteIds = emptySet() }) { Text("Close") }
                        Text(if (activeTab == 0) "${selectedLocalIds.size} selected" else "${selectedRemoteIds.size} selected")
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = {
                            if (activeTab == 0) selectedLocalIds = if (selectedLocalIds.size == displayedLocal.size) emptySet() else displayedLocal.map { it.playlistId }.toSet()
                            else selectedRemoteIds = if (selectedRemoteIds.size == displayedRemote.size) emptySet() else displayedRemote.map { it.playlistId }.toSet()
                        }) { Text("Select all") }
                        TextButton(onClick = {
                            deleteRequest = if (activeTab == 0) {
                                PlaylistDeleteRequest(false, selectedLocalIds, displayedLocal.filter { it.playlistId in selectedLocalIds }.map { it.name })
                            } else {
                                PlaylistDeleteRequest(true, selectedRemoteIds, displayedRemote.filter { it.playlistId in selectedRemoteIds }.map { it.displayName })
                            }
                        }, enabled = if (activeTab == 0) selectedLocalIds.isNotEmpty() else selectedRemoteIds.isNotEmpty()) { Text("Delete") }
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { if (activeTab == 0) showCreate = true else showImport = true }) {
                Icon(Icons.Rounded.Add, contentDescription = if (activeTab == 0) "Create playlist" else "Import remote playlist")
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize().padding(padding),
            userScrollEnabled = !selecting,
        ) { page ->
            when (page) {
                0 -> PullToRefreshBox(
                    isRefreshing = isRefreshing,
                    onRefresh = viewModel::refreshPlaylists,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (displayedLocal.isEmpty()) {
                        EmptyPlaylistState(onCreate = { showCreate = true })
                    } else if (isGrid) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(displayedLocal, key = { it.playlistId }) { playlist ->
                                LocalPlaylistCard(
                                    playlist = playlist,
                                    artwork = localArtwork[playlist.playlistId].orEmpty(),
                                    onClick = { onPlaylistClick(playlist.playlistId) },
                                    onRename = { renameTarget = playlist },
                                    onDelete = { deleteRequest = PlaylistDeleteRequest(false, setOf(playlist.playlistId), listOf(playlist.name)) },
                                    selectionMode = selecting,
                                    isSelected = playlist.playlistId in selectedLocalIds,
                                    onToggleSelection = { selectedLocalIds = if (playlist.playlistId in selectedLocalIds) selectedLocalIds - playlist.playlistId else selectedLocalIds + playlist.playlistId },
                                    onLongPressSelection = { isSelectionMode = true; selectedLocalIds = selectedLocalIds + playlist.playlistId },
                                )
                            }
                        }
                    } else {
                        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(displayedLocal, key = { it.playlistId }) { playlist ->
                                LocalPlaylistRow(
                                    playlist = playlist,
                                    artwork = localArtwork[playlist.playlistId].orEmpty(),
                                    onClick = { onPlaylistClick(playlist.playlistId) },
                                    onRename = { renameTarget = playlist },
                                    onDelete = { deleteRequest = PlaylistDeleteRequest(false, setOf(playlist.playlistId), listOf(playlist.name)) },
                                    selectionMode = selecting,
                                    isSelected = playlist.playlistId in selectedLocalIds,
                                    onToggleSelection = { selectedLocalIds = if (playlist.playlistId in selectedLocalIds) selectedLocalIds - playlist.playlistId else selectedLocalIds + playlist.playlistId },
                                    onLongPressSelection = { selectedLocalIds = selectedLocalIds + playlist.playlistId },
                                )
                            }
                        }
                    }
                }
                else -> {
                    if (remoteViewModel == null) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Remote playlists are unavailable.")
                        }
                    } else {
                        RemotePlaylistList(
                            playlists = displayedRemote,
                            isGrid = isGrid,
                            modifier = Modifier.fillMaxSize(),
                            onClick = onRemotePlaylistClick,
                            selectionMode = selecting,
                            selectedIds = selectedRemoteIds,
                            onToggleSelection = { id -> selectedRemoteIds = if (id in selectedRemoteIds) selectedRemoteIds - id else selectedRemoteIds + id },
                            onLongPressSelection = { id -> isSelectionMode = true; selectedRemoteIds = selectedRemoteIds + id },
                            artworkByPlaylist = remoteArtwork,
                            syncingIds = remoteSyncingIds,
                            onSync = { id -> remoteViewModel.syncPlaylist(id) },
                            onToggleDynamicSync = { playlist ->
                                remoteViewModel.updatePlaylistPreferences(playlist.playlistId, playlist.orderedEnabled, !playlist.dynamicSyncEnabled)
                            },
                            onDelete = { playlist ->
                                deleteRequest = PlaylistDeleteRequest(true, setOf(playlist.playlistId), listOf(playlist.displayName))
                            },
                        )
                    }
                }
            }
        }
    }

    deleteRequest?.let { request ->
        AlertDialog(
            onDismissRequest = { deleteRequest = null },
            title = { Text(if (request.playlistIds.size == 1) "Delete playlist?" else "Delete ${request.playlistIds.size} playlists?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (request.remote) {
                            "This removes the imported playlist records and their track history. Downloaded media files remain in your library."
                        } else {
                            "This removes the playlist and its saved track order. The underlying media files remain in your library."
                        },
                    )
                    request.names.take(5).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                    if (request.names.size > 5) Text("And ${request.names.size - 5} more…", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (request.remote) remoteViewModel?.deleteRemotePlaylists(request.playlistIds)
                    else viewModel.deletePlaylists(request.playlistIds)
                    isSelectionMode = false
                    selectedLocalIds = emptySet()
                    selectedRemoteIds = emptySet()
                    deleteRequest = null
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { deleteRequest = null }) { Text("Cancel") } },
        )
    }

    if (showCreate) {
        PlaylistNameDialog("New Playlist", "", "Create", { viewModel.createPlaylist(it); showCreate = false }, { showCreate = false })
    }
    renameTarget?.let { target ->
        PlaylistNameDialog("Rename Playlist", target.name, "Save", { viewModel.renamePlaylist(target.playlistId, it); renameTarget = null }, { renameTarget = null })
    }
    if (showImport && remoteViewModel != null) {
        AlertDialog(
            onDismissRequest = {
                showImport = false
                importUrl = ""
                remoteViewModel.onUrlChange("")
            },
            title = { Text("Import remote playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = importUrl,
                        onValueChange = {
                            importUrl = it
                            remoteViewModel.onUrlChange(it)
                        },
                        label = { Text("Playlist URL") },
                        placeholder = { Text("Paste a Spotify or YouTube playlist URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (importPreview.isLoading) {
                        Text("Checking playlist…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    importPreview.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    importPreview.message?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    importPreview.manifest?.let { manifest ->
                        Text(
                            "${manifest.metadata.title} • ${manifest.tracks.size} tracks",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !importPreview.isLoading && importPreview.manifest?.isImportable == true,
                    onClick = {
                        remoteViewModel.importPreview { playlistId ->
                            showImport = false
                            importUrl = ""
                            onRemotePlaylistClick(playlistId)
                        }
                    },
                ) { Text("Start import") }
            },
            dismissButton = {
                Row {
                    TextButton(
                        enabled = importUrl.isNotBlank() && !importPreview.isLoading,
                        onClick = {
                            remoteViewModel.onUrlChange(importUrl.trim())
                            remoteViewModel.previewPlaylist()
                        },
                    ) { Text("Preview") }
                    TextButton(onClick = {
                        showImport = false
                        importUrl = ""
                        remoteViewModel.onUrlChange("")
                    }) { Text("Cancel") }
                }
            },
        )
    }
}

private data class PlaylistDeleteRequest(
    val remote: Boolean,
    val playlistIds: Set<Long>,
    val names: List<String>,
)

@Composable
private fun PlaylistArtworkMosaic(
    artwork: List<PlaylistArtworkItem>,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        when {
            artwork.isEmpty() -> Icon(
                Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = null,
                modifier = Modifier.size(maxWidth * 0.42f),
                tint = MaterialTheme.colorScheme.primary,
            )
            artwork.size == 1 -> {
                val item = artwork.first()
                LocalMediaArtwork(item.filePath, item.mediaType, maxWidth, cornerRadius = 0.dp)
            }
            else -> {
                val gap = 2.dp
                val cellSize = (maxWidth - gap) / 2
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(2) { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                            repeat(2) { column ->
                                val item = artwork.getOrNull(row * 2 + column)
                                if (item == null) {
                                    Box(Modifier.size(cellSize).background(MaterialTheme.colorScheme.surface))
                                } else {
                                    LocalMediaArtwork(item.filePath, item.mediaType, cellSize, cornerRadius = 0.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemotePlaylistActionsMenu(
    playlist: DynamicPlaylistEntity,
    syncingIds: Set<Long>,
    onOpen: (Long) -> Unit,
    onSync: (Long) -> Unit,
    onToggleDynamicSync: (DynamicPlaylistEntity) -> Unit,
    onDelete: (DynamicPlaylistEntity) -> Unit,
) {
    var expanded by remember(playlist.playlistId) { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "Actions for ${playlist.displayName}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("Open playlist") },
                onClick = { expanded = false; onOpen(playlist.playlistId) },
            )
            DropdownMenuItem(
                text = { Text(if (playlist.playlistId in syncingIds) "Syncing…" else "Sync now") },
                enabled = playlist.dynamicSyncEnabled && playlist.playlistId !in syncingIds,
                onClick = { expanded = false; onSync(playlist.playlistId) },
            )
            DropdownMenuItem(
                text = { Text(if (playlist.dynamicSyncEnabled) "Disable dynamic sync" else "Enable dynamic sync") },
                onClick = { expanded = false; onToggleDynamicSync(playlist) },
            )
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Delete playlist") },
                leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                onClick = { expanded = false; onDelete(playlist) },
            )
        }
    }
}

@Composable
private fun EmptyPlaylistState(onCreate: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, modifier = Modifier.size(54.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text("No playlists yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text("Create a playlist to keep your music together.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        Button(onClick = onCreate) { Text("Create playlist") }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LocalPlaylistCard(
    playlist: PlaylistModel,
    artwork: List<PlaylistArtworkItem> = emptyList(),
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelection: () -> Unit = {},
    onLongPressSelection: () -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(12.dp).combinedClickable(
            onClick = { if (selectionMode) onToggleSelection() else onClick() },
            onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLongPressSelection() },
        )) {
            PlaylistArtworkMosaic(artwork, Modifier.fillMaxWidth().aspectRatio(1f))
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(playlist.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${playlist.trackCount} tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (selectionMode) {
                    Checkbox(checked = isSelected, onCheckedChange = { onToggleSelection() })
                } else {
                    Box {
                        IconButton(onClick = { expanded = true }) { Icon(Icons.Rounded.MoreVert, "Playlist options") }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { expanded = false; onRename() })
                            DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { expanded = false; onDelete() })
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LocalPlaylistRow(
    playlist: PlaylistModel,
    artwork: List<PlaylistArtworkItem> = emptyList(),
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelection: () -> Unit = {},
    onLongPressSelection: () -> Unit = {},
) {
    var expanded by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
            .combinedClickable(onClick = { if (selectionMode) onToggleSelection() else onClick() }, onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLongPressSelection() }).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaylistArtworkMosaic(artwork, Modifier.size(54.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(playlist.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${playlist.trackCount} tracks", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (selectionMode) {
            Checkbox(checked = isSelected, onCheckedChange = { onToggleSelection() })
        } else {
            Box {
                IconButton(onClick = { expanded = true }) { Icon(Icons.Rounded.MoreVert, "Playlist options") }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = { expanded = false; onRename() })
                    DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = { expanded = false; onDelete() })
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RemotePlaylistList(
    playlists: List<DynamicPlaylistEntity>,
    isGrid: Boolean,
    modifier: Modifier = Modifier,
    onClick: (Long) -> Unit,
    selectionMode: Boolean = false,
    selectedIds: Set<Long> = emptySet(),
    onToggleSelection: (Long) -> Unit = {},
    onLongPressSelection: (Long) -> Unit = {},
    artworkByPlaylist: Map<Long, List<PlaylistArtworkItem>> = emptyMap(),
    syncingIds: Set<Long> = emptySet(),
    onSync: (Long) -> Unit = {},
    onToggleDynamicSync: (DynamicPlaylistEntity) -> Unit = {},
    onDelete: (DynamicPlaylistEntity) -> Unit = {},
) {
    val haptic = LocalHapticFeedback.current
    val content: @Composable () -> Unit = {
        if (isGrid) {
            LazyVerticalGrid(columns = GridCells.Fixed(2), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(playlists, key = { it.playlistId }) { playlist ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = if (playlist.playlistId in selectedIds) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                    ) {
                        Column(Modifier.padding(12.dp).combinedClickable(
                            onClick = { if (selectionMode) onToggleSelection(playlist.playlistId) else onClick(playlist.playlistId) },
                            onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLongPressSelection(playlist.playlistId) },
                        )) {
                            PlaylistArtworkMosaic(artworkByPlaylist[playlist.playlistId].orEmpty(), Modifier.fillMaxWidth().aspectRatio(1f))
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(playlist.displayName, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!selectionMode) RemotePlaylistActionsMenu(playlist, syncingIds, onClick, onSync, onToggleDynamicSync, onDelete)
                                else Checkbox(checked = playlist.playlistId in selectedIds, onCheckedChange = { onToggleSelection(playlist.playlistId) })
                            }
                            Text("${playlist.provider.name} • ${if (playlist.dynamicSyncEnabled) "Dynamic sync" else "Manual sync"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(playlists, key = { it.playlistId }) { playlist ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (playlist.playlistId in selectedIds) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer).combinedClickable(
                        onClick = { if (selectionMode) onToggleSelection(playlist.playlistId) else onClick(playlist.playlistId) },
                        onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onLongPressSelection(playlist.playlistId) },
                    ).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        PlaylistArtworkMosaic(artworkByPlaylist[playlist.playlistId].orEmpty(), Modifier.size(52.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(playlist.displayName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${playlist.provider.name} • ${if (playlist.dynamicSyncEnabled) "Dynamic sync" else "Manual sync"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (!selectionMode) RemotePlaylistActionsMenu(playlist, syncingIds, onClick, onSync, onToggleDynamicSync, onDelete)
                        else Checkbox(checked = playlist.playlistId in selectedIds, onCheckedChange = { onToggleSelection(playlist.playlistId) })
                    }
                }
            }
        }
    }
    Box(modifier) {
        if (playlists.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No remote playlists imported yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else content()
    }
}


@Composable
private fun PlaylistNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(initialName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Playlist name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.trim().isNotEmpty()) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
