package com.vidmax.player.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.vidmax.player.data.model.SongItem
import com.vidmax.player.data.repository.MusicRepository
import com.vidmax.player.utils.ErrorMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnlinePlayerUiState(
    val currentSong: SongItem? = null,
    val isPlaying: Boolean = false,
    val isLoadingStream: Boolean = false,
    val resolvedStreamUrl: String? = null,
    val position: Long = 0L,
    val duration: Long = 0L,
    val error: String? = null,
    val queue: List<SongItem> = emptyList(),
    val queueIndex: Int = -1,
    val isFavorite: Boolean = false,
)

@HiltViewModel
class MusicPlayerViewModel @Inject constructor(
    application: Application,
    private val repository: MusicRepository,
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(OnlinePlayerUiState())
    val uiState: StateFlow<OnlinePlayerUiState> = _uiState.asStateFlow()

    private val streamUrlCache = mutableMapOf<String, String>()
    private var exoPlayer: ExoPlayer? = null
    private var isAppendingRadio = false

    private fun getOrCreatePlayer(): ExoPlayer {
        if (exoPlayer == null) {
            exoPlayer = ExoPlayer.Builder(getApplication()).build().apply {
                addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY) {
                            _uiState.value = _uiState.value.copy(
                                duration = duration.coerceAtLeast(0L)
                            )
                        } else if (playbackState == Player.STATE_ENDED) {
                            playNextOnlineSong()
                        }
                    }

                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        _uiState.value = _uiState.value.copy(isPlaying = isPlaying)
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        _uiState.value = _uiState.value.copy(
                            isLoadingStream = false,
                            isPlaying = false,
                            error = ErrorMessages.friendly(error.localizedMessage),
                        )
                    }
                })
            }
        }
        return exoPlayer!!
    }

    fun playSong(song: SongItem) {
        _uiState.value = _uiState.value.copy(
            currentSong = song,
            isLoadingStream = true,
            error = null,
            queue = listOf(song),
            queueIndex = 0,
        )

        viewModelScope.launch {
            val playable = repository.ensurePlayableSong(song)
            if (playable.videoId.startsWith("am:")) {
                _uiState.value = _uiState.value.copy(
                    isLoadingStream = false,
                    error = "Could not match playable stream for ${song.title}",
                )
                return@launch
            }

            _uiState.value = _uiState.value.copy(
                currentSong = playable,
                queue = listOf(playable),
                queueIndex = 0,
            )
            checkFavoriteStatus(playable.videoId)
            repository.saveToHistory(playable)

            val cachedUrl = streamUrlCache[playable.videoId]
            if (cachedUrl != null) {
                startPlayback(cachedUrl)
                loadRelatedSongs(playable.videoId)
                return@launch
            }

            repository.getAudioStreamUrl(playable.videoId)
                .onSuccess { url ->
                    streamUrlCache[playable.videoId] = url
                    startPlayback(url)
                    loadRelatedSongs(playable.videoId)
                }
                .onFailure { error ->
                    _uiState.value = _uiState.value.copy(
                        isLoadingStream = false,
                        error = ErrorMessages.friendly(error.localizedMessage),
                    )
                }
        }
    }

    fun startSongRadio(song: SongItem) {
        playSong(song)
    }

    fun playNext(song: SongItem) {
        val state = _uiState.value
        if (state.currentSong == null || state.queue.isEmpty()) {
            playSong(song)
            return
        }
        val insertPos = (state.queueIndex + 1).coerceIn(0, state.queue.size)
        val mutable = state.queue.toMutableList()
        val existingAfter = mutable.indexOfFirst { it.videoId == song.videoId }
        if (existingAfter > state.queueIndex) {
            mutable.removeAt(existingAfter)
        }
        val safePos = insertPos.coerceIn(0, mutable.size)
        mutable.add(safePos, song)
        _uiState.value = state.copy(queue = mutable)
        prewarmTrack(song)
    }

    fun addToQueue(song: SongItem) {
        val state = _uiState.value
        if (state.currentSong == null || state.queue.isEmpty()) {
            playSong(song)
            return
        }
        if (state.queue.any { it.videoId == song.videoId }) return
        _uiState.value = state.copy(queue = state.queue + song)
    }

    fun playQueue(songs: List<SongItem>, startIndex: Int = 0) {
        if (songs.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, songs.lastIndex)
        _uiState.value = _uiState.value.copy(queue = songs, queueIndex = safeIndex)
        playSongFromQueue(safeIndex)
    }

    fun playSongFromQueue(index: Int) {
        val queue = _uiState.value.queue
        if (index !in queue.indices) return
        val rawSong = queue[index]
        _uiState.value = _uiState.value.copy(
            currentSong = rawSong,
            isLoadingStream = true,
            error = null,
            queueIndex = index,
        )

        viewModelScope.launch {
            val playable = repository.ensurePlayableSong(rawSong)
            if (playable.videoId.startsWith("am:")) {
                _uiState.value = _uiState.value.copy(
                    isLoadingStream = false,
                    error = "Could not match playable stream for ${rawSong.title}",
                )
                return@launch
            }

            if (playable.videoId != rawSong.videoId) {
                val updatedQueue = _uiState.value.queue.toMutableList()
                if (index in updatedQueue.indices) updatedQueue[index] = playable
                _uiState.value = _uiState.value.copy(currentSong = playable, queue = updatedQueue)
            }

            checkFavoriteStatus(playable.videoId)
            repository.saveToHistory(playable)

            val cachedUrl = streamUrlCache[playable.videoId]
            if (cachedUrl != null) {
                startPlayback(cachedUrl)
            } else {
                repository.getAudioStreamUrl(playable.videoId)
                    .onSuccess { url ->
                        streamUrlCache[playable.videoId] = url
                        startPlayback(url)
                    }
                    .onFailure { error ->
                        _uiState.value = _uiState.value.copy(
                            isLoadingStream = false,
                            error = ErrorMessages.friendly(error.localizedMessage),
                        )
                    }
            }

            // Pre-warm next track stream URL for instant skip
            _uiState.value.queue.getOrNull(index + 1)?.let { prewarmTrack(it) }

            // Endless radio continuation when approaching the end of the queue
            val currentQueue = _uiState.value.queue
            if (index >= currentQueue.size - 2 && !isAppendingRadio) {
                val tailSeed = currentQueue.lastOrNull()?.videoId ?: playable.videoId
                appendRadioContinuation(tailSeed)
            }
        }
    }

    fun playNextOnlineSong() {
        val state = _uiState.value
        val queue = state.queue
        if (queue.isEmpty()) return
        val nextIndex = if (state.queueIndex + 1 < queue.size) state.queueIndex + 1 else 0
        playSongFromQueue(nextIndex)
    }

    fun playPreviousOnlineSong() {
        val state = _uiState.value
        val queue = state.queue
        if (queue.isEmpty()) return
        val prevIndex = if (state.queueIndex - 1 >= 0) state.queueIndex - 1 else queue.size - 1
        playSongFromQueue(prevIndex)
    }

    private fun loadRelatedSongs(videoId: String) {
        viewModelScope.launch {
            repository.getRadioQueue(videoId, limit = 35)
                .onSuccess { radio ->
                    val currentSong = _uiState.value.currentSong ?: return@onSuccess
                    if (currentSong.videoId != videoId) return@onSuccess
                    val updatedQueue = listOf(currentSong) + radio
                    _uiState.value = _uiState.value.copy(
                        queue = updatedQueue,
                        queueIndex = 0,
                    )
                    updatedQueue.getOrNull(1)?.let { prewarmTrack(it) }
                }
        }
    }

    private fun appendRadioContinuation(seedVideoId: String) {
        isAppendingRadio = true
        viewModelScope.launch {
            try {
                val existingIds = _uiState.value.queue.map { it.videoId }.toSet()
                val more = repository.getRadioQueue(
                    seedVideoId = seedVideoId,
                    limit = 20,
                    excludeIds = existingIds,
                ).getOrDefault(emptyList())
                if (more.isNotEmpty()) {
                    _uiState.value = _uiState.value.copy(
                        queue = _uiState.value.queue + more,
                    )
                }
            } finally {
                isAppendingRadio = false
            }
        }
    }

    private fun prewarmTrack(song: SongItem) {
        viewModelScope.launch {
            val playable = repository.ensurePlayableSong(song)
            if (playable.videoId.startsWith("am:")) return@launch
            if (streamUrlCache.containsKey(playable.videoId)) return@launch
            repository.getAudioStreamUrl(playable.videoId).onSuccess { url ->
                streamUrlCache[playable.videoId] = url
            }
        }
    }

    private fun startPlayback(url: String) {
        val player = getOrCreatePlayer()
        player.stop()
        player.clearMediaItems()
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
        player.play()
        _uiState.value = _uiState.value.copy(
            resolvedStreamUrl = url,
            isLoadingStream = false,
            isPlaying = true,
            position = 0L,
            duration = 0L,
        )
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekTo(position: Long) {
        exoPlayer?.seekTo(position)
        _uiState.value = _uiState.value.copy(position = position)
    }

    fun updatePosition() {
        val player = exoPlayer ?: return
        _uiState.value = _uiState.value.copy(position = player.currentPosition)
    }

    private suspend fun checkFavoriteStatus(videoId: String) {
        val isFav = repository.isFavorite(videoId)
        _uiState.value = _uiState.value.copy(isFavorite = isFav)
    }

    fun toggleFavorite() {
        val song = _uiState.value.currentSong ?: return
        val newFav = !_uiState.value.isFavorite
        _uiState.value = _uiState.value.copy(isFavorite = newFav)
        viewModelScope.launch {
            repository.toggleFavoriteForSong(song)
        }
    }

    fun clearPlayer() {
        exoPlayer?.stop()
        exoPlayer?.clearMediaItems()
        _uiState.value = OnlinePlayerUiState()
    }

    override fun onCleared() {
        super.onCleared()
        exoPlayer?.release()
        exoPlayer = null
    }
}
