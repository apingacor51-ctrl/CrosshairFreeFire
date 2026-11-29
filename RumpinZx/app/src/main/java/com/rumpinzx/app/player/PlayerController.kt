package com.rumpinzx.app.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.rumpinzx.app.data.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class PlayerState(
    val current: Track? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeat: Int = Player.REPEAT_MODE_OFF,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = 0,
    val error: String? = null
)

/** Jembatan antara UI dan MusicService lewat MediaController. */
object PlayerController {
    private var controller: MediaController? = null
    private val scope = CoroutineScope(Dispatchers.Main)
    private var ticker: Job? = null
    private val trackMap = HashMap<String, Track>()

    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()

    /** dipanggil setiap lagu mulai diputar (untuk riwayat) */
    var onTrackStarted: ((Track) -> Unit)? = null

    private val pending = ArrayList<(MediaController) -> Unit>()

    fun connect(context: Context) {
        if (controller != null) return
        val app = context.applicationContext
        val token = SessionToken(app, ComponentName(app, MusicService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener({
            val c = future.get()
            controller = c
            c.addListener(listener)
            pending.forEach { it(c) }
            pending.clear()
            refresh()
            startTicker()
        }, MoreExecutors.directExecutor())
    }

    private fun withController(block: (MediaController) -> Unit) {
        val c = controller
        if (c != null) block(c) else pending += block
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = refresh()
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            mediaItem?.mediaId?.let { id -> trackMap[id]?.let { onTrackStarted?.invoke(it) } }
        }
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            _state.value = _state.value.copy(error = "Gagal memutar: ${error.errorCodeName}")
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                controller?.let { c ->
                    if (c.isPlaying) _state.value = _state.value.copy(
                        positionMs = c.currentPosition, durationMs = c.duration.coerceAtLeast(0)
                    )
                }
                delay(500)
            }
        }
    }

    private fun refresh() {
        val c = controller ?: return
        val items = (0 until c.mediaItemCount).mapNotNull { trackMap[c.getMediaItemAt(it).mediaId] }
        _state.value = PlayerState(
            current = c.currentMediaItem?.mediaId?.let { trackMap[it] },
            isPlaying = c.isPlaying,
            isBuffering = c.playbackState == Player.STATE_BUFFERING,
            positionMs = c.currentPosition,
            durationMs = c.duration.coerceAtLeast(0),
            shuffle = c.shuffleModeEnabled,
            repeat = c.repeatMode,
            queue = items,
            currentIndex = c.currentMediaItemIndex,
            error = _state.value.error
        )
    }

    private fun Track.toItem(): MediaItem {
        trackMap[id] = this
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(Uri.parse(audioUrl))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title).setArtist(artist).setAlbumTitle(album)
                    .setArtworkUri(Uri.parse(coverUrl))
                    .setExtras(Bundle().apply { putString("license", licenseUrl) })
                    .build()
            ).build()
    }

    /** Putar [tracks] mulai dari [startIndex] sebagai antrean baru. */
    fun playQueue(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        withController { c ->
            c.setMediaItems(tracks.map { it.toItem() }, startIndex, 0)
            c.prepare()
            c.play()
        }
    }

    fun playTrack(track: Track) = playQueue(listOf(track))

    fun addToQueue(track: Track) = withController { c -> c.addMediaItem(track.toItem()) }

    fun playNext(track: Track) = withController { c ->
        c.addMediaItem((c.currentMediaItemIndex + 1).coerceAtMost(c.mediaItemCount), track.toItem())
    }

    fun removeFromQueue(index: Int) = withController { c -> if (index in 0 until c.mediaItemCount) c.removeMediaItem(index) }

    fun skipToIndex(index: Int) = withController { c -> c.seekTo(index, 0); c.play() }

    fun togglePlay() = withController { c -> if (c.isPlaying) c.pause() else c.play() }
    fun next() = withController { it.seekToNextMediaItem() }
    fun previous() = withController { c ->
        if (c.currentPosition > 3000) c.seekTo(0) else c.seekToPreviousMediaItem()
    }
    fun seekTo(ms: Long) = withController { it.seekTo(ms) }
    fun toggleShuffle() = withController { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    fun cycleRepeat() = withController {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }
    fun clearError() { _state.value = _state.value.copy(error = null) }

    fun stopAndClear() = withController { c -> c.stop(); c.clearMediaItems() }
}
