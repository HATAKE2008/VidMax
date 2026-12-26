package com.vidmax.player.ui.screen

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import com.vidmax.player.R
import com.vidmax.player.data.model.VideoItem
import com.styropyr0.prismal.PrismalGlass
import com.styropyr0.prismal.PrismalGlassSurface
import com.styropyr0.prismal.components.LocalPrismalBottomTabHighlightedIndex
import com.styropyr0.prismal.components.PrismalGlassBottomTab
import com.styropyr0.prismal.components.PrismalGlassBottomTabs
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle
import com.vidmax.player.ui.components.GlassBackdropState
import com.vidmax.player.ui.components.UpdateResultDialog
import com.vidmax.player.ui.components.glassBackdropSource
import com.vidmax.player.ui.components.rememberGlassBackdrop
import com.vidmax.player.utils.UpdateChecker
import com.vidmax.player.viewmodel.LibraryViewModel
import com.vidmax.player.viewmodel.MusicHomeViewModel
import com.vidmax.player.viewmodel.MusicPlayerViewModel
import com.vidmax.player.viewmodel.MusicSearchViewModel
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class NavItem(val label: String)

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun MainScreen(viewModel: LibraryViewModel, onVideoClick: (List<VideoItem>, Int) -> Unit) {
    val context = LocalContext.current

    // 🌐 Online Music ViewModels Initialize
    val homeViewModel: MusicHomeViewModel = hiltViewModel()
    val searchViewModel: MusicSearchViewModel = hiltViewModel()
    val playerViewModel: MusicPlayerViewModel = hiltViewModel()

    // Unified tab order (Videos, Music, Network, Online, Tools). Previously
    // saved custom orders are honored, with new tabs appended at the end.
    val navItemsState = remember {
        val defaultTabs = listOf("Videos", "Music", "Network", "Online", "Tools")
        val savedOrderStr = context
            .getSharedPreferences("NavPrefs", Context.MODE_PRIVATE)
            .getString("nav_order", "") ?: ""
        val savedTabs = if (savedOrderStr.isNotBlank()) {
            savedOrderStr.split(",").filter { it in defaultTabs }.distinct()
        } else {
            emptyList()
        }
        (savedTabs + defaultTabs.filter { it !in savedTabs }).map { NavItem(it) }
    }

    // Selected screen name tracking
    var selectedScreen by rememberSaveable { mutableStateOf("Videos") }

    val localMode by viewModel.localMode.collectAsState()
    val musicPlayerEnabled by viewModel.musicPlayerEnabled.collectAsState()

    val visibleNavItems = remember(navItemsState, localMode, musicPlayerEnabled) {
        navItemsState.filter { item ->
            when (item.label) {
                "Music" -> musicPlayerEnabled
                "Network", "Online" -> !localMode
                else -> true
            }
        }
    }
    LaunchedEffect(visibleNavItems, localMode) {
        val labels = visibleNavItems.map { it.label }
        if (selectedScreen !in labels) {
            selectedScreen = labels.firstOrNull() ?: "Videos"
        }
    }

    var isSettingsOpen by rememberSaveable { mutableStateOf(false) }
    var isMusicPlayerOpen by rememberSaveable { mutableStateOf(false) }
    var isOnlinePlayerOpen by rememberSaveable { mutableStateOf(false) }
    var pendingToolLaunch by remember { mutableStateOf<ToolLaunchRequest?>(null) }

    val onlinePlayerState by playerViewModel.uiState.collectAsState()
    LaunchedEffect(onlinePlayerState.currentSong) {
        if (onlinePlayerState.currentSong == null) {
            isOnlinePlayerOpen = false
        }
    }

    // 🔄 Automatic update check on launch (GitHub releases), only when enabled
    var updateResult by remember { mutableStateOf<UpdateChecker.CheckResult?>(null) }
    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("AppPrefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("update_notifications", true)) {
            val result = UpdateChecker.checkForUpdate()
            if (result is UpdateChecker.CheckResult.Success &&
                UpdateChecker.isNewerVersion(result.info)
            ) {
                updateResult = result
            }
        }
    }

    val currentFolderPath by viewModel.currentFolderPath.collectAsState()
    val openedPlaylistTitle by viewModel.openedPlaylistTitle.collectAsState()

    val recentMusicTitle by viewModel.recentlyPlayedTitle.collectAsState()
    val recentMusicPath by viewModel.recentlyPlayedPath.collectAsState()
    val isAudioPlaying by viewModel.isAudioPlaying.collectAsState()

    val currentPosition by viewModel.audioPosition.collectAsState()
    val duration by viewModel.audioDuration.collectAsState()
    val currentArtist by viewModel.currentAudioArtist.collectAsState()
    val favoritePaths by viewModel.favoriteAudioPaths.collectAsState()
    val isFavorite = favoritePaths.contains(recentMusicPath)

    val audioProgress = if (duration > 0) (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0f

    var albumArtBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    val isScrollingDown = remember { mutableStateOf(false) }

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -15f) {
                    isScrollingDown.value = true
                } else if (available.y > 15f) {
                    isScrollingDown.value = false
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(recentMusicPath) {
        if (recentMusicPath.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                try {
                    val mmr = android.media.MediaMetadataRetriever()
                    val uri: Uri =
                        if (recentMusicPath.startsWith("/")) {
                            Uri.fromFile(File(recentMusicPath))
                        } else {
                            Uri.parse(recentMusicPath)
                        }
                    mmr.setDataSource(context, uri)

                    val pic = mmr.embeddedPicture
                    if (pic != null) {
                        val bmp = android.graphics.BitmapFactory.decodeByteArray(pic, 0, pic.size)
                        albumArtBitmap = bmp.asImageBitmap()
                    } else {
                        albumArtBitmap = null
                    }
                    mmr.release()
                } catch (e: Exception) {
                    albumArtBitmap = null
                }
            }
        } else {
            albumArtBitmap = null
        }
    }

    // 🔄 ব্যাক হ্যান্ডলার
    BackHandler(
        enabled = isOnlinePlayerOpen || isMusicPlayerOpen || isSettingsOpen || openedPlaylistTitle.isNotEmpty() || selectedScreen != visibleNavItems.firstOrNull()?.label || currentFolderPath.isNotEmpty()
    ) {
        if (isOnlinePlayerOpen) {
            isOnlinePlayerOpen = false
        } else if (isMusicPlayerOpen) {
            isMusicPlayerOpen = false
        } else if (isSettingsOpen) {
            isSettingsOpen = false
        } else if (openedPlaylistTitle.isNotEmpty()) {
            viewModel.closePlaylist()
        } else if (currentFolderPath.isNotEmpty()) {
            viewModel.closeFolder()
        } else if (selectedScreen != visibleNavItems.firstOrNull()?.label) {
            selectedScreen = visibleNavItems.firstOrNull()?.label ?: "Videos"
        }
    }

    val handleVideoClick = { videos: List<VideoItem>, index: Int ->
        playerViewModel.clearPlayer()
        viewModel.pauseAudio()
        onVideoClick(videos, index)
    }

    val showMusicRecentBar = (selectedScreen == "Music" || openedPlaylistTitle.isNotEmpty()) && recentMusicTitle.isNotEmpty()

    val backdropState = rememberGlassBackdrop(backgroundColor = MaterialTheme.colorScheme.background)

    Box(modifier = Modifier.fillMaxSize().nestedScroll(nestedScrollConnection)) {
        Scaffold(
            modifier = Modifier.glassBackdropSource(backdropState),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(paddingValues)
            ) {
                if (openedPlaylistTitle.isNotEmpty()) {
                    PlaylistScreen(
                        viewModel = viewModel,
                        onBack = { viewModel.closePlaylist() },
                        onAudioClick = { audioList, index ->
                            playerViewModel.clearPlayer()
                            viewModel.playAudioFromList(audioList, index)
                        }
                    )
                } else {
                    // 🌟 Flutter-style Fade + Scale Page Transition
                    AnimatedContent(
                        targetState = selectedScreen,
                        transitionSpec = {
                            (fadeIn(tween(250, easing = FastOutSlowInEasing)) +
                             scaleIn(initialScale = 0.96f, animationSpec = tween(250, easing = FastOutSlowInEasing)))
                             .togetherWith(
                                 fadeOut(tween(250, easing = FastOutSlowInEasing)) +
                                 scaleOut(targetScale = 0.96f, animationSpec = tween(250, easing = FastOutSlowInEasing))
                             )
                        },
                        label = "pageTransition"
                    ) { screen ->
                        when (screen) {
                            "Videos" -> HomeScreen(
                                viewModel = viewModel,
                                onVideoClick = handleVideoClick,
                                onSettingsClick = { isSettingsOpen = true },
                                onOpenTool = { req ->
                                    pendingToolLaunch = req
                                    selectedScreen = "Tools"
                                    viewModel.closeFolder()
                                    viewModel.closePlaylist()
                                }
                            )
                            "Music" -> MusicScreen(
                                viewModel = viewModel,
                                onSettingsClick = { isSettingsOpen = true },
                                onAudioClick = { audioList, index ->
                                    playerViewModel.clearPlayer()
                                    viewModel.playAudioFromList(audioList, index)
                                },
                                onOpenFavorites = { viewModel.openFavorites() },
                                onOpenMyMix = { viewModel.openMyMix() }
                            )
                            "Online" -> {
                                OnlineMusicScreen(
                                    homeViewModel = homeViewModel,
                                    searchViewModel = searchViewModel,
                                    playerViewModel = playerViewModel,
                                    onOpenFullPlayer = { isOnlinePlayerOpen = true },
                                    onSettingsClick = { isSettingsOpen = true },
                                    libraryViewModel = viewModel
                                )
                            }
                            "Network" -> {
                                NetworkScreen(libraryViewModel = viewModel)
                            }
                            "Tools" -> ToolsScreen(
                                viewModel = viewModel,
                                onPlayVideo = handleVideoClick,
                                onPlayAudio = { audioList, index ->
                                    playerViewModel.clearPlayer()
                                    viewModel.playAudioFromList(audioList, index)
                                },
                                launchRequest = pendingToolLaunch,
                                onLaunchConsumed = { pendingToolLaunch = null }
                            )
                        }
                    }
                }
            }
        }

        Column(modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {

            // MINI PLAYER BAR (Local Music — Liquid Glass or solid Normal)
            val miniColors = MaterialTheme.colorScheme
            val miniIsDark = miniColors.background.luminance() < 0.5f
            val miniDensity = LocalDensity.current
            AnimatedVisibility(
                visible = showMusicRecentBar && !isScrollingDown.value,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(180)),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(150))
            ) {
                val miniPlayerContent: @Composable BoxScope.() -> Unit = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(
                                    if (miniIsDark) Color.White.copy(alpha = 0.08f)
                                    else miniColors.surfaceVariant
                                )
                                .border(
                                    width = 0.6.dp,
                                    color = if (miniIsDark) Color.White.copy(alpha = 0.16f)
                                    else Color.Black.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(11.dp)
                                )
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    playerViewModel.clearPlayer()
                                    viewModel.toggleAudio()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (albumArtBitmap != null) {
                                Image(
                                    bitmap = albumArtBitmap!!,
                                    contentDescription = "Album Art",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_tabler_music),
                                    contentDescription = null,
                                    tint = if (miniIsDark) Color.White.copy(alpha = 0.85f) else miniColors.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.28f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(
                                        id = if (isAudioPlaying) R.drawable.ic_pause else R.drawable.ic_play
                                    ),
                                    contentDescription = "Play/Pause",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = recentMusicTitle,
                                color = if (miniIsDark) Color.White else miniColors.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = currentArtist.ifEmpty { stringResource(R.string.main_default_artist) },
                                color = if (miniIsDark) Color.White.copy(alpha = 0.68f) else miniColors.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(4.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    playerViewModel.clearPlayer()
                                    viewModel.nextAudio()
                                },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_tabler_player_skip_forward),
                                    contentDescription = "Next Track",
                                    tint = if (miniIsDark) Color.White.copy(alpha = 0.92f) else miniColors.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            IconButton(
                                onClick = { viewModel.toggleFavorite(recentMusicPath) },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) ImageVector.vectorResource(R.drawable.ic_tabler_heart_filled) else ImageVector.vectorResource(R.drawable.ic_tabler_heart),
                                    contentDescription = "Favorite",
                                    tint = if (isFavorite) Color(0xFFFF3B5C)
                                    else if (miniIsDark) Color.White.copy(alpha = 0.88f) else miniColors.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Thin inset progress track
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 2.dp)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(
                                if (miniIsDark) Color.White.copy(alpha = 0.14f)
                                else Color.Black.copy(alpha = 0.10f)
                            )
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(audioProgress)
                                .clip(CircleShape)
                                .background(
                                    if (miniIsDark) Color.White.copy(alpha = 0.88f)
                                    else miniColors.primary
                                )
                        )
                    }
                }

                if (backdropState.glassEnabled) {
                    PrismalGlassSurface(
                        backdrop = backdropState.prismalLayer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp),
                        shape = { PrismalRoundedRectangle(22.dp) },
                        onClick = { isMusicPlayerOpen = true },
                        blurRadius = 14.dp,
                        refractionHeightPx = with(miniDensity) { 14.dp.toPx() },
                        refractionAmountPx = with(miniDensity) { 26.dp.toPx() },
                        chromaticAberration = 0.18f,
                        saturation = 1.45f,
                        surfaceColor = if (miniIsDark) {
                            Color(0xFF161820).copy(alpha = 0.48f)
                        } else {
                            Color.White.copy(alpha = 0.54f)
                        },
                        content = miniPlayerContent
                    )
                } else {
                    val miniShape = RoundedCornerShape(22.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 8.dp)
                            .shadow(
                                elevation = 8.dp,
                                shape = miniShape,
                                ambientColor = Color.Black.copy(alpha = if (miniIsDark) 0.24f else 0.08f),
                                spotColor = Color.Black.copy(alpha = if (miniIsDark) 0.38f else 0.16f)
                            )
                            .clip(miniShape)
                            .background(miniColors.surfaceContainerHigh)
                            .border(
                                width = 0.8.dp,
                                color = miniColors.outlineVariant.copy(alpha = if (miniIsDark) 0.30f else 0.45f),
                                shape = miniShape
                            )
                            .clickable { isMusicPlayerOpen = true },
                        content = miniPlayerContent
                    )
                }
            }

            // Unified floating glass pill (Miuix / KernelSU HyperOS 4 style)
            UnifiedFloatingNavBar(
                items = visibleNavItems,
                selectedLabel = selectedScreen,
                backdropState = backdropState,
                onSelect = { label ->
                    pendingToolLaunch = null
                    selectedScreen = label
                    viewModel.closeFolder()
                    viewModel.closePlaylist()
                },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }

        // SETTINGS OVERLAY
        AnimatedVisibility(
            visible = isSettingsOpen,
            enter = slideInHorizontally(initialOffsetX = { fullWidth -> fullWidth }, animationSpec = tween(350, easing = FastOutSlowInEasing)),
            exit = slideOutHorizontally(targetOffsetX = { fullWidth -> fullWidth }, animationSpec = tween(350, easing = FastOutSlowInEasing)),
            modifier = Modifier.fillMaxSize().zIndex(5f)
        ) {
            Box(modifier = Modifier.fillMaxSize().clickable(enabled = false) {}) {
                SettingsScreen(
                    viewModel = viewModel,
                    onBack = { isSettingsOpen = false }
                )
            }
        }

        // OFFLINE MUSIC PLAYER OVERLAY
        AnimatedVisibility(
            visible = isMusicPlayerOpen,
            enter = slideInVertically(initialOffsetY = { fullHeight -> fullHeight }, animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing)),
            exit = slideOutVertically(targetOffsetY = { fullHeight -> fullHeight }, animationSpec = tween(350, easing = FastOutSlowInEasing)),
            modifier = Modifier.fillMaxSize().zIndex(10f)
        ) {
            Box(modifier = Modifier.fillMaxSize().clickable(enabled = false) {}) {
                MusicPlayerScreen(
                    viewModel = viewModel,
                    onBack = { isMusicPlayerOpen = false }
                )
            }
        }

        // DEDICATED ONLINE MUSIC PLAYER OVERLAY
        AnimatedVisibility(
            visible = isOnlinePlayerOpen,
            enter = slideInVertically(initialOffsetY = { fullHeight -> fullHeight }, animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)),
            exit = slideOutVertically(targetOffsetY = { fullHeight -> fullHeight }, animationSpec = tween(320, easing = FastOutSlowInEasing)),
            modifier = Modifier.fillMaxSize().zIndex(11f)
        ) {
            Box(modifier = Modifier.fillMaxSize().clickable(enabled = false) {}) {
                OnlineMusicPlayerScreen(
                    playerViewModel = playerViewModel,
                    onBack = { isOnlinePlayerOpen = false },
                    onAudioSaved = { viewModel.refreshAudio() }
                )
            }
        }

        // 🔄 UPDATE AVAILABLE DIALOG
        updateResult?.let { result ->
            UpdateResultDialog(
                result = result,
                onDismiss = { updateResult = null },
                onOpenUrl = { url ->
                    updateResult = null
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    context.startActivity(intent)
                }
            )
        }
    }
}

/**
 * Floating bottom navigation bar.
 *
 * - Liquid Glass mode (Android 12+): PrismalAGSL [PrismalGlassBottomTabs] with draggable
 *   3D liquid droplet refraction, chromatic dispersion, press glow, and haptic tick.
 * - Normal mode (user toggle or Android < 12): crisp solid Material 3 floating pill with
 *   a spring-animated active indicator capsule.
 */
@Composable
private fun UnifiedFloatingNavBar(
    items: List<NavItem>,
    selectedLabel: String,
    backdropState: GlassBackdropState,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val selectedIndex = items.indexOfFirst { it.label == selectedLabel }.coerceAtLeast(0)
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f

    if (!backdropState.glassEnabled) {
        val haptic = LocalHapticFeedback.current
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 10.dp)
                .height(64.dp)
                .shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.28f else 0.10f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.18f)
                )
                .clip(CircleShape)
                .background(if (isDark) colors.surfaceContainerHigh else colors.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = colors.outlineVariant.copy(alpha = if (isDark) 0.32f else 0.50f),
                    shape = CircleShape
                )
                .padding(4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            val tabWidth = maxWidth / items.size
            val indicatorOffset by animateDpAsState(
                targetValue = tabWidth * selectedIndex,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "normalNavOffset"
            )
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(colors.primaryContainer)
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val isSelected = index == selectedIndex
                    val tint by animateColorAsState(
                        targetValue = if (isSelected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        animationSpec = tween(150),
                        label = "normalNavTint"
                    )
                    val iconRes = navIconFor(item.label)
                    val label = navLabelFor(item.label)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .semantics(mergeDescendants = true) {
                                role = Role.Tab
                                this.selected = isSelected
                                onClick {
                                    if (!isSelected) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    latestOnSelect(item.label)
                                    true
                                }
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab
                            ) {
                                if (!isSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                latestOnSelect(item.label)
                            },
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            painter = painterResource(id = iconRes),
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(23.dp)
                        )
                        Text(
                            text = label,
                            color = tint,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
        return
    }

    key(items) {
        PrismalGlassBottomTabs(
            selectedTabIndex = { latestSelectedIndex },
            onTabSelected = { index ->
                items.getOrNull(index)?.let { latestOnSelect(it.label) }
            },
            backdrop = backdropState.prismalLayer,
            tabsCount = items.size,
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 10.dp),
            tintDropletContent = false,
            blurRadius = 12.dp,
            refractionHeight = 16.dp,
            refractionAmount = 28.dp,
            dropletChromaticAberration = 0.45f,
            dropletRefractionHeight = 14.dp,
            dropletRefractionAmount = 16.dp,
            pressGlow = if (isDark) 0.35f else 0.7f,
            renderWithLowOverhead = !PrismalGlass.supportsRefraction
        ) {
            val highlightedIndexProvider = LocalPrismalBottomTabHighlightedIndex.current
            items.forEachIndexed { index, item ->
                val isHighlighted = highlightedIndexProvider() == index
                val tint by animateColorAsState(
                    targetValue = if (isDark) {
                        if (isHighlighted) Color.White else Color.White.copy(alpha = 0.80f)
                    } else {
                        if (isHighlighted) colors.onSurface else colors.onSurface.copy(alpha = 0.70f)
                    },
                    animationSpec = tween(150),
                    label = "navTint"
                )
                val iconRes = navIconFor(item.label)
                val label = navLabelFor(item.label)

                PrismalGlassBottomTab(
                    onClick = { latestOnSelect(item.label) }
                ) {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(23.dp)
                    )
                    Text(
                        text = label,
                        color = tint,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = if (isHighlighted) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

private fun navIconFor(label: String): Int = when (label) {
    "Videos" -> R.drawable.ic_video_library
    "Music" -> R.drawable.ic_music_ring
    "Network" -> R.drawable.ic_tabler_server
    "Online" -> R.drawable.ic_tabler_search
    "Tools" -> R.drawable.ic_nav_tools
    else -> R.drawable.ic_video_library
}

@Composable
private fun navLabelFor(label: String): String = when (label) {
    "Videos" -> stringResource(R.string.main_tab_videos)
    "Music" -> stringResource(R.string.main_tab_music)
    "Network" -> stringResource(R.string.main_tab_network)
    "Online" -> stringResource(R.string.main_tab_online)
    "Tools" -> stringResource(R.string.main_tab_tools)
    else -> stringResource(R.string.main_tab_videos)
}
