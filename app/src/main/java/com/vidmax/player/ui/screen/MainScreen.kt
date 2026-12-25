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
import com.vidmax.player.ui.components.GlassBackdropState
import com.vidmax.player.ui.components.GlassEdgeStrokes
import com.vidmax.player.ui.components.UpdateResultDialog
import com.vidmax.player.ui.components.glassBackdropSource
import com.vidmax.player.ui.components.glassCapsuleBackdrop
import com.vidmax.player.ui.components.glassEdgeRim
import com.vidmax.player.ui.components.glassSurfaceBackdrop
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
    var pendingToolLaunch by remember { mutableStateOf<ToolLaunchRequest?>(null) }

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
        enabled = isMusicPlayerOpen || isSettingsOpen || openedPlaylistTitle.isNotEmpty() || selectedScreen != visibleNavItems.firstOrNull()?.label || currentFolderPath.isNotEmpty()
    ) {
        if (isMusicPlayerOpen) {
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
                                    onOpenFullPlayer = { isMusicPlayerOpen = true },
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

            // MINI PLAYER BAR (Local Music — Liquid Glass)
            val miniColors = MaterialTheme.colorScheme
            val miniIsDark = miniColors.background.luminance() < 0.5f
            val miniShape = RoundedCornerShape(22.dp)
            AnimatedVisibility(
                visible = showMusicRecentBar && !isScrollingDown.value,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(180)),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(150))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 8.dp)
                        .shadow(
                            elevation = 14.dp,
                            shape = miniShape,
                            ambientColor = Color.Black.copy(alpha = if (miniIsDark) 0.28f else 0.10f),
                            spotColor = Color.Black.copy(alpha = if (miniIsDark) 0.44f else 0.20f)
                        )
                        .clip(miniShape)
                        .glassSurfaceBackdrop(
                            backdrop = backdropState,
                            isDark = miniIsDark,
                            fallbackColor = miniColors.surfaceContainer,
                            cornerRadius = 22.dp,
                            blurRadius = 22.dp,
                            stroke = if (miniIsDark) GlassEdgeStrokes.CapsuleDark else GlassEdgeStrokes.CapsuleLight
                        )
                        .clickable { isMusicPlayerOpen = true }
                ) {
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

        // MUSIC PLAYER OVERLAY
        AnimatedVisibility(
            visible = isMusicPlayerOpen,
            enter = slideInVertically(initialOffsetY = { fullHeight -> fullHeight }, animationSpec = tween(durationMillis = 400, easing = FastOutSlowInEasing)),
            exit = slideOutVertically(targetOffsetY = { fullHeight -> fullHeight }, animationSpec = tween(350, easing = FastOutSlowInEasing)),
            modifier = Modifier.fillMaxSize().zIndex(10f)
        ) {
            Box(modifier = Modifier.fillMaxSize().clickable(enabled = false) {}) {
                MusicPlayerScreen(
                    viewModel = viewModel,
                    musicPlayerViewModel = playerViewModel,
                    onBack = { isMusicPlayerOpen = false }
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
 * KernelSU / Miuix HyperOS 4-style floating glass navigation pill.
 *
 * - Real-time blurred backdrop shaded with Miuix `PuredThinGlass` (API 33+ AGSL,
 *   API 31–32 RenderEffect blur fallback, translucent glass fallback below API 31)
 * - Directional hemispheric specular rim light along capsule and indicator edges
 * - Neutral frosted glass indicator pill (no colored glow) with 3.5dp concentric inset
 * - Independent leading/trailing springs, press scale, edge rubber-banding, RTL
 *   coordinate mapping and haptic scrubbing feedback
 * - Crisp white 24dp icons and 11sp labels in dark mode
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

    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val selectedIndex = items.indexOfFirst { it.label == selectedLabel }.coerceAtLeast(0)
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val pillShape = CircleShape
    val indicatorShape = CircleShape

    val contentStartPx = with(density) { 8.dp.toPx() }
    val contentInsetPx = contentStartPx
    val overhangPx = with(density) { 4.5.dp.toPx() } // 8 - 4.5 = 3.5dp concentric edge gap
    val indicatorInsetVerticalPx = with(density) { 3.5.dp.toPx() }
    val rubberBandPx = with(density) { 3.5.dp.toPx() }

    var barWidthPx by remember { mutableFloatStateOf(0f) }
    var pressedIndex by remember { mutableIntStateOf(-1) }
    var dragging by remember { mutableStateOf(false) }

    val leftAnim = remember { Animatable(0f) }
    val rightAnim = remember { Animatable(0f) }
    val panelOffsetAnim = remember { Animatable(0f) }

    val panelOffset by remember(rubberBandPx) {
        derivedStateOf {
            if (barWidthPx <= 0f) {
                0f
            } else {
                val fraction = (panelOffsetAnim.value / barWidthPx).coerceIn(-1f, 1f)
                rubberBandPx * fraction.sign * EaseOut.transform(abs(fraction))
            }
        }
    }

    // Miuix GlassMotion springs: (damping, response) -> stiffness = (2*pi/response)^2
    val leadingSpring = remember {
        spring<Float>(dampingRatio = 0.70f, stiffness = 247f, visibilityThreshold = 0.0015f)
    }
    val trailingSpring = remember {
        spring<Float>(dampingRatio = 0.75f, stiffness = 158f, visibilityThreshold = 0.0015f)
    }
    val dragFollowSpring = remember {
        spring<Float>(dampingRatio = 1f, stiffness = 1754f, visibilityThreshold = 0.0015f)
    }
    val panelResetSpring = remember {
        spring<Float>(dampingRatio = 1f, stiffness = 300f, visibilityThreshold = 0.5f)
    }

    fun slotWidthPx(): Float {
        val usable = barWidthPx - contentStartPx - contentInsetPx
        return if (usable <= 0f) 0f else usable / items.size
    }

    fun visualIndex(index: Int): Int = if (isLtr) index else items.lastIndex - index

    fun targetLeftPx(index: Int): Float = contentStartPx - overhangPx + visualIndex(index) * slotWidthPx()

    fun targetRightPx(index: Int): Float = contentStartPx + overhangPx + (visualIndex(index) + 1) * slotWidthPx()

    fun clampBounds(left: Float, right: Float): Pair<Float, Float> {
        val minEdge = (contentStartPx - overhangPx).coerceIn(0f, barWidthPx / 2f)
        val maxEdge = (barWidthPx - (contentInsetPx - overhangPx)).coerceAtLeast(minEdge)
        val l = left.coerceIn(minEdge, maxEdge)
        val r = right.coerceIn(l, maxEdge)
        return l to r
    }

    fun edgeSpring(leading: Boolean): SpringSpec<Float> =
        if (leading) leadingSpring else trailingSpring

    fun animateIndicatorTo(newLeft: Float, newRight: Float) {
        if (leftAnim.targetValue == newLeft && rightAnim.targetValue == newRight) return
        val leftSpec = edgeSpring(newLeft <= leftAnim.value)
        val rightSpec = edgeSpring(newLeft > leftAnim.value)
        scope.launch { leftAnim.animateTo(newLeft, leftSpec) }
        scope.launch { rightAnim.animateTo(newRight, rightSpec) }
    }

    fun animateIndicatorWith(
        newLeft: Float,
        newRight: Float,
        leftSpec: SpringSpec<Float>,
        rightSpec: SpringSpec<Float>
    ) {
        if (leftAnim.targetValue == newLeft && rightAnim.targetValue == newRight) return
        scope.launch { leftAnim.animateTo(newLeft, leftSpec) }
        scope.launch { rightAnim.animateTo(newRight, rightSpec) }
    }

    // Settle the indicator on the committed selection whenever it changes or a drag ends.
    LaunchedEffect(selectedIndex, items, barWidthPx, dragging, isLtr) {
        if (dragging) return@LaunchedEffect
        if (slotWidthPx() <= 0f) return@LaunchedEffect
        val targetL = targetLeftPx(selectedIndex)
        val targetR = targetRightPx(selectedIndex)
        if (rightAnim.value <= leftAnim.value) {
            leftAnim.snapTo(targetL)
            rightAnim.snapTo(targetR)
        } else {
            animateIndicatorTo(targetL, targetR)
        }
    }

    val pressProgress by animateFloatAsState(
        targetValue = if (pressedIndex >= 0) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.9f,
            stiffness = 600f,
            visibilityThreshold = 0.001f
        ),
        label = "navPress"
    )

    val latestSelectedIndex by rememberUpdatedState(selectedIndex)
    val latestOnSelect by rememberUpdatedState(onSelect)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 440.dp)
            .padding(horizontal = 16.dp)
            .padding(bottom = 10.dp)
            .height(62.dp)
            .graphicsLayer { translationX = panelOffset }
            .onGloballyPositioned { coordinates ->
                barWidthPx = coordinates.size.width.toFloat()
            }
            .shadow(
                elevation = 14.dp,
                shape = pillShape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.30f else 0.10f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.48f else 0.22f)
            )
            .clip(pillShape)
            .glassCapsuleBackdrop(
                backdrop = backdropState,
                isDark = isDark,
                fallbackColor = colors.surfaceContainer,
                blurRadius = 24.dp,
                stroke = if (isDark) GlassEdgeStrokes.CapsuleDark else GlassEdgeStrokes.CapsuleLight
            )
    ) {
        // Neutral frosted glass indicator pill with concentric inset and specular rim
        if (barWidthPx > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layout { measurable, constraints ->
                        val bounds = clampBounds(leftAnim.value, rightAnim.value)
                        val width = (bounds.second - bounds.first).roundToInt()
                        val height = (constraints.maxHeight - indicatorInsetVerticalPx * 2f)
                            .roundToInt()
                            .coerceAtLeast(1)
                        if (width <= 1) {
                            val placeable = measurable.measure(Constraints.fixed(0, 0))
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.place(0, 0)
                            }
                        } else {
                            val placeable = measurable.measure(Constraints.fixed(width, height))
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.place(
                                    bounds.first.roundToInt(),
                                    ((constraints.maxHeight - height) / 2f).roundToInt()
                                )
                            }
                        }
                    }
                    .graphicsLayer {
                        val s = 1f - 0.08f * pressProgress
                        scaleX = s
                        scaleY = s
                    }
                    .clip(indicatorShape)
                    .drawBehind {
                        // Neutral frosted pill fill matching iPhone Liquid Glass reference
                        drawRect(
                            color = if (isDark) {
                                Color.White.copy(alpha = 0.16f + 0.10f * pressProgress)
                            } else {
                                Color.Black.copy(alpha = 0.07f + 0.07f * pressProgress)
                            }
                        )
                        // Subtle vertical inner frosted highlight sheen
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = if (isDark) listOf(
                                    Color.White.copy(alpha = 0.11f),
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.045f)
                                ) else listOf(
                                    Color.White.copy(alpha = 0.36f),
                                    Color.Transparent
                                )
                            )
                        )
                        // Soft luminous center glow while pressed/scrubbing
                        if (pressProgress > 0.01f) {
                            val glowRadius = size.width.coerceAtLeast(size.height) * 0.72f
                            val glowAlpha = (if (isDark) 0.10f else 0.16f) * pressProgress
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = glowAlpha),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                                    radius = glowRadius
                                )
                            )
                        }
                    }
                    .glassEdgeRim(
                        config = if (isDark) GlassEdgeStrokes.IndicatorDark else GlassEdgeStrokes.IndicatorLight,
                        alpha = 0.85f + 0.15f * pressProgress,
                        isDark = isDark
                    )
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .selectableGroup()
                .pointerInput(items, barWidthPx, isLtr) {
                    if (items.isEmpty()) return@pointerInput
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val slot = slotWidthPx()
                        if (slot <= 0f) return@awaitEachGesture

                        fun indexAt(x: Float): Int {
                            val logicalX = if (isLtr) x else barWidthPx - x
                            return ((logicalX - contentStartPx) / slot)
                                .toInt()
                                .coerceIn(0, items.lastIndex)
                        }

                        val startX = down.position.x.coerceIn(0f, barWidthPx)
                        var currentIndex = indexAt(startX)
                        var dragStarted = false
                        var grabOffset = Float.NaN
                        var released = false

                        down.consume()
                        pressedIndex = currentIndex
                        animateIndicatorTo(
                            targetLeftPx(currentIndex),
                            targetRightPx(currentIndex)
                        )
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    val releaseX = change.position.x.coerceIn(0f, barWidthPx)
                                    val releaseIndex = indexAt(releaseX)
                                    change.consume()
                                    pressedIndex = -1
                                    dragging = false
                                    released = true
                                    scope.launch { panelOffsetAnim.animateTo(0f, panelResetSpring) }
                                    if (releaseIndex != latestSelectedIndex) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        latestOnSelect(items[releaseIndex].label)
                                    } else {
                                        animateIndicatorTo(
                                            targetLeftPx(releaseIndex),
                                            targetRightPx(releaseIndex)
                                        )
                                    }
                                    break
                                }
                                val x = change.position.x
                                val deltaX = x - change.previousPosition.x
                                if (!dragStarted && abs(x - down.position.x) < touchSlop) {
                                    // Within touch slop: preview the slot under the finger.
                                    val hovered = indexAt(x.coerceIn(0f, barWidthPx))
                                    if (hovered != currentIndex) {
                                        currentIndex = hovered
                                        pressedIndex = hovered
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        animateIndicatorTo(
                                            targetLeftPx(hovered),
                                            targetRightPx(hovered)
                                        )
                                    }
                                    change.consume()
                                    continue
                                }
                                if (!dragStarted) {
                                    dragStarted = true
                                    dragging = true
                                    grabOffset = down.position.x - targetLeftPx(currentIndex)
                                }
                                val slotNow = slotWidthPx()
                                val chipWidth = slotNow + overhangPx * 2f
                                val minLeft = (contentStartPx - overhangPx).coerceAtLeast(0f)
                                val maxLeft = (barWidthPx - (contentInsetPx - overhangPx) - chipWidth)
                                    .coerceAtLeast(minLeft)
                                val rawChipLeft = x - grabOffset
                                val chipLeft = rawChipLeft.coerceIn(minLeft, maxLeft)
                                val chipEnd = chipLeft + chipWidth

                                // Rubber-band the floating capsule horizontally when pushing past edges
                                if ((rawChipLeft < minLeft && deltaX < 0f) ||
                                    (rawChipLeft > maxLeft && deltaX > 0f)
                                ) {
                                    scope.launch { panelOffsetAnim.snapTo(panelOffsetAnim.value + deltaX) }
                                } else if (panelOffsetAnim.value != 0f) {
                                    val nextOffset = panelOffsetAnim.value + deltaX
                                    val settled = if (nextOffset.sign != panelOffsetAnim.value.sign) 0f else nextOffset
                                    scope.launch { panelOffsetAnim.snapTo(settled) }
                                }

                                val nextIndex = indexAt(x.coerceIn(0f, barWidthPx))
                                val changedItem = nextIndex != currentIndex
                                val trail = if (changedItem) {
                                    0f
                                } else {
                                    (abs(deltaX) * 4f).coerceAtMost(60f)
                                }
                                val targetL = if (deltaX > 0f && chipEnd < barWidthPx) {
                                    chipLeft - trail
                                } else {
                                    chipLeft
                                }
                                val targetR = if (deltaX < 0f && chipLeft > 0f) {
                                    chipEnd + trail
                                } else {
                                    chipEnd
                                }
                                val follow = !changedItem
                                val movingRight = deltaX > 0f
                                val leftSpec = if (follow) dragFollowSpring else edgeSpring(!movingRight)
                                val rightSpec = if (follow) dragFollowSpring else edgeSpring(movingRight)
                                animateIndicatorWith(targetL, targetR, leftSpec, rightSpec)
                                if (changedItem) {
                                    currentIndex = nextIndex
                                    pressedIndex = nextIndex
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                change.consume()
                            }
                        } finally {
                            if (!released) {
                                pressedIndex = -1
                                dragging = false
                                scope.launch { panelOffsetAnim.animateTo(0f, panelResetSpring) }
                                animateIndicatorTo(
                                    targetLeftPx(latestSelectedIndex),
                                    targetRightPx(latestSelectedIndex)
                                )
                            }
                        }
                    }
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { index, item ->
                val selected = index == selectedIndex
                val isPressed = pressedIndex == index
                val contentAlpha by animateFloatAsState(
                    targetValue = if (isPressed) 0.65f else 1f,
                    animationSpec = tween(150),
                    label = "navTabAlpha"
                )
                val tint by animateColorAsState(
                    targetValue = if (isDark) {
                        if (selected) Color.White else Color.White.copy(alpha = 0.88f)
                    } else {
                        if (selected) colors.onSurface else colors.onSurface.copy(alpha = 0.76f)
                    },
                    animationSpec = tween(150),
                    label = "navTint"
                )
                val iconRes = when (item.label) {
                    "Videos" -> R.drawable.ic_video_library
                    "Music" -> R.drawable.ic_music_ring
                    "Network" -> R.drawable.ic_tabler_server
                    "Online" -> R.drawable.ic_tabler_search
                    "Tools" -> R.drawable.ic_nav_tools
                    else -> R.drawable.ic_video_library
                }
                val label = when (item.label) {
                    "Videos" -> stringResource(R.string.main_tab_videos)
                    "Music" -> stringResource(R.string.main_tab_music)
                    "Network" -> stringResource(R.string.main_tab_network)
                    "Online" -> stringResource(R.string.main_tab_online)
                    "Tools" -> stringResource(R.string.main_tab_tools)
                    else -> stringResource(R.string.main_tab_videos)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics(mergeDescendants = true) {
                            role = Role.Tab
                            this.selected = selected
                            onClick {
                                onSelect(item.label)
                                true
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .padding(horizontal = 5.dp, vertical = 6.dp)
                            .graphicsLayer { alpha = contentAlpha },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(1.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = iconRes),
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = label,
                            color = tint,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}
