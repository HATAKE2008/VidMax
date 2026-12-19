package com.vidmax.player.ui.screen

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import com.vidmax.player.R
import com.vidmax.player.data.model.VideoItem
import com.vidmax.player.ui.components.UpdateResultDialog
import com.vidmax.player.utils.UpdateChecker
import com.vidmax.player.viewmodel.LibraryViewModel
import com.vidmax.player.viewmodel.MusicHomeViewModel
import com.vidmax.player.viewmodel.MusicPlayerViewModel
import com.vidmax.player.viewmodel.MusicSearchViewModel
import java.io.File
import kotlin.math.roundToInt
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

    Box(modifier = Modifier.fillMaxSize().nestedScroll(nestedScrollConnection)) {
        Scaffold(containerColor = MaterialTheme.colorScheme.background) { paddingValues ->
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
                                onSettingsClick = { isSettingsOpen = true }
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
                                networkAvailable = !localMode,
                                onOpenSettings = { isSettingsOpen = true },
                                onOpenNetwork = { selectedScreen = "Network" }
                            )
                        }
                    }
                }
            }
        }

        Column(modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {

            // MINI PLAYER BAR (Local Music)
            AnimatedVisibility(
                visible = showMusicRecentBar && !isScrollingDown.value,
                enter = slideInVertically(initialOffsetY = { it }),
                exit = slideOutVertically(targetOffsetY = { it })
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 8.dp)
                        .shadow(12.dp, RoundedCornerShape(50), spotColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f))
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(50))
                        .clickable { isMusicPlayerOpen = true }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) {
                                    playerViewModel.clearPlayer()
                                    viewModel.toggleAudio()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                progress = { 1f },
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
                                strokeWidth = 3.dp,
                                trackColor = Color.Transparent
                            )
                            CircularProgressIndicator(
                                progress = { audioProgress },
                                modifier = Modifier.fillMaxSize(),
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 3.dp,
                                strokeCap = StrokeCap.Round,
                                trackColor = Color.Transparent
                            )
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surface),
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
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = 0.35f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            id = if (isAudioPlaying) R.drawable.ic_pause else R.drawable.ic_play
                                        ),
                                        contentDescription = "Play/Pause",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = recentMusicTitle,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = currentArtist.ifEmpty { stringResource(R.string.main_default_artist) },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                    .clickable {
                                        playerViewModel.clearPlayer()
                                        viewModel.nextAudio()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_tabler_player_skip_forward),
                                    contentDescription = "Next Track",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                    .clickable { viewModel.toggleFavorite(recentMusicPath) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isFavorite) ImageVector.vectorResource(R.drawable.ic_tabler_heart_filled) else ImageVector.vectorResource(R.drawable.ic_tabler_heart),
                                    contentDescription = "Favorite",
                                    tint = if (isFavorite) Color.Red else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Unified floating pill (KernelSU-style): equal-width tabs, sliding
            // indicator, press scale and horizontal drag scrubbing.
            UnifiedFloatingNavBar(
                items = visibleNavItems,
                selectedLabel = selectedScreen,
                onSelect = { label ->
                    selectedScreen = label
                    viewModel.closeFolder()
                    viewModel.closePlaylist()
                }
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
 * KernelSU-inspired floating pill navigation bar.
 *
 * - One 64dp pill with 4dp inset and equal-width vertical icon + label tabs
 * - Selected indicator is a 56dp pill that springs between tabs
 * - Touch press slightly scales the pill and bumps tab icons
 * - Horizontal drag scrubs the indicator with edge rubber-banding
 */
@Composable
private fun UnifiedFloatingNavBar(
    items: List<NavItem>,
    selectedLabel: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val selectedIndex = items.indexOfFirst { it.label == selectedLabel }.coerceAtLeast(0)
    val pillPosition = remember { Animatable(selectedIndex.toFloat()) }
    var dragValue by remember { mutableStateOf<Float?>(null) }
    var dragStartIndex by remember { mutableStateOf(0) }
    var dragDistancePx by remember { mutableStateOf(0f) }
    var panelOffsetPx by remember { mutableStateOf(0f) }
    var barWidthPx by remember { mutableStateOf(0f) }
    var isPressed by remember { mutableStateOf(false) }

    val pressProgress by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "navPress"
    )
    val tabScale = 1f + 0.18f * pressProgress
    val barScale = 1f + if (barWidthPx > 0f) {
        (with(density) { 16.dp.toPx() } / barWidthPx) * pressProgress
    } else {
        0f
    }
    val indicatorSpring = remember {
        spring<Float>(dampingRatio = 0.78f, stiffness = 380f)
    }

    LaunchedEffect(selectedIndex, items.size) {
        if (dragValue == null) {
            pillPosition.animateTo(
                targetValue = selectedIndex.toFloat(),
                animationSpec = indicatorSpring
            )
        }
    }

    val contentWidthPx = (barWidthPx - with(density) { 8.dp.toPx() }).coerceAtLeast(0f)
    val tabWidthPx = contentWidthPx / items.size
    val tabWidthDp = with(density) { tabWidthPx.toDp() }
    val displayPosition = dragValue ?: pillPosition.value

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 12.dp)
            .height(64.dp)
            .onGloballyPositioned { coordinates ->
                barWidthPx = coordinates.size.width.toFloat()
            }
            .graphicsLayer {
                scaleX = barScale
                scaleY = barScale
            }
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(32.dp),
                ambientColor = Color.Black.copy(alpha = 0.08f),
                spotColor = Color.Black.copy(alpha = 0.18f)
            )
            .clip(RoundedCornerShape(32.dp))
            // Translucent glass base: content behind the bar stays visible
            .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.42f))
            // Subtle glass sheen (brighter at the top edge)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.14f),
                        Color.White.copy(alpha = 0.02f),
                        Color.White.copy(alpha = 0.06f)
                    )
                )
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.38f),
                        Color.White.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.16f)
                    )
                ),
                shape = RoundedCornerShape(32.dp)
            )
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = panelOffsetPx }
        ) {
            // Sliding selected pill + soft blue glow (KernelSU-style halo)
            if (tabWidthPx > 0f) {
                // Glow halo: bleeds slightly past the pill edge like the reference
                Box(
                    modifier = Modifier
                        .width(tabWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = displayPosition * tabWidthPx
                            scaleX = 1.12f
                            scaleY = 1.20f
                        }
                        .drawBehind {
                            val glowCenter = Offset(size.width * 0.28f, size.height * 0.5f)
                            val glowRadius = size.maxDimension * 0.82f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        Color(0xFF3D7EFF).copy(alpha = 0.55f),
                                        Color(0xFF3D7EFF).copy(alpha = 0.22f),
                                        Color.Transparent
                                    ),
                                    center = glowCenter,
                                    radius = glowRadius
                                ),
                                radius = glowRadius,
                                center = glowCenter
                            )
                        }
                )
                Box(
                    modifier = Modifier
                        .width(tabWidthDp)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = displayPosition * tabWidthPx
                            val pressScale = 1f + 0.03f * pressProgress
                            scaleX = pressScale
                            scaleY = pressScale
                        }
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFF3D7EFF).copy(alpha = 0.34f),
                                    Color(0xFF3D7EFF).copy(alpha = 0.06f)
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFF8FB4FF).copy(alpha = 0.45f + 0.15f * pressProgress),
                                    Color(0xFF3D7EFF).copy(alpha = 0.12f)
                                )
                            ),
                            shape = RoundedCornerShape(28.dp)
                        )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .selectableGroup()
                    .pointerInput(Unit) {
                        try {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    isPressed = event.changes.any { it.pressed }
                                }
                            }
                        } finally {
                            isPressed = false
                        }
                    }
                    .pointerInput(items, tabWidthPx) {
                        if (tabWidthPx <= 0f) return@pointerInput
                        val rubberLimitPx = with(density) { 4.dp.toPx() }
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                val pressedIndex = (offset.x / tabWidthPx)
                                    .toInt()
                                    .coerceIn(0, items.lastIndex)
                                dragStartIndex = pressedIndex
                                dragDistancePx = 0f
                                panelOffsetPx = 0f
                                dragValue = pressedIndex.toFloat()
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragDistancePx += dragAmount
                                val rawValue = dragStartIndex + dragDistancePx / tabWidthPx
                                val maxIndex = (items.size - 1).toFloat()
                                dragValue = rawValue.coerceIn(0f, maxIndex)
                                val overshootPx = when {
                                    rawValue < 0f -> rawValue * tabWidthPx
                                    rawValue > maxIndex -> (rawValue - maxIndex) * tabWidthPx
                                    else -> 0f
                                }
                                val resisted = overshootPx /
                                    (1f + kotlin.math.abs(overshootPx) / rubberLimitPx)
                                panelOffsetPx = (resisted * 0.6f).coerceIn(-rubberLimitPx, rubberLimitPx)
                            },
                            onDragEnd = {
                                val target = (dragValue ?: selectedIndex.toFloat())
                                    .roundToInt()
                                    .coerceIn(0, items.lastIndex)
                                panelOffsetPx = 0f
                                scope.launch {
                                    pillPosition.snapTo(target.toFloat())
                                    dragValue = null
                                }
                                if (target != selectedIndex) {
                                    onSelect(items[target].label)
                                }
                            },
                            onDragCancel = {
                                panelOffsetPx = 0f
                                scope.launch {
                                    pillPosition.animateTo(
                                        targetValue = selectedIndex.toFloat(),
                                        animationSpec = indicatorSpring
                                    )
                                    dragValue = null
                                }
                            }
                        )
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEachIndexed { index, item ->
                    val selected = index == selectedIndex
                    val tint by animateColorAsState(
                        targetValue = if (selected) {
                            // Soft blue-white reads clearly on the blue glow
                            Color(0xFFE8F1FF)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                        },
                        animationSpec = tween(220),
                        label = "navTint"
                    )
                    val iconRes = when (item.label) {
                        "Videos" -> R.drawable.ic_video_library
                        "Music" -> R.drawable.ic_music_ring
                        "Network" -> R.drawable.ic_tabler_server
                        "Online" -> R.drawable.ic_tabler_search
                        "Tools" -> R.drawable.ic_tabler_tool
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

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(28.dp))
                            .semantics {
                                role = Role.Tab
                                this.selected = selected
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelect(item.label) }
                            )
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(id = iconRes),
                            contentDescription = label,
                            tint = tint,
                            modifier = Modifier
                                .size(22.dp)
                                .graphicsLayer {
                                    scaleX = tabScale
                                    scaleY = tabScale
                                }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = label,
                            color = tint,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
