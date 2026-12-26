package com.vidmax.player.service

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi

/**
 * Wraps a single-item [ExoPlayer] managed by a Kotlin queue so Media3's
 * [androidx.media3.session.MediaSession] and Android Control Center always
 * advertise enabled Next, Previous, Play/Pause, Seek, and Stop controls.
 */
@OptIn(UnstableApi::class)
class QueueForwardingPlayer(
    player: Player,
    private val onNext: () -> Unit,
    private val onPrevious: () -> Unit,
    private val onStop: () -> Unit,
    private val fallbackMetadata: () -> MediaMetadata,
) : ForwardingPlayer(player) {

    private val extraCommands = intArrayOf(
        Player.COMMAND_PLAY_PAUSE,
        Player.COMMAND_SEEK_TO_NEXT,
        Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        Player.COMMAND_SEEK_TO_PREVIOUS,
        Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
        Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
        Player.COMMAND_STOP,
        Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
        Player.COMMAND_GET_METADATA,
        Player.COMMAND_GET_TIMELINE,
    )

    override fun getAvailableCommands(): Player.Commands {
        return super.getAvailableCommands()
            .buildUpon()
            .addAll(*extraCommands)
            .build()
    }

    override fun isCommandAvailable(command: Int): Boolean {
        return command in extraCommands || super.isCommandAvailable(command)
    }

    override fun hasNextMediaItem(): Boolean = true

    override fun hasPreviousMediaItem(): Boolean = true

    @Suppress("OVERRIDE_DEPRECATION")
    override fun hasNext(): Boolean = true

    @Suppress("OVERRIDE_DEPRECATION")
    override fun hasPrevious(): Boolean = true

    override fun seekToNext() {
        onNext()
    }

    override fun seekToNextMediaItem() {
        onNext()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun next() {
        onNext()
    }

    override fun seekToPrevious() {
        onPrevious()
    }

    override fun seekToPreviousMediaItem() {
        onPrevious()
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun previous() {
        onPrevious()
    }

    override fun stop() {
        onStop()
    }

    override fun getMediaMetadata(): MediaMetadata {
        val base = super.getMediaMetadata()
        return if (!base.title.isNullOrBlank()) base else fallbackMetadata()
    }
}

/**
 * Coordinates the currently active audio player (online stream or local library)
 * with the single [AudioService] [androidx.media3.session.MediaSessionService].
 */
object PlaybackSessionBridge {
    const val ACTION_STOP_PLAYBACK = "com.vidmax.player.action.STOP_PLAYBACK"
    const val ACTION_REFRESH_SESSION = "com.vidmax.player.action.REFRESH_SESSION"

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    var activePlayer: Player? = null
        private set

    @Volatile
    private var activeStopCallback: (() -> Unit)? = null

    @Volatile
    private var serviceListener: ((Player?) -> Unit)? = null

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    fun setServiceListener(listener: (Player?) -> Unit) {
        serviceListener = listener
    }

    fun clearServiceListener(listener: (Player?) -> Unit) {
        if (serviceListener === listener) {
            serviceListener = null
        }
    }

    fun activatePlayer(
        context: Context,
        player: Player,
        onStop: () -> Unit,
    ) {
        runOnMain {
            val previous = activePlayer
            if (previous != null && previous !== player) {
                runCatching { previous.pause() }
            }
            activePlayer = player
            activeStopCallback = onStop

            val listener = serviceListener
            if (listener != null) {
                listener(player)
            } else {
                val appCtx = context.applicationContext
                runCatching {
                    appCtx.startService(
                        Intent(appCtx, AudioService::class.java).apply {
                            action = ACTION_REFRESH_SESSION
                        }
                    )
                }
            }
        }
    }

    fun deactivatePlayer(context: Context, player: Player?) {
        runOnMain {
            if (player != null && activePlayer !== player) return@runOnMain
            activePlayer = null
            activeStopCallback = null
            val listener = serviceListener
            if (listener != null) {
                listener(null)
            } else {
                val appCtx = context.applicationContext
                runCatching { appCtx.stopService(Intent(appCtx, AudioService::class.java)) }
            }
        }
    }

    fun requestStop() {
        runOnMain {
            val stopCb = activeStopCallback
            if (stopCb != null) {
                stopCb()
            } else {
                activePlayer?.pause()
                activePlayer = null
                serviceListener?.invoke(null)
            }
        }
    }
}
