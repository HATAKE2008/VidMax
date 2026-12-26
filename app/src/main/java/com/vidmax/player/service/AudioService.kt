package com.vidmax.player.service

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.vidmax.player.MainActivity
import com.vidmax.player.R

@OptIn(UnstableApi::class)
class AudioService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    private lateinit var stopCommand: SessionCommand
    private lateinit var stopButton: CommandButton

    private val bridgeListener: (Player?) -> Unit = { player ->
        applyPlayer(player)
    }

    override fun onCreate() {
        super.onCreate()

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.svc_channel_audio_playback)
            .setNotificationId(NOTIFICATION_ID)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_tabler_music)
            }
        setMediaNotificationProvider(notificationProvider)

        stopCommand = SessionCommand(PlaybackSessionBridge.ACTION_STOP_PLAYBACK, Bundle.EMPTY)
        stopButton = CommandButton.Builder(CommandButton.ICON_STOP)
            .setSessionCommand(stopCommand)
            .setDisplayName(getString(R.string.svc_action_stop))
            .setEnabled(true)
            .build()

        PlaybackSessionBridge.setServiceListener(bridgeListener)
        PlaybackSessionBridge.activePlayer?.let { applyPlayer(it) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == PlaybackSessionBridge.ACTION_STOP_PLAYBACK) {
            PlaybackSessionBridge.requestStop()
            return START_NOT_STICKY
        }
        if (intent?.action == PlaybackSessionBridge.ACTION_REFRESH_SESSION) {
            PlaybackSessionBridge.activePlayer?.let { applyPlayer(it) }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        if (mediaSession == null) {
            PlaybackSessionBridge.activePlayer?.let { applyPlayer(it) }
        }
        return mediaSession
    }

    private fun applyPlayer(player: Player?) {
        if (player == null) {
            releaseCurrentSession()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val existing = mediaSession
        if (existing != null) {
            if (existing.player !== player) {
                existing.setPlayer(player)
            }
            existing.setCustomLayout(listOf(stopButton))
            onUpdateNotification(existing, player.playWhenReady || player.isPlaying)
            return
        }

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(stopCommand)
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS)
                    .setCustomLayout(listOf(stopButton))
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                if (customCommand.customAction == PlaybackSessionBridge.ACTION_STOP_PLAYBACK) {
                    PlaybackSessionBridge.requestStop()
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                return super.onCustomCommand(session, controller, customCommand, args)
            }
        }

        val session = MediaSession.Builder(this, player)
            .setId(SESSION_ID)
            .setSessionActivity(sessionActivity)
            .setCallback(callback)
            .setCustomLayout(listOf(stopButton))
            .build()

        mediaSession = session
        addSession(session)
        onUpdateNotification(session, player.playWhenReady || player.isPlaying)
    }

    private fun releaseCurrentSession() {
        mediaSession?.let { session ->
            runCatching { removeSession(session) }
            runCatching { session.release() }
        }
        mediaSession = null
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            releaseCurrentSession()
            stopSelf()
        }
    }

    override fun onDestroy() {
        PlaybackSessionBridge.clearServiceListener(bridgeListener)
        releaseCurrentSession()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "vidmax_audio_channel"
        private const val NOTIFICATION_ID = 1001
        private const val SESSION_ID = "vidmax_media_session"
    }
}
