package com.example.musicplayer.ui.videos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.musicplayer.data.local.MediaLibraryRepository
import com.example.musicplayer.data.local.dao.PlaylistDao
import com.example.musicplayer.data.local.entity.MediaItemModel
import com.example.musicplayer.data.local.entity.MediaType
import com.example.musicplayer.data.local.entity.PlaylistModel
import com.example.musicplayer.player.PlayerController
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class VideoSortOrder(val label: String) {
    RECENT("Recent"),
    SIZE("Size"),
    TITLE("Title"),
    DURATION("Duration"),
}

enum class VideoSortDirection(val label: String) {
    ASCENDING("Ascending"),
    DESCENDING("Descending");

    fun toggled(): VideoSortDirection =
        if (this == ASCENDING) DESCENDING else ASCENDING
}

data class VideosUiState(
    val videos: List<MediaItemModel> = emptyList(),
    val playlists: List<PlaylistModel> = emptyList(),
    val searchQuery: String = "",
    val sortOrder: VideoSortOrder = VideoSortOrder.RECENT,
    val sortDirection: VideoSortDirection = VideoSortDirection.DESCENDING,
    val isScanning: Boolean = false,
    val statusMessage: String? = null,
)

/** Owns the video-only projection of the shared local media library. */
class VideosViewModel(
    private val mediaRepository: MediaLibraryRepository,
    private val playlistDao: PlaylistDao,
    private val playerController: PlayerController,
) : ViewModel() {
    private val searchQuery = MutableStateFlow("")
    private val sortOrder = MutableStateFlow(VideoSortOrder.RECENT)
    private val sortDirection = MutableStateFlow(VideoSortDirection.DESCENDING)
    private val isScanning = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)

    @OptIn(FlowPreview::class)
    private val debouncedQuery = searchQuery.debounce(200L)

    private data class FilterParams(
        val rawQuery: String,
        val query: String,
        val order: VideoSortOrder,
        val direction: VideoSortDirection,
    )

    private val filters = combine(
        searchQuery,
        debouncedQuery,
        sortOrder,
        sortDirection,
    ) { rawQuery, query, order, direction ->
        FilterParams(rawQuery, query, order, direction)
    }

    val uiState: StateFlow<VideosUiState> = combine(
        mediaRepository.mediaItems,
        playlistDao.observePlaylists(),
        filters,
        isScanning,
        statusMessage,
    ) { allMedia, playlists, params, scanning, message ->
        val videos = allMedia.asSequence()
            .filter { it.mediaType == MediaType.VIDEO }
            .filter {
                params.query.isBlank() ||
                    it.title.contains(params.query.trim(), ignoreCase = true)
            }
            .toList()

        VideosUiState(
            videos = sortVideos(videos, params.order, params.direction),
            playlists = playlists,
            searchQuery = params.rawQuery,
            sortOrder = params.order,
            sortDirection = params.direction,
            isScanning = scanning,
            statusMessage = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = VideosUiState(),
    )

    fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    fun onSortOrderChange(order: VideoSortOrder) {
        sortOrder.value = order
    }

    fun toggleSortDirection() {
        sortDirection.value = sortDirection.value.toggled()
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    /** Reuses the scanner + Room reconciliation already used by Songs and Browse. */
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
            } catch (error: Exception) {
                statusMessage.value = error.message?.let { "Library scan failed: $it" }
                    ?: "Library scan failed."
            } finally {
                isScanning.value = false
            }
        }
    }

    fun playVideo(video: MediaItemModel, queue: List<MediaItemModel>) {
        val index = queue.indexOfFirst { it.id == video.id }.coerceAtLeast(0)
        playerController.playQueue(queue, index)
    }

    fun playNext(video: MediaItemModel) {
        playerController.playNext(video)
        statusMessage.value = "Playing \"${video.title}\" next"
    }

    fun addToQueue(video: MediaItemModel) {
        playerController.addToQueue(video)
        statusMessage.value = "Added \"${video.title}\" to queue"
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

    companion object {
        fun factory(
            mediaRepository: MediaLibraryRepository,
            playlistDao: PlaylistDao,
            playerController: PlayerController,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                VideosViewModel(mediaRepository, playlistDao, playerController) as T
        }
    }
}

/** Pure sort function kept separate so each sort key and direction can be tested. */
internal fun sortVideos(
    videos: List<MediaItemModel>,
    order: VideoSortOrder,
    direction: VideoSortDirection,
): List<MediaItemModel> {
    val comparator = when (order) {
        VideoSortOrder.RECENT -> compareBy<MediaItemModel> { it.dateAddedSec }
        VideoSortOrder.SIZE -> compareBy<MediaItemModel> { it.sizeBytes }
        VideoSortOrder.TITLE -> compareBy<MediaItemModel, String>(String.CASE_INSENSITIVE_ORDER) {
            it.title
        }
        VideoSortOrder.DURATION -> compareBy<MediaItemModel> { it.durationMs }
    }

    return if (direction == VideoSortDirection.ASCENDING) {
        videos.sortedWith(comparator)
    } else {
        videos.sortedWith(comparator.reversed())
    }
}
