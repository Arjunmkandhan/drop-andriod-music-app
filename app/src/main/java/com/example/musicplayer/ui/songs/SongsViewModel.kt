package com.example.musicplayer.ui.songs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.musicplayer.data.local.MediaLibraryRepository
import com.example.musicplayer.data.local.dao.PlaylistDao
import com.example.musicplayer.data.local.entity.MediaItemModel
import com.example.musicplayer.data.local.entity.MediaType
import com.example.musicplayer.data.local.entity.PlaylistModel
import com.example.musicplayer.player.PlayerController
import java.io.File
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SortOrder(val label: String) {
    TITLE("Title"),
    ARTIST("Artist"),
    DURATION("Duration"),
    DATE_ADDED("Recent"),
    SIZE("Size"),
}

enum class SongsTab(val label: String) {
    ALL_SONGS("All Tracks"),
    FOLDERS("Folders"),
}

data class FolderSummary(
    val path: String,
    val displayName: String,
    val trackCount: Int,
)

data class SongsUiState(
    val songs: List<MediaItemModel> = emptyList(),
    val folders: List<FolderSummary> = emptyList(),
    val folderSongs: List<MediaItemModel> = emptyList(),
    val selectedFolderPath: String? = null,
    val playlists: List<PlaylistModel> = emptyList(),
    val isScanning: Boolean = false,
    val searchQuery: String = "",
    val sortOrder: SortOrder = SortOrder.TITLE,
    val activeTab: SongsTab = SongsTab.ALL_SONGS,
    val statusMessage: String? = null,
)

/**
 * State holder for the local media library screen (`All Tracks` + VLC-style `Folders` browser).
 */
class SongsViewModel(
    private val mediaRepository: MediaLibraryRepository,
    private val playlistDao: PlaylistDao,
    private val playerController: PlayerController,
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val sortOrder = MutableStateFlow(SortOrder.TITLE)
    private val activeTab = MutableStateFlow(SongsTab.ALL_SONGS)
    private val selectedFolderPath = MutableStateFlow<String?>(null)
    private val isScanning = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    @OptIn(FlowPreview::class)
    private val debouncedQuery = searchQuery.debounce(200L)

    private data class FilterParams(
        val rawQuery: String,
        val debouncedQuery: String,
        val sort: SortOrder,
        val tab: SongsTab,
        val folderPath: String?,
        val scanning: Boolean,
        val message: String?,
    )

    private val filterParamsFlow = combine(
        searchQuery,
        debouncedQuery,
        sortOrder,
        activeTab,
        selectedFolderPath,
    ) { raw, debounced, sort, tab, folder ->
        FilterParams(raw, debounced, sort, tab, folder, scanning = false, message = null)
    }.combine(isScanning) { params, scanning ->
        params.copy(scanning = scanning)
    }.combine(statusMessage) { params, msg ->
        params.copy(message = msg)
    }

    val uiState: StateFlow<SongsUiState> = combine(
        mediaRepository.mediaItems,
        playlistDao.observePlaylists(),
        filterParamsFlow,
    ) { allMedia, playlists, params ->
        val filtered = if (params.debouncedQuery.isBlank()) {
            allMedia
        } else {
            val q = params.debouncedQuery.trim()
            allMedia.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.artist.contains(q, ignoreCase = true) ||
                    it.album.contains(q, ignoreCase = true)
            }
        }

        val sorted = sortItems(filtered, params.sort)

        val folderSummaries = filtered
            .groupBy { it.folderPath }
            .map { (path, items) ->
                val name = File(path).name.ifBlank { path.ifBlank { "Root" } }
                FolderSummary(path = path, displayName = name, trackCount = items.size)
            }
            .sortedBy { it.displayName.lowercase() }

        val activeFolderSongs = params.folderPath?.let { path ->
            sorted.filter { it.folderPath == path }
        }.orEmpty()

        SongsUiState(
            songs = sortItems(filterAudioItems(filtered), params.sort),
            folders = folderSummaries,
            folderSongs = activeFolderSongs,
            selectedFolderPath = params.folderPath,
            playlists = playlists,
            isScanning = params.scanning,
            searchQuery = params.rawQuery,
            sortOrder = params.sort,
            activeTab = params.tab,
            statusMessage = params.message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SongsUiState(),
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onSortOrderChange(order: SortOrder) {
        sortOrder.value = order
    }

    fun onTabChange(tab: SongsTab) {
        activeTab.value = tab
    }

    fun selectFolder(folderPath: String) {
        selectedFolderPath.value = folderPath
    }

    fun clearSelectedFolder() {
        selectedFolderPath.value = null
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    fun refreshLibrary() {
        if (isScanning.value) return
        viewModelScope.launch {
            isScanning.value = true
            try {
                val summary = mediaRepository.refreshLibrary()
                statusMessage.value = when {
                    summary.alreadyRunning -> "A library scan is already in progress."
                    !summary.accessGranted -> "Storage permission is required to scan."
                    else -> "Scanned ${summary.discoveredCount} media files"
                }
            } finally {
                isScanning.value = false
            }
        }
    }

    fun playSong(song: MediaItemModel, queue: List<MediaItemModel>) {
        val index = queue.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
        playerController.playQueue(queue, index)
    }

    fun playNext(song: MediaItemModel) {
        playerController.playNext(song)
        statusMessage.value = "Playing \"${song.title}\" next"
    }

    fun addToQueue(song: MediaItemModel) {
        playerController.addToQueue(song)
        statusMessage.value = "Added \"${song.title}\" to queue"
    }

    fun addToPlaylist(playlistId: Long, playlistName: String, mediaId: Long) {
        viewModelScope.launch {
            val inserted = playlistDao.addTrackAtEnd(playlistId, mediaId)
            statusMessage.value = if (inserted) {
                "Added to $playlistName"
            } else {
                "Already in $playlistName"
            }
        }
    }

    private fun sortItems(items: List<MediaItemModel>, order: SortOrder): List<MediaItemModel> =
        when (order) {
            SortOrder.TITLE -> items.sortedBy { it.title.lowercase() }
            SortOrder.ARTIST -> items.sortedBy { it.artist.lowercase() }
            SortOrder.DURATION -> items.sortedByDescending { it.durationMs }
            SortOrder.DATE_ADDED -> items.sortedByDescending { it.dateAddedSec }
            SortOrder.SIZE -> items.sortedByDescending { it.sizeBytes }
        }

    companion object {
        fun factory(
            mediaRepository: MediaLibraryRepository,
            playlistDao: PlaylistDao,
            playerController: PlayerController,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                SongsViewModel(mediaRepository, playlistDao, playerController) as T
        }
    }
}


/** Keeps the Songs destination audio-only while Browse retains the complete media projection. */
internal fun filterAudioItems(items: List<MediaItemModel>): List<MediaItemModel> =
    items.filter { it.mediaType == MediaType.AUDIO }
