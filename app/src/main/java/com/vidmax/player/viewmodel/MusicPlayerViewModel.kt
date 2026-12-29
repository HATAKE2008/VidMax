package com.vidmax.player.viewmodel

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.vidmax.player.R
import com.vidmax.player.data.model.LyricLine
import com.vidmax.player.data.model.OnlineDownloadStatus
import com.vidmax.player.data.model.OnlineRepeatMode
import com.vidmax.player.data.model.SongItem
import com.vidmax.player.data.repository.AudioStreamCandidate
import com.vidmax.player.data.repository.MusicRepository
import com.vidmax.player.service.PlaybackSessionBridge
import com.vidmax.player.service.QueueForwardingPlayer
import com.vidmax.player.ui.components.resolveArtworkUrls
import com.vidmax.player.utils.ErrorMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    val sourceLabel: String = "Radio",
    val isShuffleEnabled: Boolean = false,
    val repeatMode: OnlineRepeatMode = OnlineRepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val isBoostEnabled: Boolean = false,
    val sleepTimerRemainingSec: Int = 0,
    val sleepAfterCurrentTrack: Boolean = false,
    val isLoadingLyrics: Boolean = false,
    val syncedLyrics: List<LyricLine> = emptyList(),
    val plainLyrics: String? = null,
    val downloadStatus: OnlineDownloadStatus = OnlineDownloadStatus.IDLE,
    val downloadProgress: Float = 0f,
    val downloadingSong: SongItem? = null,
    val downloadedVideoIds: Set<String> = emptySet(),
)

@HiltViewModel
class MusicPlayerViewModel @Inject constructor(
    application: Application,
    private val repository: MusicRepository,
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(OnlinePlayerUiState())
    val uiState: StateFlow<OnlinePlayerUiState> = _uiState.asStateFlow()

    private val streamCandidatesCache = mutableMapOf<String, List<AudioStreamCandidate>>()
    private var activeCandidates: List<AudioStreamCandidate> = emptyList()
    private var activeCandidateIndex: Int = 0
    private var attemptedAlternateRescue: Boolean = false
    private val downloadedIds = mutableSetOf<String>()
    private var unshuffledQueue: List<SongItem> = emptyList()

    private var exoPlayer: ExoPlayer? = null
    private var forwardingPlayer: QueueForwardingPlayer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var lastAudioSessionId: Int = 0

    private var positionTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var lyricsJob: Job? = null
    private var downloadJob: Job? = null
    private var isAppendingRadio = false

    private fun buildCurrentMetadata(song: SongItem? = _uiState.value.currentSong): MediaMetadata {
        if (song == null) return MediaMetadata.EMPTY
        val (primaryArt, secondaryArt) = resolveArtworkUrls(song.videoId, song.thumbnailUrl)
        val artUrl = primaryArt ?: secondaryArt
        val builder = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(_uiState.value.sourceLabel)
        if (!artUrl.isNullOrBlank()) {
            runCatching { builder.setArtworkUri(Uri.parse(artUrl)) }
        }
        return builder.build()
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun createYouTubeMediaSourceFactory(): DefaultMediaSourceFactory {
        val baseHttpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(20_000)

        val clientAwareFactory = DataSource.Factory {
            val delegate: HttpDataSource = baseHttpFactory.createDataSource()
            object : DataSource {
                override fun addTransferListener(transferListener: TransferListener) {
                    delegate.addTransferListener(transferListener)
                }

                override fun open(dataSpec: DataSpec): Long {
                    val (ua, isWeb) = MusicRepository.resolveClientInfo(dataSpec.uri.toString())
                    delegate.setRequestProperty("User-Agent", ua)
                    if (isWeb) {
                        delegate.setRequestProperty("Origin", "https://www.youtube.com")
                        delegate.setRequestProperty("Referer", "https://www.youtube.com/")
                    } else {
                        delegate.clearRequestProperty("Origin")
                        delegate.clearRequestProperty("Referer")
                    }
                    return delegate.open(dataSpec)
                }

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                    delegate.read(buffer, offset, length)

                override fun getUri(): Uri? = delegate.uri

                override fun getResponseHeaders(): Map<String, List<String>> = delegate.responseHeaders

                override fun close() {
                    delegate.close()
                }
            }
        }
        return DefaultMediaSourceFactory(clientAwareFactory)
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private fun getOrCreatePlayer(): ExoPlayer {
        if (exoPlayer == null) {
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build()
            val player = ExoPlayer.Builder(getApplication())
                .setMediaSourceFactory(createYouTubeMediaSourceFactory())
                .setAudioAttributes(audioAttrs, true)
                .setHandleAudioBecomingNoisy(true)
                .build()
                .apply {
                    addListener(object : Player.Listener {
                        override fun onPlaybackStateChanged(playbackState: Int) {
                            if (playbackState == Player.STATE_READY) {
                                _uiState.value = _uiState.value.copy(
                                    duration = duration.coerceAtLeast(0L),
                                    error = null,
                                )
                                applyBoostForSession(audioSessionId)
                            } else if (playbackState == Player.STATE_ENDED) {
                                handleTrackEnded()
                            }
                        }

                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            _uiState.value = _uiState.value.copy(isPlaying = isPlaying)
                            if (isPlaying) startPositionTicker() else stopPositionTicker()
                        }

                        override fun onPlayerError(error: PlaybackException) {
                            stopPositionTicker()
                            val nextIdx = activeCandidateIndex + 1
                            if (nextIdx < activeCandidates.size) {
                                activeCandidateIndex = nextIdx
                                val fallbackUrl = activeCandidates[nextIdx].url
                                _uiState.value = _uiState.value.copy(
                                    isLoadingStream = true,
                                    error = null,
                                )
                                startPlayback(fallbackUrl)
                                return
                            }

                            val currentSong = _uiState.value.currentSong
                            if (!attemptedAlternateRescue && currentSong != null) {
                                attemptedAlternateRescue = true
                                streamCandidatesCache.remove(currentSong.videoId)
                                _uiState.value = _uiState.value.copy(
                                    isLoadingStream = true,
                                    error = null,
                                )
                                viewModelScope.launch {
                                    repository.resolvePlayableStreams(
                                        song = currentSong,
                                        allowAlternateRescue = true,
                                        forceAlternateFirst = true,
                                    ).onSuccess { resolved ->
                                        if (_uiState.value.currentSong?.videoId == currentSong.videoId &&
                                            resolved.candidates.isNotEmpty()
                                        ) {
                                            streamCandidatesCache[currentSong.videoId] = resolved.candidates
                                            activeCandidates = resolved.candidates
                                            activeCandidateIndex = 0
                                            startPlayback(resolved.candidates[0].url)
                                        } else {
                                            _uiState.value = _uiState.value.copy(
                                                isLoadingStream = false,
                                                isPlaying = false,
                                                error = ErrorMessages.friendly(error.localizedMessage),
                                            )
                                        }
                                    }.onFailure {
                                        _uiState.value = _uiState.value.copy(
                                            isLoadingStream = false,
                                            isPlaying = false,
                                            error = ErrorMessages.friendly(error.localizedMessage),
                                        )
                                    }
                                }
                                return
                            }

                            _uiState.value = _uiState.value.copy(
                                isLoadingStream = false,
                                isPlaying = false,
                                error = ErrorMessages.friendly(error.localizedMessage),
                            )
                        }
                    })
                }
            exoPlayer = player
            forwardingPlayer = QueueForwardingPlayer(
                player = player,
                onNext = { playNextOnlineSong() },
                onPrevious = { playPreviousOnlineSong() },
                onStop = { clearPlayer() },
                fallbackMetadata = { buildCurrentMetadata() },
            )
        }
        return exoPlayer!!
    }

    private fun handleTrackEnded() {
        val state = _uiState.value
        if (state.sleepAfterCurrentTrack) {
            _uiState.value = state.copy(
                sleepAfterCurrentTrack = false,
                sleepTimerRemainingSec = 0,
                isPlaying = false,
            )
            exoPlayer?.pause()
            exoPlayer?.seekTo(0L)
            return
        }
        when (state.repeatMode) {
            OnlineRepeatMode.ONE -> {
                seekTo(0L)
                exoPlayer?.play()
            }
            OnlineRepeatMode.ALL -> {
                if (state.queue.isEmpty()) return
                val nextIndex = if (state.queueIndex + 1 < state.queue.size) state.queueIndex + 1 else 0
                playSongFromQueue(nextIndex)
            }
            OnlineRepeatMode.OFF -> {
                if (state.queueIndex + 1 < state.queue.size) {
                    playSongFromQueue(state.queueIndex + 1)
                } else {
                    stopPositionTicker()
                    _uiState.value = state.copy(isPlaying = false)
                }
            }
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = viewModelScope.launch {
            while (true) {
                val player = exoPlayer
                if (player != null) {
                    val dur = player.duration.takeIf { it > 0L } ?: _uiState.value.duration
                    _uiState.value = _uiState.value.copy(
                        position = player.currentPosition.coerceAtLeast(0L),
                        duration = dur,
                    )
                }
                delay(200)
            }
        }
    }

    private fun stopPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = null
    }

    fun playSong(song: SongItem) {
        unshuffledQueue = emptyList()
        _uiState.value = _uiState.value.copy(
            currentSong = song,
            isLoadingStream = true,
            error = null,
            queue = listOf(song),
            queueIndex = 0,
            sourceLabel = "Radio",
            isShuffleEnabled = false,
            syncedLyrics = emptyList(),
            plainLyrics = null,
            isLoadingLyrics = true,
            downloadStatus = if (song.videoId in downloadedIds) OnlineDownloadStatus.SAVED else OnlineDownloadStatus.IDLE,
            downloadProgress = 0f,
        )

        viewModelScope.launch {
            val playable = repository.ensurePlayableSong(song)
            if (playable.videoId.startsWith("am:")) {
                _uiState.value = _uiState.value.copy(
                    isLoadingStream = false,
                    isLoadingLyrics = false,
                    error = "Could not match playable stream for ${song.title}",
                )
                return@launch
            }

            _uiState.value = _uiState.value.copy(
                currentSong = playable,
                queue = listOf(playable),
                queueIndex = 0,
                downloadStatus = if (playable.videoId in downloadedIds) OnlineDownloadStatus.SAVED else OnlineDownloadStatus.IDLE,
            )
            checkFavoriteStatus(playable.videoId)
            repository.saveToHistory(playable)
            loadLyricsFor(playable)

            val cached = streamCandidatesCache[playable.videoId]?.filterNot { it.isExpired() }.orEmpty()
            if (cached.isNotEmpty()) {
                if (_uiState.value.currentSong?.videoId == playable.videoId) {
                    activeCandidates = cached
                    activeCandidateIndex = 0
                    attemptedAlternateRescue = false
                    startPlayback(cached[0].url)
                }
                loadRelatedSongs(playable.videoId)
                return@launch
            }

            repository.resolvePlayableStreams(playable, allowAlternateRescue = true)
                .onSuccess { resolved ->
                    streamCandidatesCache[playable.videoId] = resolved.candidates
                    if (_uiState.value.currentSong?.videoId == playable.videoId) {
                        activeCandidates = resolved.candidates
                        activeCandidateIndex = 0
                        attemptedAlternateRescue = (resolved.streamVideoId != playable.videoId)
                        startPlayback(resolved.candidates[0].url)
                    }
                    loadRelatedSongs(playable.videoId)
                }
                .onFailure { error ->
                    if (_uiState.value.currentSong?.videoId == playable.videoId) {
                        _uiState.value = _uiState.value.copy(
                            isLoadingStream = false,
                            error = ErrorMessages.friendly(error.localizedMessage),
                        )
                    }
                }
        }
    }

    fun retryCurrentSong() {
        val song = _uiState.value.currentSong ?: return
        streamCandidatesCache.remove(song.videoId)
        activeCandidates = emptyList()
        activeCandidateIndex = 0
        attemptedAlternateRescue = false
        val idx = _uiState.value.queueIndex
        if (idx in _uiState.value.queue.indices) {
            playSongFromQueue(idx)
        } else {
            playSong(song)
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

    fun removeFromQueue(index: Int) {
        val state = _uiState.value
        if (index !in state.queue.indices || index == state.queueIndex) return
        val updated = state.queue.toMutableList().apply { removeAt(index) }
        val newCurrentIdx = if (index < state.queueIndex) state.queueIndex - 1 else state.queueIndex
        _uiState.value = state.copy(
            queue = updated,
            queueIndex = newCurrentIdx.coerceIn(0, (updated.size - 1).coerceAtLeast(0)),
        )
    }

    fun playQueue(songs: List<SongItem>, startIndex: Int = 0, sourceLabel: String = "Queue") {
        if (songs.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, songs.lastIndex)
        unshuffledQueue = songs
        _uiState.value = _uiState.value.copy(
            queue = songs,
            queueIndex = safeIndex,
            sourceLabel = sourceLabel,
            isShuffleEnabled = false,
        )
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
            syncedLyrics = emptyList(),
            plainLyrics = null,
            isLoadingLyrics = true,
            downloadStatus = if (rawSong.videoId in downloadedIds) OnlineDownloadStatus.SAVED else OnlineDownloadStatus.IDLE,
            downloadProgress = 0f,
        )

        viewModelScope.launch {
            val playable = repository.ensurePlayableSong(rawSong)
            if (playable.videoId.startsWith("am:")) {
                _uiState.value = _uiState.value.copy(
                    isLoadingStream = false,
                    isLoadingLyrics = false,
                    error = "Could not match playable stream for ${rawSong.title}",
                )
                return@launch
            }

            if (playable.videoId != rawSong.videoId) {
                val updatedQueue = _uiState.value.queue.toMutableList()
                if (index in updatedQueue.indices) updatedQueue[index] = playable
                _uiState.value = _uiState.value.copy(
                    currentSong = playable,
                    queue = updatedQueue,
                    downloadStatus = if (playable.videoId in downloadedIds) OnlineDownloadStatus.SAVED else OnlineDownloadStatus.IDLE,
                )
            }

            checkFavoriteStatus(playable.videoId)
            repository.saveToHistory(playable)
            loadLyricsFor(playable)

            val cached = streamCandidatesCache[playable.videoId]?.filterNot { it.isExpired() }.orEmpty()
            if (cached.isNotEmpty()) {
                if (_uiState.value.currentSong?.videoId == playable.videoId) {
                    activeCandidates = cached
                    activeCandidateIndex = 0
                    attemptedAlternateRescue = false
                    startPlayback(cached[0].url)
                }
            } else {
                repository.resolvePlayableStreams(playable, allowAlternateRescue = true)
                    .onSuccess { resolved ->
                        streamCandidatesCache[playable.videoId] = resolved.candidates
                        if (_uiState.value.currentSong?.videoId == playable.videoId) {
                            activeCandidates = resolved.candidates
                            activeCandidateIndex = 0
                            attemptedAlternateRescue = (resolved.streamVideoId != playable.videoId)
                            startPlayback(resolved.candidates[0].url)
                        }
                    }
                    .onFailure { error ->
                        if (_uiState.value.currentSong?.videoId == playable.videoId) {
                            _uiState.value = _uiState.value.copy(
                                isLoadingStream = false,
                                error = ErrorMessages.friendly(error.localizedMessage),
                            )
                        }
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
        if (state.position > 4_000L) {
            seekTo(0L)
            return
        }
        val prevIndex = if (state.queueIndex - 1 >= 0) state.queueIndex - 1 else queue.size - 1
        playSongFromQueue(prevIndex)
    }

    fun toggleShuffle() {
        val state = _uiState.value
        val current = state.currentSong ?: return
        if (state.queue.size <= 1) {
            _uiState.value = state.copy(isShuffleEnabled = !state.isShuffleEnabled)
            return
        }
        if (!state.isShuffleEnabled) {
            unshuffledQueue = state.queue
            val rest = state.queue.filterIndexed { idx, _ -> idx != state.queueIndex }.shuffled()
            _uiState.value = state.copy(
                isShuffleEnabled = true,
                queue = listOf(current) + rest,
                queueIndex = 0,
            )
        } else {
            val restored = unshuffledQueue.ifEmpty { state.queue }
            val restoredIdx = restored.indexOfFirst { it.videoId == current.videoId }.coerceAtLeast(0)
            _uiState.value = state.copy(
                isShuffleEnabled = false,
                queue = restored,
                queueIndex = restoredIdx,
            )
        }
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            OnlineRepeatMode.OFF -> OnlineRepeatMode.ALL
            OnlineRepeatMode.ALL -> OnlineRepeatMode.ONE
            OnlineRepeatMode.ONE -> OnlineRepeatMode.OFF
        }
        _uiState.value = _uiState.value.copy(repeatMode = next)
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        exoPlayer?.setPlaybackSpeed(clamped)
        _uiState.value = _uiState.value.copy(playbackSpeed = clamped)
    }

    fun toggleAudioBoost() {
        val newEnabled = !_uiState.value.isBoostEnabled
        _uiState.value = _uiState.value.copy(isBoostEnabled = newEnabled)
        exoPlayer?.let { applyBoostForSession(it.audioSessionId) }
    }

    private fun applyBoostForSession(sessionId: Int) {
        if (sessionId <= 0) return
        val enabled = _uiState.value.isBoostEnabled
        runCatching {
            if (loudnessEnhancer == null || lastAudioSessionId != sessionId) {
                loudnessEnhancer?.release()
                loudnessEnhancer = LoudnessEnhancer(sessionId)
                lastAudioSessionId = sessionId
            }
            loudnessEnhancer?.setTargetGain(if (enabled) 900 else 0)
            loudnessEnhancer?.enabled = enabled
        }
    }

    fun setSleepTimer(minutes: Int, endOfTrack: Boolean = false) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (endOfTrack) {
            _uiState.value = _uiState.value.copy(
                sleepAfterCurrentTrack = true,
                sleepTimerRemainingSec = 0,
            )
            return
        }
        if (minutes <= 0) {
            _uiState.value = _uiState.value.copy(
                sleepAfterCurrentTrack = false,
                sleepTimerRemainingSec = 0,
            )
            return
        }
        val totalSec = minutes * 60
        _uiState.value = _uiState.value.copy(
            sleepAfterCurrentTrack = false,
            sleepTimerRemainingSec = totalSec,
        )
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSec
            while (remaining > 0) {
                delay(1000)
                remaining--
                _uiState.value = _uiState.value.copy(sleepTimerRemainingSec = remaining)
            }
            exoPlayer?.pause()
            _uiState.value = _uiState.value.copy(
                sleepTimerRemainingSec = 0,
                isPlaying = false,
            )
        }
    }

    private fun loadLyricsFor(song: SongItem) {
        lyricsJob?.cancel()
        lyricsJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoadingLyrics = true)
            val payload = repository.fetchLyrics(song)
            if (_uiState.value.currentSong?.videoId == song.videoId) {
                _uiState.value = _uiState.value.copy(
                    isLoadingLyrics = false,
                    syncedLyrics = payload.syncedLines,
                    plainLyrics = payload.plainLyrics,
                )
            }
        }
    }

    fun refreshLyrics() {
        val song = _uiState.value.currentSong ?: return
        loadLyricsFor(song)
    }

    private fun ensureDownloadChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val nm = getApplication<Application>().getSystemService(NotificationManager::class.java) ?: return
                val ch = NotificationChannel(
                    DOWNLOAD_CHANNEL_ID,
                    getApplication<Application>().getString(R.string.oms_action_download_song),
                    NotificationManager.IMPORTANCE_LOW,
                )
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun postDownloadNotification(
        title: String,
        progressPct: Int,
        ongoing: Boolean,
        contentText: String,
    ) {
        runCatching {
            ensureDownloadChannel()
            val app = getApplication<Application>()
            val nm = app.getSystemService(NotificationManager::class.java) ?: return
            val builder = NotificationCompat.Builder(app, DOWNLOAD_CHANNEL_ID)
                .setSmallIcon(
                    if (ongoing) android.R.drawable.stat_sys_download
                    else android.R.drawable.stat_sys_download_done
                )
                .setContentTitle(title)
                .setContentText(contentText)
                .setOnlyAlertOnce(true)
                .setOngoing(ongoing)
                .setAutoCancel(!ongoing)
            if (ongoing) {
                builder.setProgress(100, progressPct.coerceIn(0, 100), progressPct <= 4)
            } else {
                builder.setProgress(0, 0, false)
            }
            nm.notify(DOWNLOAD_NOTIFICATION_ID, builder.build())
        }
    }

    fun downloadCurrentSong(onComplete: ((Result<String>) -> Unit)? = null) {
        val song = _uiState.value.currentSong ?: return
        downloadSong(song, onComplete)
    }

    fun downloadSong(song: SongItem, onComplete: ((Result<String>) -> Unit)? = null) {
        if (_uiState.value.downloadStatus == OnlineDownloadStatus.DOWNLOADING) return
        val app = getApplication<Application>()
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                downloadStatus = OnlineDownloadStatus.DOWNLOADING,
                downloadProgress = 0.02f,
                downloadingSong = song,
            )
            postDownloadNotification(
                title = song.title,
                progressPct = 2,
                ongoing = true,
                contentText = app.getString(R.string.omp_downloading_pct, 2),
            )
            var lastNotifiedPct = 2
            val result = repository.downloadSongToMusicFolder(song) { progress ->
                val clamped = progress.coerceIn(0f, 1f)
                _uiState.value = _uiState.value.copy(downloadProgress = clamped)
                val pct = (clamped * 100f).toInt().coerceIn(0, 100)
                if (pct - lastNotifiedPct >= 3 || pct >= 93) {
                    lastNotifiedPct = pct
                    val text = if (clamped >= 0.92f) {
                        app.getString(R.string.omp_embedding_cover)
                    } else {
                        app.getString(R.string.omp_downloading_pct, pct)
                    }
                    postDownloadNotification(
                        title = song.title,
                        progressPct = pct,
                        ongoing = true,
                        contentText = text,
                    )
                }
            }
            result.onSuccess { savedPath ->
                downloadedIds.add(song.videoId)
                val updatedIds = downloadedIds.toSet()
                _uiState.value = _uiState.value.copy(
                    downloadStatus = if (_uiState.value.currentSong?.videoId == song.videoId || _uiState.value.downloadingSong?.videoId == song.videoId) {
                        OnlineDownloadStatus.SAVED
                    } else {
                        _uiState.value.downloadStatus
                    },
                    downloadProgress = 1f,
                    downloadingSong = null,
                    downloadedVideoIds = updatedIds,
                )
                postDownloadNotification(
                    title = song.title,
                    progressPct = 100,
                    ongoing = false,
                    contentText = app.getString(R.string.omp_download_saved, savedPath),
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    downloadStatus = OnlineDownloadStatus.ERROR,
                    downloadProgress = 0f,
                    downloadingSong = null,
                )
                postDownloadNotification(
                    title = song.title,
                    progressPct = 0,
                    ongoing = false,
                    contentText = err.localizedMessage ?: app.getString(R.string.omp_download_failed),
                )
            }
            onComplete?.invoke(result)
        }
    }

    companion object {
        private const val DOWNLOAD_CHANNEL_ID = "vidmax_download_channel"
        private const val DOWNLOAD_NOTIFICATION_ID = 2002
    }

    private fun loadRelatedSongs(videoId: String) {
        viewModelScope.launch {
            repository.getRadioQueue(videoId, limit = 35)
                .onSuccess { radio ->
                    val currentSong = _uiState.value.currentSong ?: return@onSuccess
                    if (currentSong.videoId != videoId) return@onSuccess
                    val updatedQueue = listOf(currentSong) + radio
                    unshuffledQueue = updatedQueue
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
                    val updated = _uiState.value.queue + more
                    _uiState.value = _uiState.value.copy(queue = updated)
                    if (unshuffledQueue.isNotEmpty()) {
                        unshuffledQueue = (unshuffledQueue + more).distinctBy { it.videoId }
                    }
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
            val existing = streamCandidatesCache[playable.videoId]?.filterNot { it.isExpired() }.orEmpty()
            if (existing.isNotEmpty()) return@launch
            repository.resolvePlayableStreams(playable, allowAlternateRescue = false)
                .onSuccess { resolved ->
                    streamCandidatesCache[playable.videoId] = resolved.candidates
                }
        }
    }

    private fun startPlayback(url: String) {
        val player = getOrCreatePlayer()
        val song = _uiState.value.currentSong
        val mediaItem = MediaItem.Builder()
            .setUri(url)
            .apply { if (song != null) setMediaId(song.videoId) }
            .setMediaMetadata(buildCurrentMetadata(song))
            .build()
        player.setMediaItem(mediaItem)
        player.setPlaybackSpeed(_uiState.value.playbackSpeed)
        player.prepare()
        player.play()
        applyBoostForSession(player.audioSessionId)
        forwardingPlayer?.let { wrapped ->
            PlaybackSessionBridge.activatePlayer(
                context = getApplication(),
                player = wrapped,
                onStop = { clearPlayer() },
            )
        }
        _uiState.value = _uiState.value.copy(
            resolvedStreamUrl = url,
            isLoadingStream = false,
            isPlaying = true,
            error = null,
            position = 0L,
            duration = 0L,
        )
    }

    fun togglePlayPause() {
        val player = exoPlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            forwardingPlayer?.let { wrapped ->
                PlaybackSessionBridge.activatePlayer(
                    context = getApplication(),
                    player = wrapped,
                    onStop = { clearPlayer() },
                )
            }
            player.play()
        }
    }

    fun seekTo(position: Long) {
        val safePos = position.coerceAtLeast(0L)
        exoPlayer?.seekTo(safePos)
        _uiState.value = _uiState.value.copy(position = safePos)
    }

    fun updatePosition() {
        val player = exoPlayer ?: return
        _uiState.value = _uiState.value.copy(position = player.currentPosition.coerceAtLeast(0L))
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
        stopPositionTicker()
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        lyricsJob?.cancel()
        lyricsJob = null
        PlaybackSessionBridge.deactivatePlayer(getApplication(), forwardingPlayer)
        exoPlayer?.stop()
        exoPlayer?.clearMediaItems()
        activeCandidates = emptyList()
        activeCandidateIndex = 0
        attemptedAlternateRescue = false
        unshuffledQueue = emptyList()
        _uiState.value = OnlinePlayerUiState()
    }

    override fun onCleared() {
        super.onCleared()
        stopPositionTicker()
        sleepTimerJob?.cancel()
        lyricsJob?.cancel()
        downloadJob?.cancel()
        PlaybackSessionBridge.deactivatePlayer(getApplication(), forwardingPlayer)
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        exoPlayer?.release()
        exoPlayer = null
        forwardingPlayer = null
    }
}
