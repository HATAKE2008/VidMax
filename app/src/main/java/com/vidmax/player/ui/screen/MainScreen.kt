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
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
 * KernelSU / Miuix-style floating glass navigation pill.
 *
 * - Translucent glass capsule (64dp, 4dp inset) with sheen, rim light and shadow
 * - Equal-width vertical icon + label destinations (25dp icons, 11sp labels)
 * - Selected indicator is a tinted glass pill that overhangs its slot by 5dp
 * - Pressing previews the hovered destination; dragging scrubs the indicator
 * - Independent leading/trailing springs stretch the pill while it travels,
 *   and it squeezes at the capsule edges
 * - Pressing scales the indicator down (0.9) and intensifies its glow; the
 *   pressed destination dims to 60% like Miuix's glass navigation bar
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
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val primary = colors.primary
    val pillShape = RoundedCornerShape(32.dp)
    val indicatorShape = RoundedCornerShape(28.dp)

    val contentStartPx = with(density) { 8.dp.toPx() }
    val contentInsetPx = contentStartPx
    val overhangPx = with(density) { 5.dp.toPx() }
    val indicatorInsetVerticalPx = with(density) { 4.dp.toPx() }

    var barWidthPx by remember { mutableFloatStateOf(0f) }
    var pressedIndex by remember { mutableIntStateOf(-1) }
    var dragging by remember { mutableStateOf(false) }

    val leftAnim = remember { Animatable(0f) }
    val rightAnim = remember { Animatable(0f) }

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

    fun slotWidthPx(): Float {
        val usable = barWidthPx - contentStartPx - contentInsetPx
        return if (usable <= 0f) 0f else usable / items.size
    }

    fun targetLeftPx(index: Int): Float = contentStartPx - overhangPx + index * slotWidthPx()

    fun targetRightPx(index: Int): Float = contentStartPx + overhangPx + (index + 1) * slotWidthPx()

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
    LaunchedEffect(selectedIndex, items, barWidthPx, dragging) {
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
            .padding(horizontal = 16.dp)
            .padding(bottom = 12.dp)
            .height(64.dp)
            .onGloballyPositioned { coordinates ->
                barWidthPx = coordinates.size.width.toFloat()
            }
            .shadow(
                elevation = 14.dp,
                shape = pillShape,
                ambientColor = Color.Black.copy(alpha = if (isDark) 0.30f else 0.10f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.45f else 0.22f)
            )
            .clip(pillShape)
            // Translucent glass body
            .background(
                colors.surfaceContainer.copy(alpha = if (isDark) 0.90f else 0.94f)
            )
            // Glass sheen: light catches the top edge, then settles toward the bottom
            .background(
                Brush.verticalGradient(
                    colors = if (isDark) listOf(
                        Color.White.copy(alpha = 0.11f),
                        Color.White.copy(alpha = 0.015f),
                        Color.White.copy(alpha = 0.06f)
                    ) else listOf(
                        Color.White.copy(alpha = 0.60f),
                        Color.White.copy(alpha = 0.12f),
                        Color.White.copy(alpha = 0.34f)
                    )
                )
            )
            // Rim light
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = if (isDark) listOf(
                        Color.White.copy(alpha = 0.40f),
                        Color.White.copy(alpha = 0.10f),
                        Color.White.copy(alpha = 0.18f)
                    ) else listOf(
                        Color.White.copy(alpha = 0.95f),
                        colors.onSurface.copy(alpha = 0.10f),
                        Color.White.copy(alpha = 0.55f)
                    )
                ),
                shape = pillShape
            )
    ) {
        // Tinted glass indicator: overhangs its slot and squeezes at the bar edges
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
                                placeable.placeRelative(0, 0)
                            }
                        } else {
                            val placeable = measurable.measure(Constraints.fixed(width, height))
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.placeRelative(
                                    bounds.first.roundToInt(),
                                    ((constraints.maxHeight - height) / 2f).roundToInt()
                                )
                            }
                        }
                    }
                    .graphicsLayer {
                        val s = 1f - 0.10f * pressProgress
                        scaleX = s
                        scaleY = s
                    }
                    .clip(indicatorShape)
                    .drawBehind {
                        // Neutral glass tint so the pill reads on any wallpaper
                        drawRect(
                            color = if (isDark) {
                                Color.White.copy(alpha = 0.09f + 0.05f * pressProgress)
                            } else {
                                Color.Black.copy(alpha = 0.06f + 0.05f * pressProgress)
                            }
                        )
                        // Soft theme-tinted glow pooling toward the bottom-left
                        val glowCenter = Offset(size.width * 0.22f, size.height * 0.78f)
                        val glowRadius = size.width.coerceAtLeast(size.height) * 1.05f
                        val glowStrength = if (isDark) {
                            0.50f + 0.18f * pressProgress
                        } else {
                            0.22f + 0.10f * pressProgress
                        }
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    primary.copy(alpha = glowStrength),
                                    primary.copy(alpha = glowStrength * 0.35f),
                                    primary.copy(alpha = 0f)
                                ),
                                center = glowCenter,
                                radius = glowRadius
                            )
                        )
                        // Top glass sheen
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isDark) 0.14f else 0.35f),
                                    Color.Transparent
                                ),
                                startY = 0f,
                                endY = size.height * 0.58f
                            )
                        )
                    }
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = if (isDark) listOf(
                                Color.White.copy(alpha = 0.42f),
                                primary.copy(alpha = 0.32f + 0.15f * pressProgress),
                                Color.White.copy(alpha = 0.10f)
                            ) else listOf(
                                Color.White.copy(alpha = 0.90f),
                                primary.copy(alpha = 0.35f),
                                Color.Black.copy(alpha = 0.05f)
                            )
                        ),
                        shape = indicatorShape
                    )
            )
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .selectableGroup()
                .pointerInput(items, barWidthPx) {
                    if (items.isEmpty()) return@pointerInput
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val slot = slotWidthPx()
                        if (slot <= 0f) return@awaitEachGesture

                        fun indexAt(x: Float): Int =
                            ((x - contentStartPx) / slot).toInt().coerceIn(0, items.lastIndex)

                        val startX = down.position.x.coerceIn(0f, barWidthPx)
                        var currentIndex = indexAt(startX)
                        var dragStarted = false
                        var grabOffset = Float.NaN
                        var released = false

                        pressedIndex = currentIndex
                        animateIndicatorTo(
                            targetLeftPx(currentIndex),
                            targetRightPx(currentIndex)
                        )
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.isConsumed) break
                                if (!change.pressed) {
                                    val releaseX = change.position.x.coerceIn(0f, barWidthPx)
                                    val releaseIndex = indexAt(releaseX)
                                    change.consume()
                                    pressedIndex = -1
                                    dragging = false
                                    released = true
                                    if (releaseIndex != latestSelectedIndex) {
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
                                if (!dragStarted && kotlin.math.abs(x - down.position.x) < touchSlop) {
                                    // Within touch slop: preview the slot under the finger.
                                    val hovered = indexAt(x.coerceIn(0f, barWidthPx))
                                    if (hovered != currentIndex) {
                                        currentIndex = hovered
                                        pressedIndex = hovered
                                        animateIndicatorTo(
                                            targetLeftPx(hovered),
                                            targetRightPx(hovered)
                                        )
                                    }
                                    continue
                                }
                                if (!dragStarted) {
                                    dragStarted = true
                                    dragging = true
                                    grabOffset = down.position.x - targetLeftPx(currentIndex)
                                }
                                val slotNow = slotWidthPx()
                                val chipWidth = slotNow + overhangPx * 2f
                                val maxLeft = (barWidthPx - chipWidth).coerceAtLeast(0f)
                                val chipLeft = (x - grabOffset).coerceIn(0f, maxLeft)
                                val chipEnd = chipLeft + chipWidth
                                val nextIndex = indexAt(x.coerceIn(0f, barWidthPx))
                                val changedItem = nextIndex != currentIndex
                                val trail = if (changedItem) {
                                    0f
                                } else {
                                    (kotlin.math.abs(deltaX) * 4f).coerceAtMost(60f)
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
                                }
                                change.consume()
                            }
                        } finally {
                            if (!released) {
                                pressedIndex = -1
                                dragging = false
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
                    targetValue = if (isPressed) 0.6f else 1f,
                    animationSpec = tween(150),
                    label = "navTabAlpha"
                )
                val tint by animateColorAsState(
                    targetValue = if (selected) {
                        colors.onSurface
                    } else {
                        colors.onSurface.copy(alpha = if (isDark) 0.92f else 0.82f)
                    },
                    animationSpec = tween(150),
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
                            modifier = Modifier.size(25.dp)
                        )
                        Text(
                            text = label,
                            color = tint,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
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
