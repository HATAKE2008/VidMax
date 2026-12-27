@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)
package com.vidmax.player.ui.screen

import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidmax.player.R
import com.vidmax.player.data.model.OnlineDownloadStatus
import com.vidmax.player.data.model.OnlineRepeatMode
import com.vidmax.player.data.model.SongItem
import com.vidmax.player.ui.components.ArtworkImage
import com.vidmax.player.ui.components.ArtworkVisualTheme
import com.vidmax.player.ui.components.rememberArtworkVisualTheme
import com.vidmax.player.viewmodel.MusicPlayerViewModel
import com.vidmax.player.viewmodel.OnlinePlayerUiState
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs

private data class OnlinePlayerPalette(
    val isDark: Boolean,
    val screenBg: Color,
    val topWashColor: Color,
    val midWashColor: Color,
    val primaryAccent: Color,
    val onPrimaryAccent: Color,
    val activeContainer: Color,
    val onActiveContainer: Color,
    val controlSurface: Color,
    val dockInactiveSurface: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val sheetContainer: Color,
    val borderSubtle: Color,
    val blurredImageAlpha: Float,
)

@Composable
private fun rememberOnlinePlayerPalette(artTheme: ArtworkVisualTheme): OnlinePlayerPalette {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f

    val screenBg = colors.background
    val topWashColor = if (isDark) {
        if (artTheme.isLoaded) lerp(artTheme.primaryColor, colors.primaryContainer, 0.25f)
        else colors.primaryContainer
    } else {
        if (artTheme.isLoaded) lerp(artTheme.pastelAccentColor, colors.primaryContainer, 0.45f)
        else colors.primaryContainer
    }
    val midWashColor = if (isDark) {
        if (artTheme.isLoaded) lerp(artTheme.deepScrimColor, colors.background, 0.45f)
        else lerp(colors.surfaceContainerLow, colors.background, 0.5f)
    } else {
        lerp(colors.primaryContainer, colors.background, 0.60f)
    }
    val primaryAccent = if (isDark) {
        if (artTheme.isLoaded) lerp(artTheme.pastelAccentColor, colors.primary, 0.28f)
        else colors.primary
    } else {
        if (artTheme.isLoaded) lerp(artTheme.buttonAccentColor, colors.primary, 0.45f)
        else colors.primary
    }
    val onPrimaryAccent = if (primaryAccent.luminance() > 0.42f) Color(0xFF14161C) else Color.White
    val activeContainer = if (isDark) {
        if (artTheme.isLoaded) lerp(artTheme.actionContainerColor, colors.primaryContainer, 0.30f)
        else colors.primaryContainer
    } else {
        if (artTheme.isLoaded) lerp(artTheme.pastelAccentColor.copy(alpha = 0.40f), colors.primaryContainer, 0.55f)
        else colors.primaryContainer
    }
    val onActiveContainer = primaryAccent
    val controlSurface = lerp(colors.surfaceContainerHigh, activeContainer, if (isDark) 0.22f else 0.16f)
    val dockInactiveSurface = lerp(colors.surfaceContainer, activeContainer, if (isDark) 0.16f else 0.10f)
    val borderSubtle = colors.outlineVariant.copy(alpha = if (isDark) 0.32f else 0.50f)
    val blurredImageAlpha = if (isDark) 0.34f else 0.22f

    return OnlinePlayerPalette(
        isDark = isDark,
        screenBg = screenBg,
        topWashColor = topWashColor,
        midWashColor = midWashColor,
        primaryAccent = primaryAccent,
        onPrimaryAccent = onPrimaryAccent,
        activeContainer = activeContainer,
        onActiveContainer = onActiveContainer,
        controlSurface = controlSurface,
        dockInactiveSurface = dockInactiveSurface,
        textPrimary = colors.onBackground,
        textSecondary = colors.onSurfaceVariant,
        sheetContainer = colors.surfaceContainerLow,
        borderSubtle = borderSubtle,
        blurredImageAlpha = blurredImageAlpha,
    )
}

private fun formatPlayerMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}

private fun formatTimerBadge(remainingSec: Int): String {
    val mins = (remainingSec + 59) / 60
    return "${mins}m"
}

/**
 * Dedicated full-screen Online Music Player separated from the offline MusicPlayerScreen.
 * Original Kotlin/Compose implementation styled with a Material 3 Expressive aesthetic:
 * artwork-matched ambient glow, expressive thick pill scrubber, morphing play/pause button,
 * bottom 5-control dock, direct MediaStore download, and immersive synced lyrics mode.
 */
@Composable
fun OnlineMusicPlayerScreen(
    playerViewModel: MusicPlayerViewModel,
    onBack: () -> Unit,
    onAudioSaved: (() -> Unit)? = null,
) {
    val state by playerViewModel.uiState.collectAsState()
    val song = state.currentSong ?: return
    val context = LocalContext.current

    val artTheme = rememberArtworkVisualTheme(song.videoId, song.thumbnailUrl)
    val animPrimary by animateColorAsState(artTheme.primaryColor, tween(450), label = "ompPrimary")
    val animDeep by animateColorAsState(artTheme.deepScrimColor, tween(450), label = "ompDeep")
    val animPastel by animateColorAsState(artTheme.pastelAccentColor, tween(450), label = "ompPastel")
    val animOnPastel by animateColorAsState(artTheme.onPastelAccentColor, tween(450), label = "ompOnPastel")
    val animActionBg by animateColorAsState(artTheme.actionContainerColor, tween(450), label = "ompActionBg")

    var showLyricsView by rememberSaveable { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = showLyricsView) {
        showLyricsView = false
    }

    val handleDownload: () -> Unit = {
        Toast.makeText(
            context,
            context.getString(R.string.omp_download_started),
            Toast.LENGTH_SHORT,
        ).show()
        playerViewModel.downloadCurrentSong { result ->
            result.onSuccess { displayPath ->
                Toast.makeText(
                    context,
                    context.getString(R.string.omp_download_saved, displayPath),
                    Toast.LENGTH_LONG,
                ).show()
                onAudioSaved?.invoke()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    err.localizedMessage ?: context.getString(R.string.omp_download_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    val handleShare: () -> Unit = {
        val shareText = context.getString(
            R.string.oms_share_song_text,
            song.title,
            song.artist,
            song.videoId.removePrefix("am:"),
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, song.title))
        }
    }

    val resolvedTheme = remember(artTheme, animPrimary, animDeep, animPastel, animOnPastel, animActionBg) {
        artTheme.copy(
            primaryColor = animPrimary,
            deepScrimColor = animDeep,
            pastelAccentColor = animPastel,
            onPastelAccentColor = animOnPastel,
            actionContainerColor = animActionBg,
        )
    }
    val palette = rememberOnlinePlayerPalette(resolvedTheme)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.screenBg),
    ) {
        AnimatedContent(
            targetState = showLyricsView,
            transitionSpec = {
                fadeIn(tween(260)) togetherWith fadeOut(tween(220))
            },
            label = "onlinePlayerMode",
        ) { lyricsMode ->
            if (lyricsMode) {
                ImmersiveSyncedLyricsView(
                    song = song,
                    state = state,
                    palette = palette,
                    onBackToCover = { showLyricsView = false },
                    onTogglePlayPause = { playerViewModel.togglePlayPause() },
                    onSeekTo = { playerViewModel.seekTo(it) },
                    onRetryLyrics = { playerViewModel.refreshLyrics() },
                    onOpenOptions = { showOptionsSheet = true },
                )
            } else {
                ExpressiveCoverPlayerView(
                    song = song,
                    state = state,
                    theme = resolvedTheme,
                    palette = palette,
                    onMinimize = onBack,
                    onTogglePlayPause = { playerViewModel.togglePlayPause() },
                    onPrevious = { playerViewModel.playPreviousOnlineSong() },
                    onNext = { playerViewModel.playNextOnlineSong() },
                    onSeekTo = { playerViewModel.seekTo(it) },
                    onDownload = handleDownload,
                    onToggleFavorite = { playerViewModel.toggleFavorite() },
                    onOpenLyrics = { showLyricsView = true },
                    onToggleShuffle = { playerViewModel.toggleShuffle() },
                    onCycleRepeat = { playerViewModel.cycleRepeatMode() },
                    onOpenQueue = { showQueueSheet = true },
                    onOpenOptions = { showOptionsSheet = true },
                )
            }
        }

        if (showQueueSheet) {
            OnlineQueueSheet(
                queue = state.queue,
                currentIndex = state.queueIndex,
                palette = palette,
                onDismiss = { showQueueSheet = false },
                onSelectIndex = { idx ->
                    playerViewModel.playSongFromQueue(idx)
                },
                onRemoveIndex = { idx ->
                    playerViewModel.removeFromQueue(idx)
                },
                onStartRadio = {
                    showQueueSheet = false
                    playerViewModel.startSongRadio(song)
                },
            )
        }

        if (showOptionsSheet) {
            OnlinePlayerOptionsSheet(
                song = song,
                state = state,
                palette = palette,
                onDismiss = { showOptionsSheet = false },
                onSpeedSelect = { playerViewModel.setPlaybackSpeed(it) },
                onSleepTimerSelect = { mins, endOfTrack ->
                    playerViewModel.setSleepTimer(mins, endOfTrack)
                },
                onToggleBoost = { playerViewModel.toggleAudioBoost() },
                onStartRadio = {
                    showOptionsSheet = false
                    playerViewModel.startSongRadio(song)
                },
                onDownload = {
                    showOptionsSheet = false
                    handleDownload()
                },
                onShare = {
                    showOptionsSheet = false
                    handleShare()
                },
            )
        }
    }
}

@Composable
private fun ExpressiveCoverPlayerView(
    song: SongItem,
    state: OnlinePlayerUiState,
    theme: ArtworkVisualTheme,
    palette: OnlinePlayerPalette,
    onMinimize: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onDownload: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenLyrics: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenOptions: () -> Unit,
) {
    val sourceText = if (state.sourceLabel.equals("Radio", ignoreCase = true)) {
        stringResource(R.string.omp_source_radio)
    } else if (state.sourceLabel.equals("Queue", ignoreCase = true)) {
        stringResource(R.string.omp_source_queue)
    } else {
        state.sourceLabel
    }

    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.94f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "ompArtScale",
    )
    val playCorner by animateDpAsState(
        targetValue = if (state.isPlaying) 22.dp else 35.dp,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "ompPlayCorner",
    )

    var dragAccum by remember(song.videoId) { mutableFloatStateOf(0f) }

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-screen clipped artwork wash fading seamlessly into the app theme background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds(),
        ) {
            val bmp = theme.blurredBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(1.28f)
                        .alpha(palette.blurredImageAlpha),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.0f to palette.topWashColor.copy(alpha = if (palette.isDark) 0.66f else 0.62f),
                            0.40f to palette.midWashColor.copy(alpha = 0.86f),
                            0.74f to palette.screenBg.copy(alpha = 0.96f),
                            1.0f to palette.screenBg,
                        )
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Centered NOW PLAYING header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onMinimize, modifier = Modifier.size(40.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tabler_chevron_down),
                        contentDescription = "Minimize",
                        tint = palette.textPrimary.copy(alpha = 0.88f),
                        modifier = Modifier.size(26.dp),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.omp_now_playing),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 1.6.sp,
                        color = palette.textPrimary.copy(alpha = 0.94f),
                        maxLines = 1,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$sourceText  •  ${song.artist}",
                        fontSize = 12.5.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(modifier = Modifier.width(40.dp), contentAlignment = Alignment.CenterEnd) {
                    if (state.sleepAfterCurrentTrack) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.activeContainer)
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tabler_clock),
                                contentDescription = "Sleep timer",
                                tint = palette.onActiveContainer,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    } else if (state.sleepTimerRemainingSec > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.activeContainer)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = formatTimerBadge(state.sleepTimerRemainingSec),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.onActiveContainer,
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(0.9f))

            // Hero 1:1 swipeable album art
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .scale(artScale)
                    .shadow(
                        elevation = 28.dp,
                        shape = RoundedCornerShape(22.dp),
                        ambientColor = palette.topWashColor.copy(alpha = 0.45f),
                        spotColor = Color.Black.copy(alpha = if (palette.isDark) 0.65f else 0.25f),
                    )
                    .clip(RoundedCornerShape(22.dp))
                    .background(palette.controlSurface)
                    .pointerInput(song.videoId) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccum = 0f },
                            onHorizontalDrag = { _, delta -> dragAccum += delta },
                            onDragEnd = {
                                if (dragAccum < -110f) onNext()
                                else if (dragAccum > 110f) onPrevious()
                                dragAccum = 0f
                            },
                            onDragCancel = { dragAccum = 0f },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = song.videoId,
                    transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(240)) },
                    label = "ompHeroArt",
                ) { _ ->
                    ArtworkImage(
                        videoId = song.videoId,
                        fallbackUrl = song.thumbnailUrl,
                        contentDescription = song.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1.0f))

            // Track Info + Dual Tinted Squircle Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = song.artist,
                        fontSize = 15.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val isCurrentDownloading = state.downloadStatus == OnlineDownloadStatus.DOWNLOADING &&
                        state.downloadingSong?.videoId == song.videoId
                    val isCurrentSaved = song.videoId in state.downloadedVideoIds ||
                        (state.downloadStatus == OnlineDownloadStatus.SAVED && state.downloadingSong == null)
                    val dlPct = (state.downloadProgress * 100f).toInt().coerceIn(0, 100)
                    // Download squircle
                    Box(
                        modifier = Modifier
                            .size(width = 46.dp, height = 42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.activeContainer)
                            .clickable(enabled = state.downloadStatus != OnlineDownloadStatus.DOWNLOADING) {
                                onDownload()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            isCurrentDownloading -> {
                                Box(contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(
                                        progress = { state.downloadProgress.coerceIn(0.04f, 1f) },
                                        modifier = Modifier.size(28.dp),
                                        color = palette.onActiveContainer,
                                        trackColor = palette.onActiveContainer.copy(alpha = 0.22f),
                                        strokeWidth = 2.5.dp,
                                    )
                                    Text(
                                        text = "${dlPct.coerceIn(1, 99)}%",
                                        fontSize = 7.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = palette.onActiveContainer,
                                        maxLines = 1,
                                    )
                                }
                            }
                            isCurrentSaved -> {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tabler_check),
                                    contentDescription = "Saved",
                                    tint = palette.onActiveContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            else -> {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tabler_download),
                                    contentDescription = "Download",
                                    tint = palette.onActiveContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    // Favorite squircle
                    Box(
                        modifier = Modifier
                            .size(width = 46.dp, height = 42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.activeContainer)
                            .clickable(onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(
                                if (state.isFavorite) R.drawable.ic_tabler_heart_filled
                                else R.drawable.ic_tabler_heart
                            ),
                            contentDescription = "Favorite",
                            tint = palette.onActiveContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            val showDownloadStrip = state.downloadStatus == OnlineDownloadStatus.DOWNLOADING &&
                state.downloadingSong?.videoId == song.videoId
            AnimatedVisibility(
                visible = showDownloadStrip,
                enter = expandVertically(tween(220)) + fadeIn(tween(200)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(160)),
            ) {
                val pct = (state.downloadProgress * 100f).toInt().coerceIn(0, 100)
                val statusText = if (state.downloadProgress >= 0.92f) {
                    stringResource(R.string.omp_embedding_cover)
                } else {
                    stringResource(R.string.omp_downloading_pct, pct)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.controlSurface.copy(alpha = 0.72f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = statusText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "$pct%",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.primaryAccent,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(palette.primaryAccent.copy(alpha = 0.22f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(state.downloadProgress.coerceIn(0.03f, 1f))
                                .clip(CircleShape)
                                .background(palette.primaryAccent),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Material 3 Expressive Thick Pill Scrubber
            ExpressivePillScrubber(
                positionMs = state.position,
                durationMs = state.duration,
                accentColor = palette.primaryAccent,
                timeTextColor = palette.textSecondary,
                unplayedTrackAlpha = if (palette.isDark) 0.20f else 0.24f,
                onSeekTo = onSeekTo,
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Hero Transport Controls: Circle Prev + Wide Morphing Play/Pause + Circle Next
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(palette.controlSurface)
                        .clickable(onClick = onPrevious),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tabler_player_skip_back),
                        contentDescription = "Previous",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(70.dp)
                        .clip(RoundedCornerShape(playCorner))
                        .background(palette.primaryAccent)
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.isLoadingStream) {
                        LoadingIndicator(
                            color = palette.onPrimaryAccent,
                            modifier = Modifier.size(28.dp),
                        )
                    } else {
                        Icon(
                            painter = painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                            contentDescription = "Play/Pause",
                            tint = palette.onPrimaryAccent,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(palette.controlSurface)
                        .clickable(onClick = onNext),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tabler_player_skip_forward),
                        contentDescription = "Next",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Bottom 5-Control Dock Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val hasLyrics = state.syncedLyrics.isNotEmpty() || !state.plainLyrics.isNullOrBlank()
                DockPillButton(
                    iconRes = R.drawable.ic_tabler_typography,
                    contentDescription = stringResource(R.string.omp_lyrics_title),
                    active = hasLyrics,
                    activeBg = palette.activeContainer,
                    activeTint = palette.onActiveContainer,
                    inactiveBg = palette.dockInactiveSurface,
                    inactiveTint = palette.textPrimary.copy(alpha = 0.85f),
                    onClick = onOpenLyrics,
                    modifier = Modifier.weight(1f),
                )
                DockPillButton(
                    iconRes = R.drawable.ic_tabler_arrows_shuffle,
                    contentDescription = "Shuffle",
                    active = state.isShuffleEnabled,
                    activeBg = palette.activeContainer,
                    activeTint = palette.onActiveContainer,
                    inactiveBg = palette.dockInactiveSurface,
                    inactiveTint = palette.textPrimary.copy(alpha = 0.85f),
                    onClick = onToggleShuffle,
                    modifier = Modifier.weight(1f),
                )
                DockPillButton(
                    iconRes = if (state.repeatMode == OnlineRepeatMode.ONE) {
                        R.drawable.ic_tabler_repeat_once
                    } else {
                        R.drawable.ic_tabler_repeat
                    },
                    contentDescription = "Repeat",
                    active = state.repeatMode != OnlineRepeatMode.OFF,
                    activeBg = palette.activeContainer,
                    activeTint = palette.onActiveContainer,
                    inactiveBg = palette.dockInactiveSurface,
                    inactiveTint = palette.textPrimary.copy(alpha = 0.85f),
                    onClick = onCycleRepeat,
                    modifier = Modifier.weight(1f),
                )
                DockPillButton(
                    iconRes = R.drawable.ic_tabler_playlist,
                    contentDescription = stringResource(R.string.mps_queue),
                    active = false,
                    activeBg = palette.activeContainer,
                    activeTint = palette.onActiveContainer,
                    inactiveBg = palette.dockInactiveSurface,
                    inactiveTint = palette.textPrimary.copy(alpha = 0.85f),
                    onClick = onOpenQueue,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(palette.controlSurface)
                        .clickable(onClick = onOpenOptions),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tabler_dots_vertical),
                        contentDescription = "More options",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DockPillButton(
    iconRes: Int,
    contentDescription: String,
    active: Boolean,
    activeBg: Color,
    activeTint: Color,
    inactiveBg: Color,
    inactiveTint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (active) activeBg else inactiveBg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = if (active) activeTint else inactiveTint,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ExpressivePillScrubber(
    positionMs: Long,
    durationMs: Long,
    accentColor: Color,
    timeTextColor: Color,
    unplayedTrackAlpha: Float,
    onSeekTo: (Long) -> Unit,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val displayFraction = if (isDragging) {
        dragFraction
    } else {
        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    }
    val thumbHeightDp by animateDpAsState(
        targetValue = if (isDragging) 32.dp else 26.dp,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 500f),
        label = "scrubberThumbH",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        onSeekTo((frac * safeDuration).toLong())
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            onSeekTo((dragFraction * safeDuration).toLong())
                            isDragging = false
                        },
                        onDragCancel = { isDragging = false },
                    )
                },
        ) {
            val w = size.width
            val h = size.height
            val trackH = 12.dp.toPx()
            val trackTop = (h - trackH) / 2f
            val thumbW = 4.5.dp.toPx()
            val thumbH = thumbHeightDp.toPx()
            val gap = 6.dp.toPx()
            val thumbX = (displayFraction * w).coerceIn(thumbW / 2f, w - thumbW / 2f)
            val radius = CornerRadius(trackH / 2f, trackH / 2f)

            // Left played thick capsule
            val leftEnd = (thumbX - gap).coerceAtLeast(0f)
            if (leftEnd > 2f) {
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(0f, trackTop),
                    size = Size(leftEnd, trackH),
                    cornerRadius = radius,
                )
            }

            // Right unplayed thick capsule
            val rightStart = (thumbX + gap).coerceAtMost(w)
            if (w - rightStart > 2f) {
                drawRoundRect(
                    color = accentColor.copy(alpha = unplayedTrackAlpha),
                    topLeft = Offset(rightStart, trackTop),
                    size = Size(w - rightStart, trackH),
                    cornerRadius = radius,
                )
            }

            // End-stop indicator dot on far right
            drawCircle(
                color = accentColor,
                radius = 2.4.dp.toPx(),
                center = Offset(w - trackH / 2f, h / 2f),
            )

            // Vertical pill thumb handle
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(thumbX - thumbW / 2f, (h - thumbH) / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW / 2f, thumbW / 2f),
            )
        }

        Spacer(modifier = Modifier.height(2.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val displayPosMs = if (isDragging) (dragFraction * safeDuration).toLong() else positionMs
            Text(
                text = formatPlayerMs(displayPosMs),
                fontSize = 12.sp,
                color = timeTextColor,
            )
            Text(
                text = if (durationMs > 0L) formatPlayerMs(durationMs) else "--:--",
                fontSize = 12.sp,
                color = timeTextColor,
            )
        }
    }
}

// -----------------------------------------------------------------------------
// Immersive Synced Lyrics View (FlowTube-inspired)
// -----------------------------------------------------------------------------

@Composable
private fun ImmersiveSyncedLyricsView(
    song: SongItem,
    state: OnlinePlayerUiState,
    palette: OnlinePlayerPalette,
    onBackToCover: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onRetryLyrics: () -> Unit,
    onOpenOptions: () -> Unit,
) {
    val lyricsListState = rememberLazyListState()
    val synced = state.syncedLyrics
    val activeIdx = remember(synced, state.position) {
        if (synced.isEmpty()) -1
        else synced.indexOfLast { it.timeMs <= state.position + 180L }.coerceAtLeast(0)
    }

    LaunchedEffect(activeIdx) {
        if (activeIdx >= 0 && !lyricsListState.isScrollInProgress) {
            runCatching {
                lyricsListState.animateScrollToItem(
                    index = activeIdx,
                    scrollOffset = -220,
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.screenBg),
    ) {
        // Subtle ambient color tint wash behind lyrics
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to palette.midWashColor.copy(alpha = if (palette.isDark) 0.72f else 0.60f),
                        0.45f to palette.screenBg,
                        1.0f to palette.screenBg,
                    )
                ),
        )

        // Lyrics Body
        when {
            state.isLoadingLyrics -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        LoadingIndicator(color = palette.primaryAccent)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.omp_lyrics_loading),
                            fontSize = 14.sp,
                            color = palette.textSecondary,
                        )
                    }
                }
            }
            synced.isNotEmpty() -> {
                LazyColumn(
                    state = lyricsListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 156.dp, bottom = 180.dp, start = 28.dp, end = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    itemsIndexed(synced, key = { idx, line -> "${idx}_${line.timeMs}" }) { idx, line ->
                        val distance = if (activeIdx >= 0) abs(idx - activeIdx) else 1
                        val isActive = idx == activeIdx
                        val textColor by animateColorAsState(
                            targetValue = when {
                                isActive -> palette.primaryAccent
                                distance == 1 -> palette.textPrimary.copy(alpha = 0.40f)
                                else -> palette.textPrimary.copy(alpha = 0.20f)
                            },
                            animationSpec = tween(280),
                            label = "lyricColor",
                        )
                        val blurModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && distance >= 2) {
                            Modifier.blur(1.4.dp)
                        } else {
                            Modifier
                        }
                        Text(
                            text = line.text,
                            fontSize = if (isActive) 26.sp else 22.sp,
                            lineHeight = if (isActive) 34.sp else 30.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                            color = textColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(blurModifier)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSeekTo(line.timeMs) }
                                .padding(vertical = 4.dp, horizontal = 6.dp),
                        )
                    }
                }
            }
            !state.plainLyrics.isNullOrBlank() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(top = 128.dp, bottom = 140.dp, start = 28.dp, end = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = state.plainLyrics,
                        fontSize = 20.sp,
                        lineHeight = 32.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary.copy(alpha = 0.88f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            else -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tabler_typography),
                            contentDescription = null,
                            tint = palette.textPrimary.copy(alpha = 0.35f),
                            modifier = Modifier.size(44.dp),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.omp_lyrics_empty),
                            fontSize = 15.sp,
                            color = palette.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(onClick = onRetryLyrics) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tabler_refresh),
                                contentDescription = null,
                                tint = palette.primaryAccent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.omp_retry_lyrics),
                                color = palette.primaryAccent,
                            )
                        }
                    }
                }
            }
        }

        // Top Floating Song Capsule + Equalizer Bars
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 24.dp, end = 24.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(palette.controlSurface.copy(alpha = 0.94f))
                    .border(0.6.dp, palette.borderSubtle, CircleShape)
                    .clickable(onClick = onBackToCover)
                    .padding(start = 8.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ArtworkImage(
                    videoId = song.videoId,
                    fallbackUrl = song.thumbnailUrl,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(palette.dockInactiveSurface),
                )
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = song.title,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = song.artist,
                        fontSize = 11.5.sp,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MiniEqualizerBars(isPlaying = state.isPlaying, color = palette.primaryAccent)
            }
        }

        // Bottom Floating Controls Row
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(palette.controlSurface)
                    .clickable(onClick = onBackToCover),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_tabler_arrow_left),
                    contentDescription = "Back",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(21.dp),
                )
            }

            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(palette.primaryAccent)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = "Play/Pause",
                    tint = palette.onPrimaryAccent,
                    modifier = Modifier.size(26.dp),
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(palette.controlSurface)
                    .clickable(onClick = onOpenOptions),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_tabler_dots_vertical),
                    contentDescription = "More",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
    }
}

@Composable
private fun MiniEqualizerBars(
    isPlaying: Boolean,
    color: Color,
) {
    val transition = rememberInfiniteTransition(label = "eq")
    val bar1 by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(420, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "eq1",
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(510, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "eq2",
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(370, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "eq3",
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(16.dp),
    ) {
        listOf(
            if (isPlaying) bar1 else 0.35f,
            if (isPlaying) bar2 else 0.65f,
            if (isPlaying) bar3 else 0.4f,
        ).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height((16 * frac).dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

// -----------------------------------------------------------------------------
// Queue & Options Bottom Sheets
// -----------------------------------------------------------------------------

@Composable
private fun OnlineQueueSheet(
    queue: List<SongItem>,
    currentIndex: Int,
    palette: OnlinePlayerPalette,
    onDismiss: () -> Unit,
    onSelectIndex: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onStartRadio: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.sheetContainer,
        contentColor = palette.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.68f)
                .padding(horizontal = 18.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.mps_up_next),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = palette.textPrimary,
                )
                Surface(
                    shape = CircleShape,
                    color = palette.activeContainer,
                    modifier = Modifier.clickable(onClick = onStartRadio),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tabler_broadcast),
                            contentDescription = null,
                            tint = palette.onActiveContainer,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.omp_start_fresh_radio),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.onActiveContainer,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            if (queue.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.mps_queue_empty),
                        color = palette.textSecondary,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(queue, key = { idx, item -> "oq_${idx}_${item.videoId}" }) { idx, item ->
                        val isCurrent = idx == currentIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isCurrent) palette.activeContainer.copy(alpha = if (palette.isDark) 0.72f else 0.85f)
                                    else Color.Transparent
                                )
                                .clickable { onSelectIndex(idx) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ArtworkImage(
                                videoId = item.videoId,
                                fallbackUrl = item.thumbnailUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(palette.controlSurface),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    fontSize = 14.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCurrent) palette.primaryAccent else palette.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.artist,
                                    fontSize = 12.sp,
                                    color = palette.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (!isCurrent) {
                                IconButton(onClick = { onRemoveIndex(idx) }, modifier = Modifier.size(32.dp)) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_tabler_x),
                                        contentDescription = "Remove",
                                        tint = palette.textSecondary.copy(alpha = 0.72f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else {
                                MiniEqualizerBars(isPlaying = true, color = palette.primaryAccent)
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnlinePlayerOptionsSheet(
    song: SongItem,
    state: OnlinePlayerUiState,
    palette: OnlinePlayerPalette,
    onDismiss: () -> Unit,
    onSpeedSelect: (Float) -> Unit,
    onSleepTimerSelect: (Int, Boolean) -> Unit,
    onToggleBoost: () -> Unit,
    onStartRadio: () -> Unit,
    onDownload: () -> Unit,
    onShare: () -> Unit,
) {
    val speeds = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
    val timerOptions = listOf(0, 15, 30, 45, 60)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.sheetContainer,
        contentColor = palette.textPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.omp_options_title),
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                color = palette.textPrimary,
            )

            // Playback Speed
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tabler_gauge),
                        contentDescription = null,
                        tint = palette.primaryAccent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.omp_speed_title),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    speeds.forEach { spd ->
                        val selected = abs(state.playbackSpeed - spd) < 0.02f
                        Surface(
                            shape = CircleShape,
                            color = if (selected) palette.primaryAccent else palette.controlSurface,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onSpeedSelect(spd) },
                        ) {
                            Text(
                                text = "${spd}x",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) palette.onPrimaryAccent else palette.textPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            }

            // Sleep Timer
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tabler_clock),
                        contentDescription = null,
                        tint = palette.primaryAccent,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.mps_dialog_sleep_timer_title),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    timerOptions.forEach { mins ->
                        val isOffSelected = mins == 0 && !state.sleepAfterCurrentTrack && state.sleepTimerRemainingSec == 0
                        val isMinSelected = mins > 0 && !state.sleepAfterCurrentTrack &&
                            ((state.sleepTimerRemainingSec + 59) / 60) == mins
                        val selected = isOffSelected || isMinSelected
                        Surface(
                            shape = CircleShape,
                            color = if (selected) palette.primaryAccent else palette.controlSurface,
                            border = if (selected) null else BorderStroke(0.6.dp, palette.borderSubtle),
                            modifier = Modifier.clickable { onSleepTimerSelect(mins, false) },
                        ) {
                            Text(
                                text = if (mins == 0) stringResource(R.string.mps_timer_off) else "${mins}m",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) palette.onPrimaryAccent else palette.textPrimary,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (state.sleepAfterCurrentTrack) palette.primaryAccent else palette.controlSurface,
                        modifier = Modifier.clickable { onSleepTimerSelect(0, true) },
                    ) {
                        Text(
                            text = stringResource(R.string.omp_sleep_end_of_track),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.sleepAfterCurrentTrack) palette.onPrimaryAccent else palette.textPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
            }

            // 200% Volume Boost
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.controlSurface.copy(alpha = if (palette.isDark) 0.65f else 0.85f))
                    .clickable(onClick = onToggleBoost)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tabler_volume),
                        contentDescription = null,
                        tint = if (state.isBoostEnabled) palette.primaryAccent else palette.textPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.omp_audio_boost),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                }
                Switch(
                    checked = state.isBoostEnabled,
                    onCheckedChange = { onToggleBoost() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = palette.onPrimaryAccent,
                        checkedTrackColor = palette.primaryAccent,
                    ),
                )
            }

            HorizontalDivider(color = palette.borderSubtle)

            OptionSheetItem(
                iconRes = R.drawable.ic_tabler_broadcast,
                label = stringResource(R.string.omp_start_fresh_radio),
                tint = palette.primaryAccent,
                textColor = palette.textPrimary,
                onClick = onStartRadio,
            )
            val isSheetDownloading = state.downloadStatus == OnlineDownloadStatus.DOWNLOADING &&
                state.downloadingSong?.videoId == song.videoId
            val isSheetSaved = song.videoId in state.downloadedVideoIds ||
                (state.downloadStatus == OnlineDownloadStatus.SAVED && state.downloadingSong == null)
            val sheetDlPct = (state.downloadProgress * 100f).toInt().coerceIn(0, 100)
            OptionSheetItem(
                iconRes = if (isSheetSaved) R.drawable.ic_tabler_check else R.drawable.ic_tabler_download,
                label = when {
                    isSheetDownloading && state.downloadProgress >= 0.92f -> stringResource(R.string.omp_embedding_cover)
                    isSheetDownloading -> stringResource(R.string.omp_downloading_pct, sheetDlPct)
                    isSheetSaved -> stringResource(R.string.oms_action_downloaded)
                    else -> stringResource(R.string.omp_download_action)
                },
                tint = palette.primaryAccent,
                textColor = palette.textPrimary,
                onClick = onDownload,
            )
            OptionSheetItem(
                iconRes = R.drawable.ic_tabler_share,
                label = stringResource(R.string.oms_action_share_song),
                tint = palette.textPrimary,
                textColor = palette.textPrimary,
                onClick = onShare,
            )
        }
    }
}

@Composable
private fun OptionSheetItem(
    iconRes: Int,
    label: String,
    tint: Color,
    textColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium,
            color = textColor,
        )
    }
}
