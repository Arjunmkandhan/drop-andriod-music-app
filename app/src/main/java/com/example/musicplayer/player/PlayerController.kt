package com.example.musicplayer.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.musicplayer.data.local.entity.MediaItemModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lifecycle-owned facade for [PlaybackService]. Screen ViewModels consume its immutable flows;
 * all playback commands are harmless no-ops until Media3 has connected to the session.
 */
class PlayerController(context: Context) : AutoCloseable {
    private val appContext = context.applicationContext
    private var controller: MediaController? = null
    private var queuedModels: List<MediaItemModel> = emptyList()
    private var defaultShuffleEnabled: Boolean = false
    private var defaultRepeatMode: Int = Player.REPEAT_MODE_OFF

    private val _currentMediaItem = MutableStateFlow<MediaItemModel?>(null)
    val currentMediaItem: StateFlow<MediaItemModel?> = _currentMediaItem.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private val _activeQueue = MutableStateFlow<List<MediaItemModel>>(emptyList())
    val activeQueue: StateFlow<List<MediaItemModel>> = _activeQueue.asStateFlow()

    init {
        val token = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { connectedController ->
                    controller = connectedController
                    connectedController.addListener(listener)
                    publishState()
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    fun playQueue(items: List<MediaItemModel>, startIndex: Int = 0) {
        if (items.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, items.lastIndex)
        queuedModels = items
        _activeQueue.value = items
        controller?.apply {
            shuffleModeEnabled = defaultShuffleEnabled
            repeatMode = defaultRepeatMode
            setMediaItems(items.map { item -> item.toPlayableMediaItem() }, safeIndex, 0L)
            prepare()
            play()
            publishState()
        }
    }

    /** Inserts [item] right after the currently playing track (or starts playback if idle). */
    fun playNext(item: MediaItemModel) {
        val player = controller
        if (player == null || queuedModels.isEmpty()) {
            playQueue(listOf(item), 0)
            return
        }
        val insertIndex = (player.currentMediaItemIndex + 1).coerceIn(0, queuedModels.size)
        val updated = queuedModels.toMutableList().apply { add(insertIndex, item) }
        queuedModels = updated
        _activeQueue.value = updated
        player.addMediaItem(insertIndex, item.toPlayableMediaItem())
        publishState()
    }

    /** Appends [item] to the end of the active queue (or starts playback if idle). */
    fun addToQueue(item: MediaItemModel) {
        val player = controller
        if (player == null || queuedModels.isEmpty()) {
            playQueue(listOf(item), 0)
            return
        }
        queuedModels = queuedModels + item
        _activeQueue.value = queuedModels
        player.addMediaItem(item.toPlayableMediaItem())
        publishState()
    }

    /** Jumps directly to [index] inside the active queue. */
    fun seekToQueueItem(index: Int) {
        if (index !in queuedModels.indices) return
        controller?.apply {
            seekTo(index, 0L)
            prepare()
            play()
            publishState()
        }
    }

    /** Polls the current playback position on demand while UI scrubbars are visible. */
    fun refreshPosition() {
        val player = controller ?: return
        _currentPositionMs.value = player.currentPosition.coerceAtLeast(0L)
        val knownDuration = player.duration.takeIf { it > 0L }
        if (knownDuration != null) {
            _durationMs.value = knownDuration
        }
    }

    fun play() {
        controller?.play().also { publishState() }
    }

    fun pause() {
        controller?.pause().also { publishState() }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        publishState()
    }

    fun skipToNext() {
        controller?.seekToNextMediaItem()
        publishState()
    }

    fun skipToPrevious() {
        controller?.seekToPreviousMediaItem()
        publishState()
    }

    /** Updates defaults used by the next queue; current playback is left untouched. */
    fun setPlaybackDefaults(shuffleEnabled: Boolean, repeatMode: Int) {
        defaultShuffleEnabled = shuffleEnabled
        defaultRepeatMode = when (repeatMode) {
            Player.REPEAT_MODE_ALL, Player.REPEAT_MODE_ONE -> repeatMode
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun setShuffleEnabled(enabled: Boolean) {
        controller?.shuffleModeEnabled = enabled
        publishState()
    }

    /** Advances repeat mode in the expected off → all → one cycle. */
    fun cycleRepeatMode() {
        val nextMode = when (controller?.repeatMode ?: _repeatMode.value) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        controller?.repeatMode = nextMode
        _repeatMode.value = nextMode
    }

    /** Keeps Media3's timeline and the UI model queue in the same drag-and-drop order. */
    fun moveMediaItem(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in queuedModels.indices || toIndex !in queuedModels.indices || fromIndex == toIndex) {
            return
        }
        val reordered = queuedModels.toMutableList().also { queue ->
            queue.add(toIndex, queue.removeAt(fromIndex))
        }
        queuedModels = reordered
        _activeQueue.value = reordered
        controller?.moveMediaItem(fromIndex, toIndex)
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = publishState()
    }

    private fun publishState() {
        val player = controller ?: return
        _isPlaying.value = player.isPlaying
        _currentPositionMs.value = player.currentPosition.coerceAtLeast(0L)
        _durationMs.value = player.duration.takeIf { it > 0L } ?: 0L
        _shuffleEnabled.value = player.shuffleModeEnabled
        _repeatMode.value = player.repeatMode
        _currentMediaItem.value = queuedModels.firstOrNull { it.id.toString() == player.currentMediaItem?.mediaId }
    }

    override fun close() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }

    private fun MediaItemModel.toPlayableMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id.toString())
        .setUri(filePath)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .build(),
        )
        .build()
}
