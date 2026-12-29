@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)
package com.vidmax.player.ui.screen

import android.content.Intent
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
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidmax.player.R
import com.vidmax.player.data.model.OnlineDownloadStatus
import com.vidmax.player.data.model.OnlineRepeatMode
import com.vidmax.player.data.model.SongItem
import com.vidmax.player.ui.components.ArtworkImage
import com.vidmax.player.ui.components.ArtworkVisualTheme
import com.vidmax.player.ui.components.GlassBackdropState
import com.vidmax.player.ui.components.GlassCircleButton
import com.vidmax.player.ui.components.GlassEdgeStrokes
import com.vidmax.player.ui.components.PrismalLiquidSegmentedBar
import com.vidmax.player.ui.components.glassBackdropSource
import com.vidmax.player.ui.components.glassSurfaceBackdrop
import com.vidmax.player.ui.components.rememberArtworkVisualTheme
import com.vidmax.player.ui.components.rememberGlassBackdrop
import com.vidmax.player.viewmodel.MusicPlayerViewModel
import com.vidmax.player.viewmodel.OnlinePlayerUiState
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private enum class OnlineStageTab {
    PLAYER,
    LYRICS,
    UP_NEXT,
}

private data class OnlineAuraPalette(
    val isDark: Boolean,
    val screenBg: Color,
    val auroraPrimary: Color,
    val auroraSecondary: Color,
    val primaryAccent: Color,
    val primaryAccentDeep: Color,
    val onPrimaryAccent: Color,
    val activeContainer: Color,
    val onActiveContainer: Color,
    val deckFallback: Color,
    val chipFallback: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val sheetContainer: Color,
    val borderSubtle: Color,
    val heartTint: Color,
    val blurredImageAlpha: Float,
)

@Composable
private fun rememberOnlineAuraPalette(artTheme: ArtworkVisualTheme): OnlineAuraPalette {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f

    val screenBg = colors.background
    val auroraPrimary = if (isDark) {
        if (artTheme.isLoaded) lerp(artTheme.primaryColor, colors.primaryContainer, 0.22f)
        else colors.primaryContainer
    } else {
        if (artTheme.isLoaded) lerp(artTheme.pastelAccentColor, colors.primaryContainer, 0.42f)
        else colors.primaryContainer
    }
    val auroraSecondary = if (isDark) {
        if (artTheme.isLoaded) lerp(artTheme.secondaryColor, colors.tertiaryContainer, 0.28f)
        else colors.secondaryContainer
    } else {
        if (artTheme.isLoaded) lerp(artTheme.secondaryColor, colors.tertiaryContainer, 0.65f)
        else colors.secondaryContainer
    }
    val primaryAccent = if (isDark) {
        if (artTheme.isLoaded) lerp(artTheme.pastelAccentColor, colors.primary, 0.30f)
        else colors.primary
    } else {
        if (artTheme.isLoaded) lerp(artTheme.buttonAccentColor, colors.primary, 0.40f)
        else colors.primary
    }
    val primaryAccentDeep = lerp(
        primaryAccent,
        if (isDark) auroraPrimary else colors.primary,
        0.35f,
    )
    val onPrimaryAccent = if (primaryAccent.luminance() > 0.44f) Color(0xFF101218) else Color.White
    val activeContainer = if (isDark) {
        if (artTheme.isLoaded) lerp(artTheme.actionContainerColor, colors.primaryContainer, 0.28f)
        else colors.primaryContainer
    } else {
        if (artTheme.isLoaded) lerp(artTheme.pastelAccentColor.copy(alpha = 0.42f), colors.primaryContainer, 0.52f)
        else colors.primaryContainer
    }
    val deckFallback = if (isDark) {
        lerp(colors.surfaceContainerHigh, auroraPrimary, 0.14f)
    } else {
        lerp(colors.surfaceContainerLowest, colors.primaryContainer, 0.16f)
    }
    val chipFallback = if (isDark) {
        lerp(colors.surfaceContainer, activeContainer, 0.18f)
    } else {
        lerp(colors.surfaceContainerHigh, activeContainer, 0.14f)
    }
    val borderSubtle = colors.outlineVariant.copy(alpha = if (isDark) 0.32f else 0.50f)
    val heartTint = if (isDark) Color(0xFFFF5C8A) else Color(0xFFE11D58)

    return OnlineAuraPalette(
        isDark = isDark,
        screenBg = screenBg,
        auroraPrimary = auroraPrimary,
        auroraSecondary = auroraSecondary,
        primaryAccent = primaryAccent,
        primaryAccentDeep = primaryAccentDeep,
        onPrimaryAccent = onPrimaryAccent,
        activeContainer = activeContainer,
        onActiveContainer = primaryAccent,
        deckFallback = deckFallback,
        chipFallback = chipFallback,
        textPrimary = colors.onBackground,
        textSecondary = colors.onSurfaceVariant,
        sheetContainer = colors.surfaceContainerLow,
        borderSubtle = borderSubtle,
        heartTint = heartTint,
        blurredImageAlpha = if (isDark) 0.36f else 0.20f,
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
 * VidMax Aura Stage — Original full-screen Online Music Player.
 *
 * Distinct from offline player themes and third-party layouts:
 * - Full-bleed Prismal Liquid Glass backdrop with breathing artwork aurora orbs
 *   (cleanly falls back to elevated Material 3 surfaces in Normal mode / Android < 12).
 * - Unified 3-mode top Prismal segmented stage switcher (Player | Lyrics | Up Next).
 * - Physical swipe-to-skip framed artwork stage with double-tap favorite burst and live badge.
 * - Centered editorial metadata with tappable 1-line live synced lyric peek.
 * - Deterministic 48-bar interactive acoustic waveform scrubber with live seek tooltip.
 * - Sculpted Prismal Glass transport deck with glowing circular Play/Pause + 4-action utility rail.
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
    val animPrimary by animateColorAsState(artTheme.primaryColor, tween(500), label = "auraPrimary")
    val animSecondary by animateColorAsState(artTheme.secondaryColor, tween(500), label = "auraSecondary")
    val animDeep by animateColorAsState(artTheme.deepScrimColor, tween(500), label = "auraDeep")
    val animPastel by animateColorAsState(artTheme.pastelAccentColor, tween(500), label = "auraPastel")
    val animOnPastel by animateColorAsState(artTheme.onPastelAccentColor, tween(500), label = "auraOnPastel")
    val animActionBg by animateColorAsState(artTheme.actionContainerColor, tween(500), label = "auraActionBg")

    val resolvedTheme = remember(
        artTheme, animPrimary, animSecondary, animDeep, animPastel, animOnPastel, animActionBg
    ) {
        artTheme.copy(
            primaryColor = animPrimary,
            secondaryColor = animSecondary,
            deepScrimColor = animDeep,
            pastelAccentColor = animPastel,
            onPastelAccentColor = animOnPastel,
            actionContainerColor = animActionBg,
        )
    }
    val palette = rememberOnlineAuraPalette(resolvedTheme)
    val backdrop = rememberGlassBackdrop(palette.screenBg)

    var activeTab by rememberSaveable { mutableStateOf(OnlineStageTab.PLAYER) }
    var showOptionsSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = activeTab != OnlineStageTab.PLAYER) {
        activeTab = OnlineStageTab.PLAYER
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

    val handleStartRadio: () -> Unit = {
        Toast.makeText(
            context,
            context.getString(R.string.oms_toast_radio_started, song.title),
            Toast.LENGTH_SHORT,
        ).show()
        playerViewModel.startSongRadio(song)
    }

    val hasActiveAudioModifier =
        state.sleepAfterCurrentTrack ||
            state.sleepTimerRemainingSec > 0 ||
            state.isBoostEnabled ||
            abs(state.playbackSpeed - 1.0f) > 0.02f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.screenBg),
    ) {
        // Sibling Layer 1: Recorded dynamic aurora + blurred artwork canvas for Prismal Liquid Glass
        AuraBackdropCanvas(
            theme = resolvedTheme,
            palette = palette,
            isPlaying = state.isPlaying,
            modifier = Modifier
                .fillMaxSize()
                .glassBackdropSource(backdrop),
        )

        // Sibling Layer 2: Foreground Player Shell (refracts Layer 1 in Glass mode)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Unified Top Navigation Bar with Prismal 3-Mode Stage Switcher
            AuraTopStageBar(
                activeTab = activeTab,
                onSelectTab = { activeTab = it },
                backdrop = backdrop,
                palette = palette,
                hasAudioIndicator = hasActiveAudioModifier,
                onMinimize = onBack,
                onOpenOptions = { showOptionsSheet = true },
            )

            // Main Stage Area
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    val forward = targetState.ordinal > initialState.ordinal
                    val enterSlide = slideInHorizontally(tween(260)) { if (forward) it / 8 else -it / 8 }
                    val exitSlide = slideOutHorizontally(tween(200)) { if (forward) -it / 8 else it / 8 }
                    (fadeIn(tween(240)) + enterSlide) togetherWith (fadeOut(tween(180)) + exitSlide)
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "auraStageTab",
            ) { tab ->
                when (tab) {
                    OnlineStageTab.PLAYER -> {
                        AuraPlayerStageContent(
                            song = song,
                            state = state,
                            palette = palette,
                            backdrop = backdrop,
                            onTogglePlayPause = { playerViewModel.togglePlayPause() },
                            onPrevious = { playerViewModel.playPreviousOnlineSong() },
                            onNext = { playerViewModel.playNextOnlineSong() },
                            onSeekTo = { playerViewModel.seekTo(it) },
                            onToggleShuffle = { playerViewModel.toggleShuffle() },
                            onCycleRepeat = { playerViewModel.cycleRepeatMode() },
                            onToggleFavorite = { playerViewModel.toggleFavorite() },
                            onDownload = handleDownload,
                            onStartRadio = handleStartRadio,
                            onShare = handleShare,
                            onJumpToLyrics = { activeTab = OnlineStageTab.LYRICS },
                        )
                    }

                    OnlineStageTab.LYRICS -> {
                        EditorialLyricsStageContent(
                            song = song,
                            state = state,
                            palette = palette,
                            backdrop = backdrop,
                            onTogglePlayPause = { playerViewModel.togglePlayPause() },
                            onPrevious = { playerViewModel.playPreviousOnlineSong() },
                            onNext = { playerViewModel.playNextOnlineSong() },
                            onSeekTo = { playerViewModel.seekTo(it) },
                            onToggleFavorite = { playerViewModel.toggleFavorite() },
                            onRetryLyrics = { playerViewModel.refreshLyrics() },
                        )
                    }

                    OnlineStageTab.UP_NEXT -> {
                        InlineUpNextStageContent(
                            song = song,
                            state = state,
                            palette = palette,
                            backdrop = backdrop,
                            onSelectIndex = { idx -> playerViewModel.playSongFromQueue(idx) },
                            onRemoveIndex = { idx -> playerViewModel.removeFromQueue(idx) },
                            onStartRadio = handleStartRadio,
                            onTogglePlayPause = { playerViewModel.togglePlayPause() },
                            onPrevious = { playerViewModel.playPreviousOnlineSong() },
                            onNext = { playerViewModel.playNextOnlineSong() },
                            onSeekTo = { playerViewModel.seekTo(it) },
                            onToggleFavorite = { playerViewModel.toggleFavorite() },
                        )
                    }
                }
            }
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
                    handleStartRadio()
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

// -----------------------------------------------------------------------------
// Background Aurora Canvas (Recorded for Prismal Liquid Glass)
// -----------------------------------------------------------------------------

@Composable
private fun AuraBackdropCanvas(
    theme: ArtworkVisualTheme,
    palette: OnlineAuraPalette,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "auraOrbs")
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "auraDrift",
    )
    val orbShift = if (isPlaying) drift else 0.35f

    Box(
        modifier = modifier
            .background(palette.screenBg)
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
                    .scale(1.32f)
                    .alpha(palette.blurredImageAlpha),
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val primaryCenter = Offset(
                x = w * (0.22f + 0.24f * orbShift),
                y = h * (0.22f + 0.08f * (1f - orbShift)),
            )
            val secondaryCenter = Offset(
                x = w * (0.82f - 0.20f * orbShift),
                y = h * (0.62f + 0.10f * orbShift),
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.auroraPrimary.copy(alpha = if (palette.isDark) 0.56f else 0.44f),
                        palette.auroraPrimary.copy(alpha = 0f),
                    ),
                    center = primaryCenter,
                    radius = w * 0.88f,
                ),
                radius = w * 0.88f,
                center = primaryCenter,
            )

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.auroraSecondary.copy(alpha = if (palette.isDark) 0.46f else 0.34f),
                        palette.auroraSecondary.copy(alpha = 0f),
                    ),
                    center = secondaryCenter,
                    radius = w * 0.78f,
                ),
                radius = w * 0.78f,
                center = secondaryCenter,
            )
        }

        // Theme-matched vertical readability veil (seam-free top to bottom)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to palette.screenBg.copy(alpha = if (palette.isDark) 0.26f else 0.22f),
                        0.45f to palette.screenBg.copy(alpha = if (palette.isDark) 0.46f else 0.52f),
                        0.78f to palette.screenBg.copy(alpha = if (palette.isDark) 0.82f else 0.88f),
                        1.0f to palette.screenBg.copy(alpha = if (palette.isDark) 0.94f else 0.96f),
                    ),
                ),
        )
    }
}

// -----------------------------------------------------------------------------
// Top Unified 3-Mode Prismal Stage Switcher Bar
// -----------------------------------------------------------------------------

@Composable
private fun AuraTopStageBar(
    activeTab: OnlineStageTab,
    onSelectTab: (OnlineStageTab) -> Unit,
    backdrop: GlassBackdropState,
    palette: OnlineAuraPalette,
    hasAudioIndicator: Boolean,
    onMinimize: () -> Unit,
    onOpenOptions: () -> Unit,
) {
    val tabLabels = listOf(
        stringResource(R.string.omp_tab_player),
        stringResource(R.string.omp_tab_lyrics),
        stringResource(R.string.omp_tab_up_next),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GlassCircleButton(
            backdrop = backdrop,
            onClick = onMinimize,
            contentDescription = "Minimize",
            size = 40.dp,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tabler_chevron_down),
                contentDescription = null,
                tint = palette.textPrimary,
                modifier = Modifier.size(22.dp),
            )
        }

        PrismalLiquidSegmentedBar(
            backdrop = backdrop,
            segmentCount = 3,
            selectedIndex = activeTab.ordinal,
            onSelected = { idx ->
                onSelectTab(OnlineStageTab.entries.getOrElse(idx) { OnlineStageTab.PLAYER })
            },
            height = 40.dp,
            modifier = Modifier.weight(1f),
        ) { index, isSelected ->
            Text(
                text = tabLabels[index],
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) palette.textPrimary else palette.textSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        Box {
            GlassCircleButton(
                backdrop = backdrop,
                onClick = onOpenOptions,
                contentDescription = stringResource(R.string.omp_options_title),
                size = 40.dp,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_tabler_adjustments),
                    contentDescription = null,
                    tint = if (hasAudioIndicator) palette.primaryAccent else palette.textPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (hasAudioIndicator) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 2.dp, end = 2.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(palette.primaryAccent)
                        .border(1.2.dp, palette.screenBg, CircleShape),
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Tab 0: Aura Player Stage (Hero Framed Art + Waveform + Floating Glass Deck)
// -----------------------------------------------------------------------------

@Composable
private fun AuraPlayerStageContent(
    song: SongItem,
    state: OnlinePlayerUiState,
    palette: OnlineAuraPalette,
    backdrop: GlassBackdropState,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDownload: () -> Unit,
    onStartRadio: () -> Unit,
    onShare: () -> Unit,
    onJumpToLyrics: () -> Unit,
) {
    val sourceText = when {
        state.sourceLabel.equals("Radio", ignoreCase = true) -> stringResource(R.string.omp_source_radio)
        state.sourceLabel.equals("Queue", ignoreCase = true) -> stringResource(R.string.omp_source_queue)
        else -> state.sourceLabel
    }

    val activeLyricLine = remember(state.syncedLyrics, state.position) {
        if (state.syncedLyrics.isEmpty()) null
        else state.syncedLyrics.lastOrNull { it.timeMs <= state.position + 180L }?.text
            ?: state.syncedLyrics.firstOrNull()?.text
    }

    var showHeartBurst by remember { mutableStateOf(false) }
    LaunchedEffect(showHeartBurst) {
        if (showHeartBurst) {
            delay(650L)
            showHeartBurst = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Responsive Artwork Stage
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            val artSize = minOf(maxWidth * 0.88f, maxHeight * 0.94f, 326.dp).coerceAtLeast(180.dp)
            InteractiveStageArtwork(
                song = song,
                state = state,
                sourceText = sourceText,
                palette = palette,
                artSize = artSize,
                showHeartBurst = showHeartBurst,
                onSwipeNext = onNext,
                onSwipePrevious = onPrevious,
                onDoubleTapFavorite = {
                    if (!state.isFavorite) {
                        onToggleFavorite()
                    }
                    showHeartBurst = true
                },
            )
        }

        // Centered Editorial Title, Artist & Live Lyric Peek
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = song.title,
                fontSize = 22.sp,
                fontWeight = FontWeight.ExtraBold,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee(iterations = Int.MAX_VALUE),
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = song.artist,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            // Tappable 1-Line Live Synced Lyric Peek
            if (!activeLyricLine.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.activeContainer.copy(alpha = if (palette.isDark) 0.50f else 0.72f))
                        .border(0.6.dp, palette.primaryAccent.copy(alpha = 0.28f), CircleShape)
                        .clickable(onClick = onJumpToLyrics)
                        .padding(horizontal = 13.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tabler_sparkles),
                        contentDescription = null,
                        tint = palette.primaryAccent,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = activeLyricLine,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary.copy(alpha = 0.90f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Expandable Download Progress Strip when saving current track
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
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.chipFallback.copy(alpha = 0.84f))
                    .border(0.6.dp, palette.borderSubtle, RoundedCornerShape(14.dp))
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

        Spacer(modifier = Modifier.height(14.dp))

        // Signature 48-Bar Acoustic Waveform Scrubber
        AcousticWaveformScrubber(
            seedKey = song.videoId,
            positionMs = state.position,
            durationMs = state.duration,
            isPlaying = state.isPlaying,
            palette = palette,
            onSeekTo = onSeekTo,
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Floating Prismal Liquid Glass Transport Deck
        FloatingGlassTransportDeck(
            state = state,
            palette = palette,
            backdrop = backdrop,
            onToggleShuffle = onToggleShuffle,
            onPrevious = onPrevious,
            onTogglePlayPause = onTogglePlayPause,
            onNext = onNext,
            onCycleRepeat = onCycleRepeat,
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Airy 4-Action Utility Rail (Like · Save · Radio · Share)
        AuraUtilityActionRail(
            song = song,
            state = state,
            palette = palette,
            onToggleFavorite = onToggleFavorite,
            onDownload = onDownload,
            onStartRadio = onStartRadio,
            onShare = onShare,
        )

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun InteractiveStageArtwork(
    song: SongItem,
    state: OnlinePlayerUiState,
    sourceText: String,
    palette: OnlineAuraPalette,
    artSize: androidx.compose.ui.unit.Dp,
    showHeartBurst: Boolean,
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    onDoubleTapFavorite: () -> Unit,
) {
    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 86.dp.toPx() }
    var rawDragX by remember(song.videoId) { mutableFloatStateOf(0f) }
    val animDragX by animateFloatAsState(
        targetValue = rawDragX,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "stageDragX",
    )
    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.93f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "stageArtScale",
    )

    val haloPulse = rememberInfiniteTransition(label = "haloPulse")
    val pulseFactor by haloPulse.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(2600, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "haloScale",
    )
    val effectiveHaloScale = if (state.isPlaying) pulseFactor else 0.94f

    val badgeSuffix = remember(
        state.playbackSpeed,
        state.isBoostEnabled,
        state.sleepAfterCurrentTrack,
        state.sleepTimerRemainingSec,
    ) {
        buildList {
            if (abs(state.playbackSpeed - 1.0f) > 0.02f) add("${state.playbackSpeed}x")
            if (state.isBoostEnabled) add("200%")
            if (state.sleepAfterCurrentTrack) add("1 track")
            else if (state.sleepTimerRemainingSec > 0) add(formatTimerBadge(state.sleepTimerRemainingSec))
        }.joinToString(" · ")
    }

    Box(
        modifier = Modifier.size(artSize + 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Ambient Breathing Halo behind artwork
        Canvas(
            modifier = Modifier
                .size(artSize + 24.dp)
                .scale(effectiveHaloScale),
        ) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primaryAccent.copy(alpha = if (palette.isDark) 0.34f else 0.24f),
                        palette.auroraPrimary.copy(alpha = if (palette.isDark) 0.16f else 0.10f),
                        Color.Transparent,
                    ),
                ),
            )
        }

        // Framed Swipeable Album Art Card
        Box(
            modifier = Modifier
                .size(artSize)
                .graphicsLayer {
                    val clampedDrag = animDragX.coerceIn(-swipeThresholdPx * 1.4f, swipeThresholdPx * 1.4f)
                    translationX = clampedDrag * 0.42f
                    rotationZ = (clampedDrag / swipeThresholdPx) * 4.5f
                    scaleX = artScale
                    scaleY = artScale
                }
                .shadow(
                    elevation = 30.dp,
                    shape = RoundedCornerShape(30.dp),
                    ambientColor = palette.primaryAccent.copy(alpha = 0.55f),
                    spotColor = Color.Black.copy(alpha = if (palette.isDark) 0.72f else 0.28f),
                )
                .clip(RoundedCornerShape(30.dp))
                .background(palette.deckFallback)
                .pointerInput(song.videoId) {
                    detectTapGestures(
                        onDoubleTap = { onDoubleTapFavorite() },
                    )
                }
                .pointerInput(song.videoId) {
                    detectHorizontalDragGestures(
                        onDragStart = { rawDragX = 0f },
                        onHorizontalDrag = { _, delta -> rawDragX += delta },
                        onDragEnd = {
                            if (rawDragX < -swipeThresholdPx) onSwipeNext()
                            else if (rawDragX > swipeThresholdPx) onSwipePrevious()
                            rawDragX = 0f
                        },
                        onDragCancel = { rawDragX = 0f },
                    )
                },
        ) {
            AnimatedContent(
                targetState = song.videoId,
                transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(240)) },
                label = "auraHeroArt",
            ) { _ ->
                ArtworkImage(
                    videoId = song.videoId,
                    fallbackUrl = song.thumbnailUrl,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Crisp luminous glass inner rim
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(
                        width = 1.2.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (palette.isDark) 0.32f else 0.65f),
                                Color.White.copy(alpha = 0.06f),
                                palette.primaryAccent.copy(alpha = 0.24f),
                            ),
                        ),
                        shape = RoundedCornerShape(30.dp),
                    ),
            )

            // Floating Top-Left Live Source Pill inside Artwork Frame
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.52f))
                    .border(0.6.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                MiniEqualizerBars(
                    isPlaying = state.isPlaying,
                    color = palette.primaryAccent,
                    barHeightDp = 10f,
                )
                Text(
                    text = if (badgeSuffix.isEmpty()) sourceText else "$sourceText · $badgeSuffix",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.94f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Double-Tap Heart Burst Overlay
            AnimatedVisibility(
                visible = showHeartBurst,
                enter = scaleIn(spring(dampingRatio = 0.55f, stiffness = 450f)) + fadeIn(tween(120)),
                exit = scaleOut(tween(240)) + fadeOut(tween(220)),
                modifier = Modifier.align(Alignment.Center),
            ) {
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.48f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tabler_heart_filled),
                        contentDescription = null,
                        tint = palette.heartTint,
                        modifier = Modifier.size(40.dp),
                    )
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Signature 48-Bar Acoustic Waveform Scrubber
// -----------------------------------------------------------------------------

@Composable
private fun AcousticWaveformScrubber(
    seedKey: String,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    palette: OnlineAuraPalette,
    onSeekTo: (Long) -> Unit,
) {
    val barCount = 48
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var showRemaining by rememberSaveable { mutableStateOf(false) }

    val bars = remember(seedKey) {
        val rng = Random(seedKey.hashCode())
        FloatArray(barCount) { idx ->
            val t = idx.toFloat() / (barCount - 1).toFloat()
            val envelope = 0.34f + 0.66f * sin(t * PI).toFloat()
            val wave = 0.52f + 0.48f * abs(sin((idx * 0.48f + rng.nextFloat() * 0.9f).toDouble())).toFloat()
            val jitter = 0.62f + rng.nextFloat() * 0.38f
            (envelope * wave * jitter).coerceIn(0.16f, 1.0f)
        }
    }

    val displayFraction = if (isDragging) {
        dragFraction
    } else {
        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    }

    val pulse = rememberInfiniteTransition(label = "wavePulse")
    val activeBarBoost by pulse.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(tween(420, easing = EaseInOutSine), RepeatMode.Reverse),
        label = "waveBoost",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        // Floating live timestamp tooltip while scrubbing
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp),
        ) {
            if (isDragging) {
                val pillWidthPx = with(LocalDensity.current) { 54.dp.toPx() }
                val totalPx = with(LocalDensity.current) { maxWidth.toPx() }
                val rawX = (displayFraction * totalPx - pillWidthPx / 2f)
                    .coerceIn(0f, (totalPx - pillWidthPx).coerceAtLeast(0f))
                Box(
                    modifier = Modifier
                        .offset { IntOffset(rawX.roundToInt(), 0) }
                        .width(54.dp)
                        .clip(CircleShape)
                        .background(palette.primaryAccent)
                        .padding(vertical = 2.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = formatPlayerMs((dragFraction * safeDuration).toLong()),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.onPrimaryAccent,
                    )
                }
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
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
            val step = w / barCount.toFloat()
            val barW = (step * 0.56f).coerceIn(2.dp.toPx(), 4.2.dp.toPx())
            val activeIdx = (displayFraction * (barCount - 1)).roundToInt().coerceIn(0, barCount - 1)
            val unplayedColor = palette.textPrimary.copy(alpha = if (palette.isDark) 0.20f else 0.17f)

            for (i in 0 until barCount) {
                val fracPos = i.toFloat() / (barCount - 1).toFloat()
                val isPlayed = fracPos <= displayFraction
                val isHead = i == activeIdx
                val baseH = bars[i] * (h * 0.86f)
                val finalH = when {
                    isHead && isDragging -> (baseH * 1.22f).coerceAtMost(h)
                    isHead && isPlaying -> (baseH * activeBarBoost).coerceAtMost(h)
                    else -> baseH.coerceAtLeast(4.dp.toPx())
                }
                val x = i * step + (step - barW) / 2f
                val y = (h - finalH) / 2f
                val barColor = when {
                    isHead -> palette.primaryAccent
                    isPlayed -> lerp(palette.primaryAccentDeep, palette.primaryAccent, fracPos)
                    else -> unplayedColor
                }
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, y),
                    size = Size(barW, finalH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val displayPosMs = if (isDragging) (dragFraction * safeDuration).toLong() else positionMs
            Text(
                text = formatPlayerMs(displayPosMs),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textSecondary,
            )
            Text(
                text = if (durationMs > 0L) {
                    if (showRemaining) "-${formatPlayerMs((durationMs - displayPosMs).coerceAtLeast(0L))}"
                    else formatPlayerMs(durationMs)
                } else {
                    "--:--"
                },
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { showRemaining = !showRemaining }
                    .padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

// -----------------------------------------------------------------------------
// Floating Prismal Liquid Glass Transport Deck
// -----------------------------------------------------------------------------

@Composable
private fun FloatingGlassTransportDeck(
    state: OnlinePlayerUiState,
    palette: OnlineAuraPalette,
    backdrop: GlassBackdropState,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit,
) {
    val playScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.96f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "deckPlayScale",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .glassSurfaceBackdrop(
                backdrop = backdrop,
                isDark = palette.isDark,
                fallbackColor = palette.deckFallback,
                cornerRadius = 30.dp,
                blurRadius = 18.dp,
                stroke = if (palette.isDark) GlassEdgeStrokes.CapsuleDark else GlassEdgeStrokes.CapsuleLight,
                glossAlpha = 0.95f,
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Shuffle
        DeckToggleIconButton(
            iconRes = R.drawable.ic_tabler_arrows_shuffle,
            contentDescription = "Shuffle",
            active = state.isShuffleEnabled,
            palette = palette,
            onClick = onToggleShuffle,
        )

        // Previous
        IconButton(
            onClick = onPrevious,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tabler_player_skip_back),
                contentDescription = "Previous",
                tint = palette.textPrimary,
                modifier = Modifier.size(25.dp),
            )
        }

        // Sculpted Glowing Circular Play/Pause Button
        Box(
            modifier = Modifier
                .size(64.dp)
                .scale(playScale)
                .shadow(
                    elevation = 16.dp,
                    shape = CircleShape,
                    ambientColor = palette.primaryAccent.copy(alpha = 0.65f),
                    spotColor = palette.primaryAccent.copy(alpha = 0.55f),
                )
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(palette.primaryAccent, palette.primaryAccentDeep),
                    ),
                )
                .clickable(onClick = onTogglePlayPause),
            contentAlignment = Alignment.Center,
        ) {
            if (state.isLoadingStream) {
                LoadingIndicator(
                    color = palette.onPrimaryAccent,
                    modifier = Modifier.size(26.dp),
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

        // Next
        IconButton(
            onClick = onNext,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tabler_player_skip_forward),
                contentDescription = "Next",
                tint = palette.textPrimary,
                modifier = Modifier.size(25.dp),
            )
        }

        // Repeat
        DeckToggleIconButton(
            iconRes = if (state.repeatMode == OnlineRepeatMode.ONE) {
                R.drawable.ic_tabler_repeat_once
            } else {
                R.drawable.ic_tabler_repeat
            },
            contentDescription = "Repeat",
            active = state.repeatMode != OnlineRepeatMode.OFF,
            palette = palette,
            onClick = onCycleRepeat,
        )
    }
}

@Composable
private fun DeckToggleIconButton(
    iconRes: Int,
    contentDescription: String,
    active: Boolean,
    palette: OnlineAuraPalette,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = if (active) palette.primaryAccent else palette.textSecondary,
            modifier = Modifier.size(21.dp),
        )
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .size(4.dp)
                .clip(CircleShape)
                .background(if (active) palette.primaryAccent else Color.Transparent),
        )
    }
}

// -----------------------------------------------------------------------------
// Airy 4-Action Utility Rail (Like · Save · Radio · Share)
// -----------------------------------------------------------------------------

@Composable
private fun AuraUtilityActionRail(
    song: SongItem,
    state: OnlinePlayerUiState,
    palette: OnlineAuraPalette,
    onToggleFavorite: () -> Unit,
    onDownload: () -> Unit,
    onStartRadio: () -> Unit,
    onShare: () -> Unit,
) {
    val isCurrentDownloading = state.downloadStatus == OnlineDownloadStatus.DOWNLOADING &&
        state.downloadingSong?.videoId == song.videoId
    val isCurrentSaved = song.videoId in state.downloadedVideoIds ||
        (state.downloadStatus == OnlineDownloadStatus.SAVED && state.downloadingSong == null)
    val dlPct = (state.downloadProgress * 100f).toInt().coerceIn(0, 100)

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UtilityRailItem(
            label = if (state.isFavorite) {
                stringResource(R.string.omp_action_liked)
            } else {
                stringResource(R.string.omp_action_like)
            },
            labelColor = if (state.isFavorite) palette.heartTint else palette.textSecondary,
            onClick = onToggleFavorite,
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                painter = painterResource(
                    if (state.isFavorite) R.drawable.ic_tabler_heart_filled
                    else R.drawable.ic_tabler_heart,
                ),
                contentDescription = "Favorite",
                tint = if (state.isFavorite) palette.heartTint else palette.textPrimary.copy(alpha = 0.86f),
                modifier = Modifier.size(21.dp),
            )
        }

        UtilityRailItem(
            label = when {
                isCurrentDownloading -> "${dlPct.coerceIn(1, 99)}%"
                isCurrentSaved -> stringResource(R.string.oms_action_downloaded)
                else -> stringResource(R.string.omp_action_save)
            },
            labelColor = if (isCurrentSaved || isCurrentDownloading) palette.primaryAccent else palette.textSecondary,
            enabled = state.downloadStatus != OnlineDownloadStatus.DOWNLOADING,
            onClick = onDownload,
            modifier = Modifier.weight(1f),
        ) {
            when {
                isCurrentDownloading -> {
                    CircularProgressIndicator(
                        progress = { state.downloadProgress.coerceIn(0.05f, 1f) },
                        modifier = Modifier.size(21.dp),
                        color = palette.primaryAccent,
                        trackColor = palette.primaryAccent.copy(alpha = 0.22f),
                        strokeWidth = 2.4.dp,
                    )
                }

                isCurrentSaved -> {
                    Icon(
                        painter = painterResource(R.drawable.ic_tabler_check),
                        contentDescription = "Saved",
                        tint = palette.primaryAccent,
                        modifier = Modifier.size(21.dp),
                    )
                }

                else -> {
                    Icon(
                        painter = painterResource(R.drawable.ic_tabler_download),
                        contentDescription = "Download",
                        tint = palette.textPrimary.copy(alpha = 0.86f),
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
        }

        UtilityRailItem(
            label = stringResource(R.string.omp_action_radio),
            labelColor = palette.textSecondary,
            onClick = onStartRadio,
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tabler_broadcast),
                contentDescription = "Radio",
                tint = palette.textPrimary.copy(alpha = 0.86f),
                modifier = Modifier.size(21.dp),
            )
        }

        UtilityRailItem(
            label = stringResource(R.string.omp_action_share),
            labelColor = palette.textSecondary,
            onClick = onShare,
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tabler_share),
                contentDescription = "Share",
                tint = palette.textPrimary.copy(alpha = 0.86f),
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun UtilityRailItem(
    label: String,
    labelColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        icon()
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// -----------------------------------------------------------------------------
// Tab 1: Editorial Left-Aligned Live Synced Lyrics Stage
// -----------------------------------------------------------------------------

@Composable
private fun EditorialLyricsStageContent(
    song: SongItem,
    state: OnlinePlayerUiState,
    palette: OnlineAuraPalette,
    backdrop: GlassBackdropState,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFavorite: () -> Unit,
    onRetryLyrics: () -> Unit,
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
                    scrollOffset = -180,
                )
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Compact Song Ribbon
        CompactTrackHeaderRibbon(
            song = song,
            isPlaying = state.isPlaying,
            palette = palette,
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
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
                        contentPadding = PaddingValues(top = 24.dp, bottom = 72.dp, start = 22.dp, end = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        itemsIndexed(synced, key = { idx, line -> "${idx}_${line.timeMs}" }) { idx, line ->
                            val distance = if (activeIdx >= 0) abs(idx - activeIdx) else 1
                            val isActive = idx == activeIdx
                            val textColor by animateColorAsState(
                                targetValue = when {
                                    isActive -> palette.textPrimary
                                    distance == 1 -> palette.textPrimary.copy(alpha = 0.44f)
                                    else -> palette.textPrimary.copy(alpha = 0.22f)
                                },
                                animationSpec = tween(260),
                                label = "editorialLyricColor",
                            )
                            val accentBarHeight by animateDpAsState(
                                targetValue = if (isActive) 28.dp else 0.dp,
                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                                label = "lyricBarH",
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onSeekTo(line.timeMs) }
                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.5.dp)
                                        .height(accentBarHeight)
                                        .clip(CircleShape)
                                        .background(palette.primaryAccent),
                                )
                                Text(
                                    text = line.text,
                                    fontSize = if (isActive) 25.sp else 20.sp,
                                    lineHeight = if (isActive) 33.sp else 28.sp,
                                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = textColor,
                                    textAlign = TextAlign.Start,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }

                !state.plainLyrics.isNullOrBlank() -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 20.dp),
                    ) {
                        Text(
                            text = state.plainLyrics,
                            fontSize = 19.sp,
                            lineHeight = 31.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textPrimary.copy(alpha = 0.88f),
                            textAlign = TextAlign.Start,
                        )
                    }
                }

                else -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tabler_typography),
                                contentDescription = null,
                                tint = palette.textPrimary.copy(alpha = 0.32f),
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
        }

        // Pinned Compact Glass Mini-Controls Bar
        CompactPinnedTransportBar(
            state = state,
            palette = palette,
            backdrop = backdrop,
            onTogglePlayPause = onTogglePlayPause,
            onPrevious = onPrevious,
            onNext = onNext,
            onSeekTo = onSeekTo,
            onToggleFavorite = onToggleFavorite,
        )
    }
}

// -----------------------------------------------------------------------------
// Tab 2: Inline Up Next & Radio Stage
// -----------------------------------------------------------------------------

@Composable
private fun InlineUpNextStageContent(
    song: SongItem,
    state: OnlinePlayerUiState,
    palette: OnlineAuraPalette,
    backdrop: GlassBackdropState,
    onSelectIndex: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onStartRadio: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFavorite: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        CompactTrackHeaderRibbon(
            song = song,
            isPlaying = state.isPlaying,
            palette = palette,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.mps_up_next),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = palette.textPrimary,
                )
                if (state.queue.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.activeContainer)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "${state.queue.size}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.onActiveContainer,
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = palette.activeContainer,
                border = BorderStroke(0.6.dp, palette.primaryAccent.copy(alpha = 0.25f)),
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

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (state.queue.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.mps_queue_empty),
                        fontSize = 14.sp,
                        color = palette.textSecondary,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(state.queue, key = { idx, item -> "aura_q_${idx}_${item.videoId}" }) { idx, item ->
                        val isCurrent = idx == state.queueIndex
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isCurrent) palette.activeContainer.copy(alpha = if (palette.isDark) 0.64f else 0.78f)
                                    else palette.chipFallback.copy(alpha = if (palette.isDark) 0.36f else 0.45f),
                                )
                                .border(
                                    width = if (isCurrent) 0.8.dp else 0.5.dp,
                                    color = if (isCurrent) palette.primaryAccent.copy(alpha = 0.45f)
                                    else palette.borderSubtle.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(16.dp),
                                )
                                .clickable { onSelectIndex(idx) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ArtworkImage(
                                videoId = item.videoId,
                                fallbackUrl = item.thumbnailUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(palette.deckFallback),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    fontSize = 14.sp,
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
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
                                IconButton(
                                    onClick = { onRemoveIndex(idx) },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_tabler_x),
                                        contentDescription = "Remove",
                                        tint = palette.textSecondary.copy(alpha = 0.78f),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            } else {
                                MiniEqualizerBars(isPlaying = state.isPlaying, color = palette.primaryAccent)
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                        }
                    }
                }
            }
        }

        CompactPinnedTransportBar(
            state = state,
            palette = palette,
            backdrop = backdrop,
            onTogglePlayPause = onTogglePlayPause,
            onPrevious = onPrevious,
            onNext = onNext,
            onSeekTo = onSeekTo,
            onToggleFavorite = onToggleFavorite,
        )
    }
}

// -----------------------------------------------------------------------------
// Shared Compact Track Ribbon & Pinned Transport Bar (for Lyrics & Up Next tabs)
// -----------------------------------------------------------------------------

@Composable
private fun CompactTrackHeaderRibbon(
    song: SongItem,
    isPlaying: Boolean,
    palette: OnlineAuraPalette,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.chipFallback.copy(alpha = if (palette.isDark) 0.54f else 0.68f))
            .border(0.6.dp, palette.borderSubtle, RoundedCornerShape(16.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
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
                .clip(RoundedCornerShape(10.dp))
                .background(palette.deckFallback),
        )
        Column(modifier = Modifier.weight(1f)) {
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
        MiniEqualizerBars(isPlaying = isPlaying, color = palette.primaryAccent)
        Spacer(modifier = Modifier.width(2.dp))
    }
}

@Composable
private fun CompactPinnedTransportBar(
    state: OnlinePlayerUiState,
    palette: OnlineAuraPalette,
    backdrop: GlassBackdropState,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val safeDuration = state.duration.coerceAtLeast(1L)
    val frac = (state.position.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .glassSurfaceBackdrop(
                backdrop = backdrop,
                isDark = palette.isDark,
                fallbackColor = palette.deckFallback,
                cornerRadius = 24.dp,
                blurRadius = 18.dp,
                stroke = if (palette.isDark) GlassEdgeStrokes.ControlDark else GlassEdgeStrokes.ControlLight,
                glossAlpha = 0.95f,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Slim interactive scrub bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = formatPlayerMs(state.position),
                fontSize = 10.5.sp,
                color = palette.textSecondary,
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(14.dp)
                    .pointerInput(safeDuration) {
                        detectTapGestures { offset ->
                            val f = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            onSeekTo((f * safeDuration).toLong())
                        }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(palette.textPrimary.copy(alpha = 0.16f)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(frac)
                            .clip(CircleShape)
                            .background(palette.primaryAccent),
                    )
                }
            }
            Text(
                text = if (state.duration > 0L) formatPlayerMs(state.duration) else "--:--",
                fontSize = 10.5.sp,
                color = palette.textSecondary,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(40.dp)) {
                Icon(
                    painter = painterResource(
                        if (state.isFavorite) R.drawable.ic_tabler_heart_filled
                        else R.drawable.ic_tabler_heart,
                    ),
                    contentDescription = "Favorite",
                    tint = if (state.isFavorite) palette.heartTint else palette.textSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            IconButton(onClick = onPrevious, modifier = Modifier.size(42.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_tabler_player_skip_back),
                    contentDescription = "Previous",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(palette.primaryAccent)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = "Play/Pause",
                    tint = palette.onPrimaryAccent,
                    modifier = Modifier.size(22.dp),
                )
            }
            IconButton(onClick = onNext, modifier = Modifier.size(42.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_tabler_player_skip_forward),
                    contentDescription = "Next",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(modifier = Modifier.width(40.dp))
        }
    }
}

@Composable
private fun MiniEqualizerBars(
    isPlaying: Boolean,
    color: Color,
    barHeightDp: Float = 15f,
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
        horizontalArrangement = Arrangement.spacedBy(2.2.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(barHeightDp.dp),
    ) {
        listOf(
            if (isPlaying) bar1 else 0.35f,
            if (isPlaying) bar2 else 0.65f,
            if (isPlaying) bar3 else 0.40f,
        ).forEach { frac ->
            Box(
                modifier = Modifier
                    .width(2.4.dp)
                    .height((barHeightDp * frac).dp)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

// -----------------------------------------------------------------------------
// Audio & Player Options Sheet
// -----------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnlinePlayerOptionsSheet(
    song: SongItem,
    state: OnlinePlayerUiState,
    palette: OnlineAuraPalette,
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
                            color = if (selected) palette.primaryAccent else palette.chipFallback,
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
                            color = if (selected) palette.primaryAccent else palette.chipFallback,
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
                        color = if (state.sleepAfterCurrentTrack) palette.primaryAccent else palette.chipFallback,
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
                    .background(palette.chipFallback.copy(alpha = if (palette.isDark) 0.65f else 0.85f))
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
