@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
)
package com.vidmax.player.ui.screen

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.styropyr0.prismal.PrismalGlassSurface
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle
import com.vidmax.player.R
import com.vidmax.player.data.model.ArtistItem
import com.vidmax.player.data.model.CuratedMix
import com.vidmax.player.data.model.EditorialPick
import com.vidmax.player.data.model.OnlineDownloadStatus
import com.vidmax.player.data.model.OnlineSearchFilter
import com.vidmax.player.data.model.RemotePlaylistCard
import com.vidmax.player.data.model.SongItem
import com.vidmax.player.ui.components.ArtworkBlurredCardBackdrop
import com.vidmax.player.ui.components.ArtworkBlurredHeroHeaderBackdrop
import com.vidmax.player.ui.components.ArtworkImage
import com.vidmax.player.ui.components.rememberArtworkVisualTheme
import com.vidmax.player.ui.components.CategorySkeletonRow
import com.vidmax.player.ui.components.GlassActionGroupPill
import com.vidmax.player.ui.components.GlassBackdropState
import com.vidmax.player.ui.components.GlassCircleButton
import com.vidmax.player.ui.components.GlassPillChip
import com.vidmax.player.ui.components.GlassTopScrim
import com.vidmax.player.ui.components.glassBackdropSource
import com.vidmax.player.ui.components.rememberGlassBackdrop
import com.vidmax.player.ui.components.shimmer
import com.vidmax.player.viewmodel.LibraryViewModel
import com.vidmax.player.viewmodel.MusicHomeUiState
import com.vidmax.player.viewmodel.MusicHomeViewModel
import com.vidmax.player.viewmodel.MusicPlayerViewModel
import com.vidmax.player.viewmodel.MusicSearchViewModel
import com.vidmax.player.viewmodel.SearchUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

// -----------------------------------------------------------------------------
// Collection / Mood / Artist State Models
// -----------------------------------------------------------------------------

data class MoodTileSpec(
    val title: String,
    val subtitle: String,
    val query: String,
    val gradient: List<Color>,
    val iconRes: Int,
)

data class CollectionDetailState(
    val title: String,
    val subtitle: String,
    val badge: String = "PLAYLIST",
    val coverUrl: String? = null,
    val mosaicSongs: List<SongItem> = emptyList(),
    val songs: List<SongItem> = emptyList(),
    val accentColors: List<Color> = EditorialPalettes.first(),
    val isLoading: Boolean = false,
)

data class ArtistDetailState(
    val artist: ArtistItem,
    val songs: List<SongItem> = emptyList(),
    val isLoading: Boolean = false,
)

private val EditorialPalettes: List<List<Color>> = listOf(
    listOf(Color(0xFF8B1E3F), Color(0xFF3E1929)),
    listOf(Color(0xFF1B4D3E), Color(0xFF0E2A22)),
    listOf(Color(0xFF1F3B73), Color(0xFF102042)),
    listOf(Color(0xFF6B3FA0), Color(0xFF2B1B47)),
    listOf(Color(0xFF8F3D0E), Color(0xFF3B1A08)),
    listOf(Color(0xFF0F5C6E), Color(0xFF0A2E38)),
)

private fun paletteForSeed(seed: Int): List<Color> =
    EditorialPalettes[abs(seed) % EditorialPalettes.size]

private fun formatDuration(durationSec: Long): String {
    if (durationSec <= 0L) return ""
    val mins = durationSec / 60L
    val secs = durationSec % 60L
    return String.format(Locale.US, "%d:%02d", mins, secs)
}

private fun formatAudienceCount(count: Long, fallback: String): String {
    return when {
        count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
        count >= 1_000L -> String.format(Locale.US, "%.0fK", count / 1_000.0)
        count > 0L -> count.toString()
        else -> fallback
    }
}

@Composable
private fun rememberMoodTileSpecs(): List<MoodTileSpec> = listOf(
    MoodTileSpec(
        title = stringResource(R.string.oms_mood_chill_title),
        subtitle = stringResource(R.string.oms_mood_chill_subtitle),
        query = "chill lofi acoustic songs",
        gradient = listOf(Color(0xFF1D6F8A), Color(0xFF0F3545)),
        iconRes = R.drawable.ic_tabler_moon,
    ),
    MoodTileSpec(
        title = stringResource(R.string.oms_mood_energize_title),
        subtitle = stringResource(R.string.oms_mood_energize_subtitle),
        query = "energizing workout hits",
        gradient = listOf(Color(0xFFD94E1F), Color(0xFF6B1E0D)),
        iconRes = R.drawable.ic_tabler_rocket,
    ),
    MoodTileSpec(
        title = stringResource(R.string.oms_mood_romance_title),
        subtitle = stringResource(R.string.oms_mood_romance_subtitle),
        query = "romantic love songs",
        gradient = listOf(Color(0xFFB52B5B), Color(0xFF4F1329)),
        iconRes = R.drawable.ic_tabler_heart_filled,
    ),
    MoodTileSpec(
        title = stringResource(R.string.oms_mood_focus_title),
        subtitle = stringResource(R.string.oms_mood_focus_subtitle),
        query = "focus study instrumental music",
        gradient = listOf(Color(0xFF2B6F50), Color(0xFF133325)),
        iconRes = R.drawable.ic_tabler_headphones,
    ),
    MoodTileSpec(
        title = stringResource(R.string.oms_mood_party_title),
        subtitle = stringResource(R.string.oms_mood_party_subtitle),
        query = "party dance hits",
        gradient = listOf(Color(0xFF7B3FA8), Color(0xFF34184D)),
        iconRes = R.drawable.ic_tabler_sparkles,
    ),
    MoodTileSpec(
        title = stringResource(R.string.oms_mood_feelgood_title),
        subtitle = stringResource(R.string.oms_mood_feelgood_subtitle),
        query = "feel good happy songs",
        gradient = listOf(Color(0xFFC27A14), Color(0xFF5A3706)),
        iconRes = R.drawable.ic_tabler_music,
    ),
    MoodTileSpec(
        title = stringResource(R.string.oms_mood_commute_title),
        subtitle = stringResource(R.string.oms_mood_commute_subtitle),
        query = "road trip drive songs",
        gradient = listOf(Color(0xFF28559A), Color(0xFF12274A)),
        iconRes = R.drawable.ic_tabler_broadcast,
    ),
    MoodTileSpec(
        title = stringResource(R.string.oms_mood_gaming_title),
        subtitle = stringResource(R.string.oms_mood_gaming_subtitle),
        query = "gaming electronic bass music",
        gradient = listOf(Color(0xFF0E7490), Color(0xFF164E63)),
        iconRes = R.drawable.ic_tabler_chart_bar,
    ),
)

private data class FocusChip(val key: String?, val label: String, val query: String?)

@Composable
private fun rememberFocusChips(): List<FocusChip> = listOf(
    FocusChip(null, stringResource(R.string.comp_chips_for_you), null),
    FocusChip("energize", stringResource(R.string.oms_mood_energize_title), "energizing workout hits"),
    FocusChip("chill", stringResource(R.string.oms_mood_chill_title), "chill lofi acoustic songs"),
    FocusChip("romance", stringResource(R.string.oms_mood_romance_title), "romantic love songs"),
    FocusChip("focus", stringResource(R.string.oms_mood_focus_title), "focus study instrumental music"),
    FocusChip("party", stringResource(R.string.oms_mood_party_title), "party dance hits"),
    FocusChip("bangla", stringResource(R.string.oms_chip_bangla), "trending bangla songs"),
    FocusChip("bollywood", stringResource(R.string.oms_chip_bollywood), "bollywood hits"),
    FocusChip("charts", stringResource(R.string.oms_chip_top_charts), null),
)

// -----------------------------------------------------------------------------
// Main Screen Entry Point (exact signature preserved for MainScreen.kt)
// -----------------------------------------------------------------------------

@Composable
fun OnlineMusicScreen(
    homeViewModel: MusicHomeViewModel,
    searchViewModel: MusicSearchViewModel,
    playerViewModel: MusicPlayerViewModel,
    onOpenFullPlayer: () -> Unit,
    onSettingsClick: () -> Unit,
    libraryViewModel: LibraryViewModel? = null,
    onAudioSaved: (() -> Unit)? = null,
) {
    val searchState by searchViewModel.uiState.collectAsState()
    val homeState by homeViewModel.uiState.collectAsState()
    val playerState by playerViewModel.uiState.collectAsState()
    val focusManager = LocalFocusManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val listState = rememberLazyListState()

    var isSearchOpen by remember { mutableStateOf(false) }
    val searchFocusRequester = remember { FocusRequester() }
    var selectedChipKey by rememberSaveable { mutableStateOf<String?>(null) }

    var collectionState by remember { mutableStateOf<CollectionDetailState?>(null) }
    var artistState by remember { mutableStateOf<ArtistDetailState?>(null) }
    var actionSheetSong by remember { mutableStateOf<SongItem?>(null) }
    var showProfileSheet by remember { mutableStateOf(false) }

    val isSearchMode = isSearchOpen || searchState.query.isNotBlank()
    val moodSpecs = rememberMoodTileSpecs()
    val focusChips = rememberFocusChips()

    LaunchedEffect(isSearchOpen) {
        if (isSearchOpen) {
            delay(200)
            runCatching { searchFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(playerState.error) {
        playerState.error?.let { msg ->
            snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
        }
    }

    BackHandler(enabled = collectionState != null || artistState != null || selectedChipKey != null || isSearchMode) {
        when {
            collectionState != null -> collectionState = null
            artistState != null -> artistState = null
            selectedChipKey != null -> selectedChipKey = null
            else -> {
                isSearchOpen = false
                searchViewModel.clearSearch()
                focusManager.clearFocus()
            }
        }
    }

    val handlePlaySong: (SongItem) -> Unit = { song ->
        libraryViewModel?.pauseAudio()
        playerViewModel.playSong(song)
        focusManager.clearFocus()
    }

    val handleStartRadio: (SongItem) -> Unit = { song ->
        libraryViewModel?.pauseAudio()
        playerViewModel.startSongRadio(song)
        focusManager.clearFocus()
        scope.launch {
            snackbarHostState.showSnackbar(
                context.getString(R.string.oms_toast_radio_started, song.title),
                duration = SnackbarDuration.Short,
            )
        }
    }

    val handlePlayQueue: (List<SongItem>, Int) -> Unit = { songs, startIndex ->
        if (songs.isNotEmpty()) {
            libraryViewModel?.pauseAudio()
            playerViewModel.playQueue(songs, startIndex)
            focusManager.clearFocus()
        }
    }

    val handleSmartShuffle: () -> Unit = {
        val pool = (homeState.jumpBackIn + homeState.quickPicks + homeState.trendingSongs + homeState.appleChartSongs + homeState.favorites)
            .distinctBy { it.videoId }
            .shuffled()
        if (pool.isNotEmpty()) {
            handlePlayQueue(pool, 0)
        }
    }

    val openMoodCollection: (MoodTileSpec) -> Unit = { spec ->
        collectionState = CollectionDetailState(
            title = spec.title,
            subtitle = spec.subtitle,
            badge = "MOOD",
            accentColors = spec.gradient,
            isLoading = true,
        )
        homeViewModel.fetchCollectionSongs(
            browseId = null,
            query = spec.query,
            seedSongs = emptyList(),
        ) { songs ->
            if (songs.isEmpty()) {
                collectionState = null
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.oms_snackbar_playlist_empty)) }
            } else {
                collectionState = CollectionDetailState(
                    title = spec.title,
                    subtitle = spec.subtitle,
                    badge = "MOOD",
                    coverUrl = songs.firstOrNull()?.thumbnailUrl,
                    mosaicSongs = songs.take(4),
                    songs = songs,
                    accentColors = spec.gradient,
                )
            }
        }
    }

    val openRemotePlaylist: (RemotePlaylistCard) -> Unit = { card ->
        val accent = paletteForSeed(card.id.hashCode())
        collectionState = CollectionDetailState(
            title = card.title,
            subtitle = card.subtitle.ifBlank { "Curated playlist" },
            badge = card.badge ?: "PLAYLIST",
            coverUrl = card.thumbnailUrl.takeIf { it.isNotBlank() },
            mosaicSongs = card.seedSongs.take(4),
            accentColors = accent,
            isLoading = card.seedSongs.isEmpty(),
            songs = card.seedSongs,
        )
        if (card.seedSongs.isEmpty()) {
            homeViewModel.fetchCollectionSongs(
                browseId = card.browseId,
                query = card.query ?: card.title,
                seedSongs = emptyList(),
            ) { songs ->
                if (songs.isEmpty()) {
                    collectionState = null
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.oms_snackbar_playlist_empty)) }
                } else {
                    collectionState = CollectionDetailState(
                        title = card.title,
                        subtitle = card.subtitle.ifBlank { "Curated playlist" },
                        badge = card.badge ?: "PLAYLIST",
                        coverUrl = card.thumbnailUrl.ifBlank { songs.firstOrNull()?.thumbnailUrl },
                        mosaicSongs = songs.take(4),
                        songs = songs,
                        accentColors = accent,
                    )
                }
            }
        }
    }

    val openCuratedMix: (CuratedMix) -> Unit = { mix ->
        collectionState = CollectionDetailState(
            title = mix.title,
            subtitle = mix.artistsLine,
            badge = mix.badge,
            mosaicSongs = mix.songs.take(4),
            songs = mix.songs,
            accentColors = paletteForSeed(mix.accentIndex),
        )
    }

    val openArtistDetail: (ArtistItem) -> Unit = { artist ->
        artistState = ArtistDetailState(artist = artist, isLoading = true)
        homeViewModel.fetchArtistSongs(artist.channelId) { songs ->
            if (songs.isEmpty()) {
                artistState = null
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.oms_empty_songs)) }
            } else {
                artistState = ArtistDetailState(artist = artist, songs = songs)
            }
        }
    }

    val handleFocusChipClick: (FocusChip) -> Unit = { chip ->
        if (chip.key == null || selectedChipKey == chip.key) {
            selectedChipKey = null
        } else if (chip.key == "charts") {
            selectedChipKey = chip.key
            val chartTracks = (homeState.appleChartSongs + homeState.trendingSongs).distinctBy { it.videoId }
            if (chartTracks.isNotEmpty()) {
                scope.launch { listState.animateScrollToItem(0) }
            }
        } else if (chip.query != null) {
            selectedChipKey = null
            openMoodCollection(
                MoodTileSpec(
                    title = chip.label,
                    subtitle = context.getString(R.string.oms_listen_now_eyebrow),
                    query = chip.query,
                    gradient = paletteForSeed(chip.key.hashCode()),
                    iconRes = R.drawable.ic_tabler_sparkles,
                )
            )
        }
    }

    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val onlineBackdrop = rememberGlassBackdrop(backgroundColor = colors.background)
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val topHeaderHeight = if (headerHeightPx > 0) {
        with(density) { headerHeightPx.toDp() }
    } else {
        statusBarTop + 124.dp
    }
    val bottomScrollPadding = if (playerState.currentSong != null) 184.dp else 112.dp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        // Scrollable backdrop source layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassBackdropSource(onlineBackdrop),
        ) {
            Crossfade(
                targetState = isSearchMode,
                animationSpec = tween(240, easing = FastOutSlowInEasing),
                label = "onlineSearchCrossfade",
            ) { showSearch ->
                if (showSearch) {
                    OnlineSearchContent(
                        searchState = searchState,
                        moodSpecs = moodSpecs,
                        activeVideoId = playerState.currentSong?.videoId,
                        topContentPadding = topHeaderHeight + 4.dp,
                        bottomContentPadding = bottomScrollPadding,
                        onSuggestionClick = { searchViewModel.applySuggestion(it) },
                        onSuggestionFill = { searchViewModel.fillQuery(it) },
                        onRecentClick = { searchViewModel.applySuggestion(it) },
                        onRecentRemove = { searchViewModel.removeRecentSearch(it) },
                        onClearRecents = { searchViewModel.clearRecentSearches() },
                        onSongClick = handlePlaySong,
                        onSongMore = { actionSheetSong = it },
                        onStartRadio = handleStartRadio,
                        onArtistClick = openArtistDetail,
                        onPlaylistClick = openRemotePlaylist,
                        onMoodClick = openMoodCollection,
                    )
                } else {
                    ListenNowContent(
                        homeState = homeState,
                        listState = listState,
                        chartsOnly = selectedChipKey == "charts",
                        moodSpecs = moodSpecs,
                        activeVideoId = playerState.currentSong?.videoId,
                        topContentPadding = topHeaderHeight + 6.dp,
                        indicatorTopPadding = topHeaderHeight,
                        bottomContentPadding = bottomScrollPadding,
                        onSongClick = handlePlaySong,
                        onSongMore = { actionSheetSong = it },
                        onPlayQueue = handlePlayQueue,
                        onStartRadio = handleStartRadio,
                        onMixClick = openCuratedMix,
                        onPlaylistClick = openRemotePlaylist,
                        onArtistClick = openArtistDetail,
                        onMoodClick = openMoodCollection,
                        onRefresh = { homeViewModel.loadHomeScreenData(forceRefresh = true) },
                    )
                }
            }
        }

        // Transparent floating header overlay (keep .onSizeChanged BEFORE .statusBarsPadding())
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .zIndex(2f),
        ) {
            GlassTopScrim(
                modifier = Modifier.matchParentSize(),
                backgroundColor = colors.background,
                backdrop = onlineBackdrop,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { if (it.height > 0) headerHeightPx = it.height }
                    .statusBarsPadding(),
            ) {
                Crossfade(
                    targetState = isSearchMode,
                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                    label = "headerToggle",
                ) { showSearchBar ->
                    if (showSearchBar) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            OnlineSearchHeaderBar(
                                backdrop = onlineBackdrop,
                                query = searchState.query,
                                onQueryChange = { searchViewModel.onQueryChange(it) },
                                onSubmit = {
                                    searchViewModel.submitSearch()
                                    focusManager.clearFocus()
                                },
                                onClear = { searchViewModel.clearSearch() },
                                onBack = {
                                    isSearchOpen = false
                                    searchViewModel.clearSearch()
                                    focusManager.clearFocus()
                                },
                                focusRequester = searchFocusRequester,
                            )
                            if (searchState.query.isNotBlank()) {
                                SearchFilterChipsRow(
                                    backdrop = onlineBackdrop,
                                    selectedFilter = searchState.selectedFilter,
                                    onFilterSelect = { searchViewModel.onFilterChange(it) },
                                )
                            }
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ListenNowHeader(
                                backdrop = onlineBackdrop,
                                onSearchClick = { isSearchOpen = true },
                                onShuffleClick = handleSmartShuffle,
                                onProfileClick = { showProfileSheet = true },
                                onSettingsClick = onSettingsClick,
                            )
                            FocusMoodChipsRow(
                                backdrop = onlineBackdrop,
                                chips = focusChips,
                                selectedKey = selectedChipKey,
                                onChipClick = handleFocusChipClick,
                            )
                        }
                    }
                }
            }
        }

        // Collection / Mix / Chart / Mood Detail Overlay
        AnimatedVisibility(
            visible = collectionState != null,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(200)),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(5f),
        ) {
            collectionState?.let { state ->
                CollectionDetailScreen(
                    state = state,
                    activeVideoId = playerState.currentSong?.videoId,
                    bottomContentPadding = bottomScrollPadding,
                    onBack = { collectionState = null },
                    onPlayAll = { handlePlayQueue(state.songs, 0) },
                    onShuffleAll = {
                        if (state.songs.isNotEmpty()) handlePlayQueue(state.songs.shuffled(), 0)
                    },
                    onStartRadio = { state.songs.firstOrNull()?.let { handleStartRadio(it) } },
                    onSongClick = { idx -> handlePlayQueue(state.songs, idx) },
                    onSongMore = { actionSheetSong = it },
                )
            }
        }

        // Artist Detail Overlay
        AnimatedVisibility(
            visible = artistState != null,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(200)),
            modifier = Modifier
                .fillMaxSize()
                .zIndex(6f),
        ) {
            artistState?.let { state ->
                ArtistDetailScreen(
                    state = state,
                    activeVideoId = playerState.currentSong?.videoId,
                    bottomContentPadding = bottomScrollPadding,
                    onBack = { artistState = null },
                    onPlayAll = { handlePlayQueue(state.songs, 0) },
                    onShuffleAll = {
                        if (state.songs.isNotEmpty()) handlePlayQueue(state.songs.shuffled(), 0)
                    },
                    onStartRadio = { state.songs.firstOrNull()?.let { handleStartRadio(it) } },
                    onSongClick = { idx -> handlePlayQueue(state.songs, idx) },
                    onSongMore = { actionSheetSong = it },
                )
            }
        }

        // Floating Mini Player (visible above detail screens too)
        AnimatedVisibility(
            visible = playerState.currentSong != null,
            enter = fadeIn(tween(260)),
            exit = fadeOut(tween(200)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 90.dp, start = 16.dp, end = 16.dp)
                .zIndex(7f),
        ) {
            playerState.currentSong?.let { song ->
                val safeDuration = if (playerState.duration > 0) playerState.duration else 1L
                val progress = (playerState.position.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                OnlineMiniPlayer(
                    song = song,
                    isPlaying = playerState.isPlaying,
                    isLoading = playerState.isLoadingStream,
                    progress = progress,
                    isFavorite = playerState.isFavorite,
                    backdrop = onlineBackdrop,
                    onPlayPauseClick = { playerViewModel.togglePlayPause() },
                    onNextClick = { playerViewModel.playNextOnlineSong() },
                    onToggleFavorite = { playerViewModel.toggleFavorite() },
                    onClick = onOpenFullPlayer,
                )
            }
        }

        // Floating Download Progress Banner
        AnimatedVisibility(
            visible = playerState.downloadStatus == OnlineDownloadStatus.DOWNLOADING && playerState.downloadingSong != null,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    bottom = if (playerState.currentSong != null) 168.dp else 94.dp,
                    start = 16.dp,
                    end = 16.dp,
                )
                .zIndex(7.5f),
        ) {
            playerState.downloadingSong?.let { dlSong ->
                val pct = (playerState.downloadProgress * 100f).toInt().coerceIn(0, 100)
                val statusLabel = if (playerState.downloadProgress >= 0.92f) {
                    stringResource(R.string.omp_embedding_cover)
                } else {
                    stringResource(R.string.omp_downloading_pct, pct)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(8.dp, RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .background(colors.surfaceContainerHigh)
                        .border(0.7.dp, colors.outlineVariant.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ArtworkImage(
                        videoId = dlSong.videoId,
                        fallbackUrl = dlSong.thumbnailUrl,
                        contentDescription = dlSong.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(colors.surfaceVariant),
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = dlSong.title,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "$pct%",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.primary,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(colors.primary.copy(alpha = 0.2f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(playerState.downloadProgress.coerceIn(0.03f, 1f))
                                    .clip(CircleShape)
                                    .background(colors.primary),
                            )
                        }
                        Text(
                            text = statusLabel,
                            fontSize = 11.sp,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    bottom = when {
                        playerState.downloadStatus == OnlineDownloadStatus.DOWNLOADING && playerState.currentSong != null -> 244.dp
                        playerState.currentSong != null || playerState.downloadStatus == OnlineDownloadStatus.DOWNLOADING -> 168.dp
                        else -> 102.dp
                    },
                    start = 16.dp,
                    end = 16.dp,
                )
                .zIndex(8f),
        )

        // Working Song Quick Actions Bottom Sheet
        actionSheetSong?.let { song ->
            val isFav = homeState.favorites.any { it.videoId == song.videoId } ||
                (playerState.currentSong?.videoId == song.videoId && playerState.isFavorite)
            val isDownloaded = song.videoId in playerState.downloadedVideoIds
            val isDownloadingThis = playerState.downloadStatus == OnlineDownloadStatus.DOWNLOADING &&
                playerState.downloadingSong?.videoId == song.videoId
            SongQuickActionsSheet(
                song = song,
                isFavorite = isFav,
                isDownloaded = isDownloaded,
                isDownloading = isDownloadingThis,
                downloadProgress = playerState.downloadProgress,
                onDismiss = { actionSheetSong = null },
                onPlayNext = {
                    actionSheetSong = null
                    libraryViewModel?.pauseAudio()
                    playerViewModel.playNext(song)
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.oms_toast_playing_next, song.title),
                            duration = SnackbarDuration.Short,
                        )
                    }
                },
                onAddToQueue = {
                    actionSheetSong = null
                    libraryViewModel?.pauseAudio()
                    playerViewModel.addToQueue(song)
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.oms_toast_added_to_queue),
                            duration = SnackbarDuration.Short,
                        )
                    }
                },
                onStartRadio = {
                    actionSheetSong = null
                    handleStartRadio(song)
                },
                onDownload = {
                    actionSheetSong = null
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.getString(R.string.omp_download_started),
                            duration = SnackbarDuration.Short,
                        )
                    }
                    playerViewModel.downloadSong(song) { res ->
                        res.onSuccess { savedPath ->
                            onAudioSaved?.invoke()
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    context.getString(R.string.omp_download_saved, savedPath),
                                    duration = SnackbarDuration.Long,
                                )
                            }
                        }.onFailure { err ->
                            scope.launch {
                                snackbarHostState.showSnackbar(
                                    err.localizedMessage ?: context.getString(R.string.omp_download_failed),
                                    duration = SnackbarDuration.Short,
                                )
                            }
                        }
                    }
                },
                onToggleFavorite = {
                    actionSheetSong = null
                    homeViewModel.toggleSongFavorite(song) {
                        if (playerState.currentSong?.videoId == song.videoId) {
                            playerViewModel.toggleFavorite()
                        }
                    }
                },
                onHideArtist = {
                    actionSheetSong = null
                    homeViewModel.hideArtist(song.artist)
                    scope.launch {
                        val res = snackbarHostState.showSnackbar(
                            message = context.getString(R.string.oms_toast_artist_hidden, song.artist),
                            actionLabel = context.getString(R.string.oms_action_undo),
                            duration = SnackbarDuration.Short,
                        )
                        if (res == SnackbarResult.ActionPerformed) {
                            homeViewModel.unhideArtist(song.artist)
                        }
                    }
                },
                onShare = {
                    actionSheetSong = null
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
                },
            )
        }

        if (showProfileSheet) {
            TasteProfileSheet(
                favoriteCount = homeState.favorites.size,
                recentlyPlayedCount = homeState.recentlyPlayed.size,
                topArtists = homeState.topTasteArtists,
                hiddenArtists = homeState.hiddenArtists,
                onUnhideArtist = { homeViewModel.unhideArtist(it) },
                onClearHistory = {
                    showProfileSheet = false
                    homeViewModel.clearListeningHistory()
                },
                onDismiss = { showProfileSheet = false },
            )
        }
    }
}

// -----------------------------------------------------------------------------
// Floating Header & Filter Pills
// -----------------------------------------------------------------------------

@Composable
private fun ListenNowHeader(
    backdrop: GlassBackdropState,
    onSearchClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val iconTint = if (isDark) Color.White else colors.onSurface
    val greeting = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> stringResource(R.string.oms_greeting_morning)
        in 12..16 -> stringResource(R.string.oms_greeting_afternoon)
        in 17..20 -> stringResource(R.string.oms_greeting_evening)
        else -> stringResource(R.string.oms_greeting_night)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.oms_listen_now_eyebrow),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                color = colors.primary,
                maxLines = 1,
            )
            Text(
                text = greeting,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.5).sp,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        GlassActionGroupPill(backdrop = backdrop, height = 40.dp) {
            IconButton(onClick = onSearchClick, modifier = Modifier.size(34.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_tabler_search),
                    contentDescription = stringResource(R.string.oms_search_hint),
                    tint = iconTint,
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(onClick = onShuffleClick, modifier = Modifier.size(34.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_tabler_arrows_shuffle),
                    contentDescription = stringResource(R.string.oms_action_shuffle),
                    tint = iconTint,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(onClick = onProfileClick, modifier = Modifier.size(34.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_tabler_user_circle),
                    contentDescription = stringResource(R.string.oms_profile_you),
                    tint = iconTint,
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(onClick = onSettingsClick, modifier = Modifier.size(34.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_tabler_settings),
                    contentDescription = "Settings",
                    tint = iconTint,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
private fun FocusMoodChipsRow(
    backdrop: GlassBackdropState,
    chips: List<FocusChip>,
    selectedKey: String?,
    onChipClick: (FocusChip) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f

    LazyRow(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(chips, key = { it.key ?: "for_you" }) { chip ->
            val selected = selectedKey == chip.key
            val labelColor = if (selected) {
                if (isDark) Color.Black else colors.background
            } else {
                if (isDark) Color.White.copy(alpha = 0.92f) else colors.onSurface
            }
            GlassPillChip(
                backdrop = backdrop,
                selected = selected,
                onClick = { onChipClick(chip) },
                height = 33.dp,
            ) {
                Text(
                    text = chip.label,
                    fontSize = 12.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = labelColor,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun OnlineSearchHeaderBar(
    backdrop: GlassBackdropState,
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    focusRequester: FocusRequester,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val textColor = if (isDark) Color.White else colors.onSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GlassCircleButton(
            backdrop = backdrop,
            onClick = onBack,
            contentDescription = "Back",
            size = 40.dp,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tabler_arrow_left),
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(20.dp),
            )
        }

        val inputShape = RoundedCornerShape(22.dp)
        Row(
            modifier = Modifier
                .weight(1f)
                .height(42.dp)
                .clip(inputShape)
                .background(
                    if (isDark) Color.White.copy(alpha = 0.12f)
                    else colors.surfaceContainerHigh,
                )
                .border(
                    width = 0.8.dp,
                    color = if (isDark) Color.White.copy(alpha = 0.18f) else colors.outlineVariant.copy(alpha = 0.5f),
                    shape = inputShape,
                )
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_tabler_search),
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.oms_search_hint),
                        color = colors.onSurfaceVariant,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = textColor, fontSize = 14.5.sp, fontWeight = FontWeight.Medium),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = onClear, modifier = Modifier.size(28.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tabler_x),
                        contentDescription = "Clear",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchFilterChipsRow(
    backdrop: GlassBackdropState,
    selectedFilter: OnlineSearchFilter,
    onFilterSelect: (OnlineSearchFilter) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val filters = listOf(
        OnlineSearchFilter.ALL to stringResource(R.string.oms_filter_all),
        OnlineSearchFilter.SONGS to stringResource(R.string.oms_filter_songs),
        OnlineSearchFilter.ARTISTS to stringResource(R.string.oms_filter_artists),
        OnlineSearchFilter.PLAYLISTS to stringResource(R.string.oms_filter_playlists),
    )

    LazyRow(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(filters, key = { it.first.name }) { (filter, label) ->
            val selected = selectedFilter == filter
            val labelColor = if (selected) {
                if (isDark) Color.Black else colors.background
            } else {
                if (isDark) Color.White.copy(alpha = 0.92f) else colors.onSurface
            }
            GlassPillChip(
                backdrop = backdrop,
                selected = selected,
                onClick = { onFilterSelect(filter) },
                height = 31.dp,
            ) {
                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    color = labelColor,
                )
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Listen Now Feed (Apple Music + Spotify Editorial Layout)
// -----------------------------------------------------------------------------

@Composable
private fun ListenNowContent(
    homeState: MusicHomeUiState,
    listState: LazyListState,
    chartsOnly: Boolean,
    moodSpecs: List<MoodTileSpec>,
    activeVideoId: String?,
    topContentPadding: Dp,
    indicatorTopPadding: Dp,
    bottomContentPadding: Dp,
    onSongClick: (SongItem) -> Unit,
    onSongMore: (SongItem) -> Unit,
    onPlayQueue: (List<SongItem>, Int) -> Unit,
    onStartRadio: (SongItem) -> Unit,
    onMixClick: (CuratedMix) -> Unit,
    onPlaylistClick: (RemotePlaylistCard) -> Unit,
    onArtistClick: (ArtistItem) -> Unit,
    onMoodClick: (MoodTileSpec) -> Unit,
    onRefresh: () -> Unit,
) {
    val refreshState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = homeState.isRefreshing,
        onRefresh = onRefresh,
        state = refreshState,
        modifier = Modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = refreshState,
                isRefreshing = homeState.isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = indicatorTopPadding),
            )
        },
    ) {
        when {
            homeState.isLoading && homeState.quickPicks.isEmpty() && homeState.trendingSongs.isEmpty() -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = topContentPadding + 8.dp, bottom = bottomContentPadding),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    repeat(4) {
                        item { CategorySkeletonRow() }
                    }
                }
            }

            homeState.error != null && homeState.quickPicks.isEmpty() && homeState.trendingSongs.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tabler_music),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp),
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.oms_error_title),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = homeState.error ?: stringResource(R.string.oms_error_fallback),
                            fontSize = 13.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(onClick = onRefresh, shape = CircleShape) {
                            Text(stringResource(R.string.oms_action_retry))
                        }
                    }
                }
            }

            chartsOnly -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = topContentPadding, bottom = bottomContentPadding),
                    verticalArrangement = Arrangement.spacedBy(26.dp),
                ) {
                    if (homeState.appleChartSongs.isNotEmpty()) {
                        item(key = "charts_apple") {
                            NumberedChartSection(
                                title = stringResource(R.string.oms_section_apple_charts),
                                songs = homeState.appleChartSongs,
                                activeVideoId = activeVideoId,
                                onSongClick = { idx -> onPlayQueue(homeState.appleChartSongs, idx) },
                                onSongMore = onSongMore,
                                onPlayAll = { onPlayQueue(homeState.appleChartSongs, 0) },
                            )
                        }
                    }
                    if (homeState.chartPlaylists.isNotEmpty()) {
                        item(key = "charts_playlists") {
                            ChartPlaylistsSection(
                                title = stringResource(R.string.oms_section_charts),
                                playlists = homeState.chartPlaylists,
                                onPlaylistClick = onPlaylistClick,
                            )
                        }
                    }
                    if (homeState.trendingSongs.isNotEmpty()) {
                        item(key = "charts_trending") {
                            SquareSongShelfSection(
                                title = stringResource(R.string.oms_section_trending),
                                songs = homeState.trendingSongs,
                                activeVideoId = activeVideoId,
                                onSongClick = onSongClick,
                                onSongMore = onSongMore,
                                onPlayAll = { onPlayQueue(homeState.trendingSongs, 0) },
                            )
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = topContentPadding, bottom = bottomContentPadding),
                    verticalArrangement = Arrangement.spacedBy(26.dp),
                ) {
                    // A. Spotify-style 2-column Jump Back In quick grid
                    if (homeState.jumpBackIn.isNotEmpty()) {
                        item(key = "jump_back_in") {
                            JumpBackInGrid(
                                songs = homeState.jumpBackIn,
                                activeVideoId = activeVideoId,
                                onSongClick = onSongClick,
                                onSongMore = onSongMore,
                            )
                        }
                    }

                    // B. Apple Music Editorial Hero Carousel
                    if (homeState.editorialPicks.isNotEmpty()) {
                        item(key = "editorial_picks") {
                            EditorialTopPicksCarousel(
                                title = stringResource(R.string.oms_section_top_picks),
                                picks = homeState.editorialPicks,
                                onPlay = onSongClick,
                                onRadio = onStartRadio,
                                onMore = onSongMore,
                            )
                        }
                    }

                    // C. Apple Music 3-row Quick Picks Horizontal Pager
                    if (homeState.quickPicks.isNotEmpty()) {
                        item(key = "quick_picks") {
                            ThreeRowTrackPagerSection(
                                title = stringResource(R.string.oms_section_quick_picks),
                                songs = homeState.quickPicks,
                                activeVideoId = activeVideoId,
                                onSongClick = { idx -> onPlayQueue(homeState.quickPicks, idx) },
                                onSongMore = onSongMore,
                                onPlayAll = { onPlayQueue(homeState.quickPicks, 0) },
                            )
                        }
                    }

                    // D. Spotify/Apple Made For You 2x2 Mosaic Curated Mixes
                    if (homeState.curatedMixes.isNotEmpty()) {
                        item(key = "curated_mixes") {
                            CuratedMixesSection(
                                title = stringResource(R.string.oms_section_made_for_you),
                                mixes = homeState.curatedMixes,
                                onMixClick = onMixClick,
                                onMixPlay = { mix -> onPlayQueue(mix.songs, 0) },
                            )
                        }
                    }

                    // E. Apple Music Global & Regional Top 25 Numbered Chart
                    if (homeState.appleChartSongs.isNotEmpty()) {
                        item(key = "apple_top_25") {
                            NumberedChartSection(
                                title = stringResource(R.string.oms_section_apple_charts),
                                songs = homeState.appleChartSongs,
                                activeVideoId = activeVideoId,
                                onSongClick = { idx -> onPlayQueue(homeState.appleChartSongs, idx) },
                                onSongMore = onSongMore,
                                onPlayAll = { onPlayQueue(homeState.appleChartSongs, 0) },
                            )
                        }
                    }

                    // F. "Because you played <Seed>" personalized RDAMVM shelves
                    itemsIndexed(
                        items = homeState.similarRecommendations,
                        key = { idx, sim -> "sim_${sim.seed.videoId}_$idx" },
                    ) { _, sim ->
                        SquareSongShelfSection(
                            title = stringResource(R.string.oms_section_because_you_played, sim.seed.title),
                            songs = sim.items,
                            activeVideoId = activeVideoId,
                            onSongClick = onSongClick,
                            onSongMore = onSongMore,
                            onPlayAll = { onPlayQueue(sim.items, 0) },
                        )
                    }

                    // G. On Repeat (most played)
                    if (homeState.keepListening.isNotEmpty()) {
                        item(key = "on_repeat") {
                            SquareSongShelfSection(
                                title = stringResource(R.string.oms_section_on_repeat),
                                songs = homeState.keepListening,
                                activeVideoId = activeVideoId,
                                onSongClick = onSongClick,
                                onSongMore = onSongMore,
                                onPlayAll = { onPlayQueue(homeState.keepListening, 0) },
                            )
                        }
                    }

                    // H. Trending Songs & New Releases
                    if (homeState.trendingSongs.isNotEmpty()) {
                        item(key = "trending_songs") {
                            SquareSongShelfSection(
                                title = stringResource(R.string.oms_section_trending),
                                songs = homeState.trendingSongs,
                                activeVideoId = activeVideoId,
                                onSongClick = onSongClick,
                                onSongMore = onSongMore,
                                onPlayAll = { onPlayQueue(homeState.trendingSongs, 0) },
                            )
                        }
                    }
                    if (homeState.newReleaseSongs.isNotEmpty()) {
                        item(key = "new_releases") {
                            SquareSongShelfSection(
                                title = stringResource(R.string.oms_section_new_releases),
                                songs = homeState.newReleaseSongs,
                                activeVideoId = activeVideoId,
                                onSongClick = onSongClick,
                                onSongMore = onSongMore,
                                onPlayAll = { onPlayQueue(homeState.newReleaseSongs, 0) },
                            )
                        }
                    }

                    // I. YouTube Music Chart & Genre Playlists
                    if (homeState.chartPlaylists.isNotEmpty()) {
                        item(key = "chart_playlists") {
                            ChartPlaylistsSection(
                                title = stringResource(R.string.oms_section_charts),
                                playlists = homeState.chartPlaylists,
                                onPlaylistClick = onPlaylistClick,
                            )
                        }
                    }

                    // J. Forgotten Favorites & Favorites
                    if (homeState.forgottenFavorites.isNotEmpty()) {
                        item(key = "forgotten_favorites") {
                            SquareSongShelfSection(
                                title = stringResource(R.string.oms_section_forgotten_favorites),
                                songs = homeState.forgottenFavorites,
                                activeVideoId = activeVideoId,
                                onSongClick = onSongClick,
                                onSongMore = onSongMore,
                                onPlayAll = { onPlayQueue(homeState.forgottenFavorites, 0) },
                            )
                        }
                    }
                    if (homeState.favorites.isNotEmpty()) {
                        item(key = "favorites") {
                            SquareSongShelfSection(
                                title = stringResource(R.string.oms_section_favorites),
                                songs = homeState.favorites,
                                activeVideoId = activeVideoId,
                                onSongClick = onSongClick,
                                onSongMore = onSongMore,
                                onPlayAll = { onPlayQueue(homeState.favorites, 0) },
                            )
                        }
                    }

                    // K. Popular Artists (circular portraits)
                    if (homeState.artists.isNotEmpty()) {
                        item(key = "popular_artists") {
                            PopularArtistsSection(
                                title = stringResource(R.string.oms_section_popular_artists),
                                artists = homeState.artists,
                                onArtistClick = onArtistClick,
                            )
                        }
                    }

                    // L. Vibrant Editorial Mood & Genres Tiles
                    item(key = "mood_genres") {
                        MoodEditorialGridSection(
                            title = stringResource(R.string.oms_section_mood_genres),
                            specs = moodSpecs,
                            onMoodClick = onMoodClick,
                        )
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Editorial Shelves
// -----------------------------------------------------------------------------

@Composable
private fun SectionHeaderRow(
    title: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            fontSize = 19.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.3).sp,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onActionClick != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = actionLabel,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onActionClick)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun JumpBackInGrid(
    songs: List<SongItem>,
    activeVideoId: String?,
    onSongClick: (SongItem) -> Unit,
    onSongMore: (SongItem) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val rows = songs.take(6).chunked(2)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowItems.forEach { song ->
                    val isPlayingThis = song.videoId == activeVideoId
                    val artTheme = rememberArtworkVisualTheme(song.videoId, song.thumbnailUrl)
                    val cardShape = RoundedCornerShape(12.dp)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(cardShape)
                            .border(
                                width = if (isPlayingThis) 1.2.dp else 0.6.dp,
                                color = if (isPlayingThis) colors.primary.copy(alpha = 0.85f)
                                else Color.White.copy(alpha = if (isDark) 0.14f else 0.18f),
                                shape = cardShape,
                            )
                            .combinedClickable(
                                onClick = { onSongClick(song) },
                                onLongClick = { onSongMore(song) },
                            ),
                    ) {
                        ArtworkBlurredCardBackdrop(
                            theme = artTheme,
                            modifier = Modifier.matchParentSize(),
                            imageAlpha = 0.50f,
                            scrimAlpha = 0.72f,
                        )
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ArtworkImage(
                                videoId = song.videoId,
                                fallbackUrl = song.thumbnailUrl,
                                contentDescription = song.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .background(Color.Black.copy(alpha = 0.25f)),
                                loadingPlaceholder = { Box(Modifier.fillMaxSize().shimmer()) },
                            )
                            Text(
                                text = song.title,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 15.sp,
                                color = if (isPlayingThis) colors.primary else Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp),
                            )
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun EditorialTopPicksCarousel(
    title: String,
    picks: List<EditorialPick>,
    onPlay: (SongItem) -> Unit,
    onRadio: (SongItem) -> Unit,
    onMore: (SongItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeaderRow(title = title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(picks, key = { "ed_${it.song.videoId}" }) { pick ->
                EditorialHeroCard(
                    pick = pick,
                    onPlay = { onPlay(pick.song) },
                    onRadio = { onRadio(pick.song) },
                    onMore = { onMore(pick.song) },
                )
            }
        }
    }
}

@Composable
private fun EditorialHeroCard(
    pick: EditorialPick,
    onPlay: () -> Unit,
    onRadio: () -> Unit,
    onMore: () -> Unit,
) {
    val artTheme = rememberArtworkVisualTheme(pick.song.videoId, pick.song.thumbnailUrl)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 500f),
        label = "editorialScale",
    )

    Column(modifier = Modifier.width(300.dp)) {
        Text(
            text = pick.eyebrow,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.0.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Text(
            text = pick.caption,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(bottom = 8.dp),
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .scale(scale)
                .clip(RoundedCornerShape(20.dp))
                .border(0.7.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                .combinedClickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onPlay,
                    onLongClick = onMore,
                ),
        ) {
            ArtworkBlurredCardBackdrop(
                theme = artTheme,
                modifier = Modifier.matchParentSize(),
                imageAlpha = 0.80f,
                scrimAlpha = 0.60f,
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ArtworkImage(
                    videoId = pick.song.videoId,
                    fallbackUrl = pick.song.thumbnailUrl,
                    contentDescription = pick.song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(112.dp)
                        .shadow(10.dp, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.2f)),
                    loadingPlaceholder = { Box(Modifier.fillMaxSize().shimmer()) },
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = pick.song.title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            lineHeight = 19.sp,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = pick.song.artist,
                            fontSize = 12.5.sp,
                            color = Color.White.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .height(32.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable(onClick = onPlay)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_play),
                                contentDescription = null,
                                tint = artTheme.buttonAccentColor,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "Play",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = artTheme.buttonAccentColor,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f))
                                .clickable(onClick = onRadio),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tabler_broadcast),
                                contentDescription = stringResource(R.string.oms_action_radio),
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onMore),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tabler_dots_vertical),
                                contentDescription = "More",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreeRowTrackPagerSection(
    title: String,
    songs: List<SongItem>,
    activeVideoId: String?,
    onSongClick: (Int) -> Unit,
    onSongMore: (SongItem) -> Unit,
    onPlayAll: () -> Unit,
) {
    val pages = remember(songs) { songs.chunked(3) }
    val pagerState = rememberPagerState(pageCount = { pages.size })

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeaderRow(
            title = title,
            actionLabel = stringResource(R.string.oms_action_play_all),
            onActionClick = onPlayAll,
        )
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(start = 16.dp, end = 44.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { pageIdx ->
            val pageSongs = pages[pageIdx]
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                pageSongs.forEachIndexed { rowIdx, song ->
                    val absoluteIdx = pageIdx * 3 + rowIdx
                    CompactTrackRow(
                        song = song,
                        rank = null,
                        isPlayingThis = song.videoId == activeVideoId,
                        onClick = { onSongClick(absoluteIdx) },
                        onMore = { onSongMore(song) },
                    )
                }
            }
        }
    }
}

@Composable
private fun NumberedChartSection(
    title: String,
    songs: List<SongItem>,
    activeVideoId: String?,
    onSongClick: (Int) -> Unit,
    onSongMore: (SongItem) -> Unit,
    onPlayAll: () -> Unit,
) {
    val pages = remember(songs) { songs.take(24).chunked(3) }
    val pagerState = rememberPagerState(pageCount = { pages.size })

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeaderRow(
            title = title,
            actionLabel = stringResource(R.string.oms_action_play_all),
            onActionClick = onPlayAll,
        )
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(start = 16.dp, end = 44.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { pageIdx ->
            val pageSongs = pages[pageIdx]
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                pageSongs.forEachIndexed { rowIdx, song ->
                    val absoluteIdx = pageIdx * 3 + rowIdx
                    CompactTrackRow(
                        song = song,
                        rank = absoluteIdx + 1,
                        isPlayingThis = song.videoId == activeVideoId,
                        onClick = { onSongClick(absoluteIdx) },
                        onMore = { onSongMore(song) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactTrackRow(
    song: SongItem,
    rank: Int?,
    isPlayingThis: Boolean,
    onClick: () -> Unit,
    onMore: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val dur = formatDuration(song.duration)
    val subtitle = if (dur.isNotEmpty()) "${song.artist} • $dur" else song.artist

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (isPlayingThis) colors.primaryContainer.copy(alpha = 0.35f)
                else Color.Transparent,
            )
            .combinedClickable(onClick = onClick, onLongClick = onMore)
            .padding(horizontal = 4.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkImage(
            videoId = song.videoId,
            fallbackUrl = song.thumbnailUrl,
            contentDescription = song.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surfaceVariant),
            loadingPlaceholder = { Box(Modifier.fillMaxSize().shimmer()) },
        )
        if (rank != null) {
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = rank.toString(),
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (rank <= 3) colors.primary else colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(24.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
        } else {
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                fontSize = 14.sp,
                fontWeight = if (isPlayingThis) FontWeight.Bold else FontWeight.SemiBold,
                color = if (isPlayingThis) colors.primary else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onMore, modifier = Modifier.size(36.dp)) {
            Icon(
                painter = painterResource(R.drawable.ic_tabler_dots_vertical),
                contentDescription = "Options",
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun CuratedMixesSection(
    title: String,
    mixes: List<CuratedMix>,
    onMixClick: (CuratedMix) -> Unit,
    onMixPlay: (CuratedMix) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeaderRow(title = title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(mixes, key = { it.id }) { mix ->
                CuratedMixCard(
                    mix = mix,
                    onClick = { onMixClick(mix) },
                    onPlay = { onMixPlay(mix) },
                )
            }
        }
    }
}

@Composable
private fun CuratedMixCard(
    mix: CuratedMix,
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    val leadSong = mix.songs.firstOrNull()
    val artTheme = rememberArtworkVisualTheme(leadSong?.videoId, leadSong?.thumbnailUrl)
    val mosaic = mix.songs.take(4)

    Box(
        modifier = Modifier
            .width(170.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(0.7.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
    ) {
        ArtworkBlurredCardBackdrop(
            theme = artTheme,
            modifier = Modifier.matchParentSize(),
            imageAlpha = 0.72f,
            scrimAlpha = 0.68f,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(150.dp)
                    .shadow(8.dp, RoundedCornerShape(13.dp))
                    .clip(RoundedCornerShape(13.dp))
                    .background(Color.Black.copy(alpha = 0.25f)),
            ) {
                MosaicArtworkGrid(songs = mosaic, modifier = Modifier.fillMaxSize())
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.35f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.68f),
                            )
                        ),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(artTheme.buttonAccentColor.copy(alpha = 0.92f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = mix.badge,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        color = Color.White,
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.94f))
                        .clickable(onClick = onPlay),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_play),
                        contentDescription = "Play",
                        tint = artTheme.buttonAccentColor,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = mix.title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = mix.artistsLine,
                fontSize = 11.5.sp,
                lineHeight = 14.5.sp,
                color = Color.White.copy(alpha = 0.76f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MosaicArtworkGrid(
    songs: List<SongItem>,
    modifier: Modifier = Modifier,
) {
    if (songs.size < 4) {
        val single = songs.firstOrNull()
        if (single != null) {
            ArtworkImage(
                videoId = single.videoId,
                fallbackUrl = single.thumbnailUrl,
                contentDescription = single.title,
                contentScale = ContentScale.Crop,
                modifier = modifier,
            )
        } else {
            Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant))
        }
        return
    }
    Column(modifier = modifier) {
        Row(modifier = Modifier.weight(1f)) {
            ArtworkImage(
                videoId = songs[0].videoId,
                fallbackUrl = songs[0].thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            ArtworkImage(
                videoId = songs[1].videoId,
                fallbackUrl = songs[1].thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        Row(modifier = Modifier.weight(1f)) {
            ArtworkImage(
                videoId = songs[2].videoId,
                fallbackUrl = songs[2].thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            ArtworkImage(
                videoId = songs[3].videoId,
                fallbackUrl = songs[3].thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun SquareSongShelfSection(
    title: String,
    songs: List<SongItem>,
    activeVideoId: String?,
    onSongClick: (SongItem) -> Unit,
    onSongMore: (SongItem) -> Unit,
    onPlayAll: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeaderRow(
            title = title,
            actionLabel = stringResource(R.string.oms_action_play_all),
            onActionClick = onPlayAll,
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(songs, key = { "${title}_${it.videoId}" }) { song ->
                val isPlayingThis = song.videoId == activeVideoId
                val artTheme = rememberArtworkVisualTheme(song.videoId, song.thumbnailUrl)
                Box(
                    modifier = Modifier
                        .width(156.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(
                            width = if (isPlayingThis) 1.5.dp else 0.7.dp,
                            color = if (isPlayingThis) MaterialTheme.colorScheme.primary
                            else Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(18.dp),
                        )
                        .combinedClickable(
                            onClick = { onSongClick(song) },
                            onLongClick = { onSongMore(song) },
                        ),
                ) {
                    ArtworkBlurredCardBackdrop(
                        theme = artTheme,
                        modifier = Modifier.matchParentSize(),
                        imageAlpha = 0.70f,
                        scrimAlpha = 0.68f,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(9.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(138.dp)
                                .shadow(8.dp, RoundedCornerShape(13.dp))
                                .clip(RoundedCornerShape(13.dp))
                                .background(Color.Black.copy(alpha = 0.25f)),
                        ) {
                            ArtworkImage(
                                videoId = song.videoId,
                                fallbackUrl = song.thumbnailUrl,
                                contentDescription = song.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                                loadingPlaceholder = { Box(Modifier.fillMaxSize().shimmer()) },
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .clickable { onSongMore(song) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tabler_dots_vertical),
                                    contentDescription = "Options",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = song.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isPlayingThis) MaterialTheme.colorScheme.primary else Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = song.artist,
                            fontSize = 11.5.sp,
                            color = Color.White.copy(alpha = 0.76f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartPlaylistsSection(
    title: String,
    playlists: List<RemotePlaylistCard>,
    onPlaylistClick: (RemotePlaylistCard) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeaderRow(title = title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(playlists, key = { it.id }) { card ->
                val artTheme = rememberArtworkVisualTheme(null, card.thumbnailUrl)
                Box(
                    modifier = Modifier
                        .width(164.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(0.7.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                        .clickable { onPlaylistClick(card) },
                ) {
                    ArtworkBlurredCardBackdrop(
                        theme = artTheme,
                        modifier = Modifier.matchParentSize(),
                        imageAlpha = 0.72f,
                        scrimAlpha = 0.68f,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(144.dp)
                                .shadow(8.dp, RoundedCornerShape(13.dp))
                                .clip(RoundedCornerShape(13.dp))
                                .background(Color.Black.copy(alpha = 0.25f)),
                        ) {
                            if (card.thumbnailUrl.isNotBlank()) {
                                ArtworkImage(
                                    videoId = null,
                                    fallbackUrl = card.thumbnailUrl,
                                    contentDescription = card.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                    loadingPlaceholder = { Box(Modifier.fillMaxSize().shimmer()) },
                                )
                            }
                            if (!card.badge.isNullOrBlank()) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(8.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(artTheme.buttonAccentColor.copy(alpha = 0.90f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                ) {
                                    Text(
                                        text = card.badge,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.6.sp,
                                        color = Color.White,
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = card.title,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = card.subtitle,
                            fontSize = 11.5.sp,
                            color = Color.White.copy(alpha = 0.76f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun PopularArtistsSection(
    title: String,
    artists: List<ArtistItem>,
    onArtistClick: (ArtistItem) -> Unit,
) {
    val fallback = stringResource(R.string.oms_artist_fallback)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeaderRow(title = title)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(artists, key = { it.channelId }) { artist ->
                val artTheme = rememberArtworkVisualTheme(null, artist.avatarUrl)
                Box(
                    modifier = Modifier
                        .width(124.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(0.6.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                        .clickable { onArtistClick(artist) },
                ) {
                    ArtworkBlurredCardBackdrop(
                        theme = artTheme,
                        modifier = Modifier.matchParentSize(),
                        imageAlpha = 0.72f,
                        scrimAlpha = 0.66f,
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(82.dp)
                                .shadow(8.dp, CircleShape)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.25f))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (artist.avatarUrl.isNotBlank()) {
                                GlideImage(
                                    model = artist.avatarUrl,
                                    contentDescription = artist.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tabler_user_circle),
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.78f),
                                    modifier = Modifier.size(40.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(9.dp))
                        Text(
                            text = artist.name,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = formatAudienceCount(artist.subscriberCount, fallback),
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.74f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoodEditorialGridSection(
    title: String,
    specs: List<MoodTileSpec>,
    onMoodClick: (MoodTileSpec) -> Unit,
) {
    val rows = specs.chunked(2)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeaderRow(title = title)
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            rows.forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { spec ->
                        MoodEditorialTile(
                            spec = spec,
                            onClick = { onMoodClick(spec) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MoodEditorialTile(
    spec: MoodTileSpec,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(82.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Brush.linearGradient(spec.gradient))
            .border(0.6.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Icon(
            painter = painterResource(spec.iconRes),
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.22f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(44.dp)
                .rotate(-14f),
        )
        Column(modifier = Modifier.align(Alignment.TopStart)) {
            Text(
                text = spec.title,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = spec.subtitle,
                fontSize = 11.5.sp,
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// -----------------------------------------------------------------------------
// Upgraded Search Experience
// -----------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class, ExperimentalGlideComposeApi::class)
@Composable
private fun OnlineSearchContent(
    searchState: SearchUiState,
    moodSpecs: List<MoodTileSpec>,
    activeVideoId: String?,
    topContentPadding: Dp,
    bottomContentPadding: Dp,
    onSuggestionClick: (String) -> Unit,
    onSuggestionFill: (String) -> Unit,
    onRecentClick: (String) -> Unit,
    onRecentRemove: (String) -> Unit,
    onClearRecents: () -> Unit,
    onSongClick: (SongItem) -> Unit,
    onSongMore: (SongItem) -> Unit,
    onStartRadio: (SongItem) -> Unit,
    onArtistClick: (ArtistItem) -> Unit,
    onPlaylistClick: (RemotePlaylistCard) -> Unit,
    onMoodClick: (MoodTileSpec) -> Unit,
) {
    val colors = MaterialTheme.colorScheme

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = topContentPadding, bottom = bottomContentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (searchState.query.isBlank()) {
            // Empty query -> Recent searches + Browse Moods
            if (searchState.recentSearches.isNotEmpty()) {
                item(key = "recent_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.oms_search_recent),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onBackground,
                        )
                        TextButton(onClick = onClearRecents) {
                            Text(stringResource(R.string.oms_search_clear_all), fontSize = 13.sp)
                        }
                    }
                }
                item(key = "recent_chips") {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        searchState.recentSearches.forEach { term ->
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.surfaceContainerHigh)
                                    .clickable { onRecentClick(term) }
                                    .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tabler_history),
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(term, fontSize = 13.sp, color = colors.onSurface, maxLines = 1)
                                Icon(
                                    painter = painterResource(R.drawable.ic_tabler_x),
                                    contentDescription = "Remove",
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .clickable { onRecentRemove(term) }
                                        .padding(1.dp),
                                )
                            }
                        }
                    }
                }
            }
            item(key = "search_mood_browse") {
                Spacer(modifier = Modifier.height(6.dp))
                MoodEditorialGridSection(
                    title = stringResource(R.string.oms_section_mood_genres),
                    specs = moodSpecs,
                    onMoodClick = onMoodClick,
                )
            }
        } else {
            // Live autocomplete suggestions
            if (searchState.suggestions.isNotEmpty()) {
                items(searchState.suggestions.take(6), key = { "sug_$it" }) { suggestion ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSuggestionClick(suggestion) }
                            .padding(horizontal = 18.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_tabler_search),
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = suggestion,
                            fontSize = 14.5.sp,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = { onSuggestionFill(suggestion) },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tabler_arrow_up),
                                contentDescription = "Fill query",
                                tint = colors.onSurfaceVariant,
                                modifier = Modifier
                                    .size(16.dp)
                                    .rotate(-45f),
                            )
                        }
                    }
                }
            }

            if (searchState.isSearching) {
                item(key = "search_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator(color = colors.primary)
                    }
                }
            }

            // Top Result Spotlight Card (ALL mode)
            if (searchState.selectedFilter == OnlineSearchFilter.ALL &&
                (searchState.topSong != null || searchState.topArtist != null)
            ) {
                item(key = "top_result") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.oms_search_top_result),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.onBackground,
                        )
                        val topArtist = searchState.topArtist
                        val topSong = searchState.topSong
                        if (topArtist != null) {
                            val artTheme = rememberArtworkVisualTheme(null, topArtist.avatarUrl)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .border(0.7.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                                    .clickable { onArtistClick(topArtist) },
                            ) {
                                ArtworkBlurredCardBackdrop(
                                    theme = artTheme,
                                    modifier = Modifier.matchParentSize(),
                                    imageAlpha = 0.76f,
                                    scrimAlpha = 0.62f,
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(68.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.25f))
                                            .border(1.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                                    ) {
                                        if (topArtist.avatarUrl.isNotBlank()) {
                                            GlideImage(
                                                model = topArtist.avatarUrl,
                                                contentDescription = topArtist.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize(),
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = topArtist.name,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = stringResource(R.string.oms_artist_fallback),
                                            fontSize = 13.sp,
                                            color = Color.White.copy(alpha = 0.78f),
                                        )
                                    }
                                }
                            }
                        } else if (topSong != null) {
                            val artTheme = rememberArtworkVisualTheme(topSong.videoId, topSong.thumbnailUrl)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .border(0.7.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
                                    .combinedClickable(
                                        onClick = { onSongClick(topSong) },
                                        onLongClick = { onSongMore(topSong) },
                                    ),
                            ) {
                                ArtworkBlurredCardBackdrop(
                                    theme = artTheme,
                                    modifier = Modifier.matchParentSize(),
                                    imageAlpha = 0.78f,
                                    scrimAlpha = 0.60f,
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    ArtworkImage(
                                        videoId = topSong.videoId,
                                        fallbackUrl = topSong.thumbnailUrl,
                                        contentDescription = topSong.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(72.dp)
                                            .shadow(8.dp, RoundedCornerShape(12.dp))
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.Black.copy(alpha = 0.25f)),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = topSong.title,
                                            fontSize = 16.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = topSong.artist,
                                            fontSize = 12.5.sp,
                                            color = Color.White.copy(alpha = 0.78f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Row(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(Color.White)
                                                    .clickable { onSongClick(topSong) }
                                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_play),
                                                    contentDescription = null,
                                                    tint = artTheme.buttonAccentColor,
                                                    modifier = Modifier.size(11.dp),
                                                )
                                                Text(
                                                    "Play",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = artTheme.buttonAccentColor,
                                                )
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.18f))
                                                    .clickable { onStartRadio(topSong) }
                                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.ic_tabler_broadcast),
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                                Text(
                                                    stringResource(R.string.oms_action_radio),
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Songs
            val songList = when (searchState.selectedFilter) {
                OnlineSearchFilter.ARTISTS -> emptyList()
                OnlineSearchFilter.PLAYLISTS -> emptyList()
                else -> searchState.searchResults.ifEmpty { searchState.instantHits }
            }
            if (songList.isNotEmpty()) {
                item(key = "hdr_songs") {
                    SectionHeaderRow(title = stringResource(R.string.oms_search_songs))
                }
                items(songList, key = { "sr_song_${it.videoId}" }) { song ->
                    Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                        CompactTrackRow(
                            song = song,
                            rank = null,
                            isPlayingThis = song.videoId == activeVideoId,
                            onClick = { onSongClick(song) },
                            onMore = { onSongMore(song) },
                        )
                    }
                }
            }

            // Artists
            val artistList = if (searchState.selectedFilter == OnlineSearchFilter.ARTISTS || searchState.selectedFilter == OnlineSearchFilter.ALL) {
                searchState.artistResults
            } else emptyList()
            if (artistList.isNotEmpty()) {
                item(key = "hdr_artists") {
                    SectionHeaderRow(title = stringResource(R.string.oms_search_artists))
                }
                items(artistList, key = { "sr_art_${it.channelId}" }) { artist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onArtistClick(artist) }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(colors.surfaceVariant),
                        ) {
                            if (artist.avatarUrl.isNotBlank()) {
                                GlideImage(
                                    model = artist.avatarUrl,
                                    contentDescription = artist.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = artist.name,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formatAudienceCount(artist.subscriberCount, stringResource(R.string.oms_artist_fallback)),
                                fontSize = 12.sp,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Playlists
            val plList = if (searchState.selectedFilter == OnlineSearchFilter.PLAYLISTS || searchState.selectedFilter == OnlineSearchFilter.ALL) {
                searchState.playlistResults
            } else emptyList()
            if (plList.isNotEmpty()) {
                item(key = "hdr_playlists") {
                    SectionHeaderRow(title = stringResource(R.string.oms_search_playlists))
                }
                items(plList, key = { "sr_pl_${it.id}" }) { pl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPlaylistClick(pl) }
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ArtworkImage(
                            videoId = null,
                            fallbackUrl = pl.thumbnailUrl,
                            contentDescription = pl.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.surfaceVariant),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pl.title,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = pl.subtitle,
                                fontSize = 12.sp,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            if (!searchState.isSearching && songList.isEmpty() && artistList.isEmpty() && plList.isEmpty() && searchState.suggestions.isEmpty()) {
                item(key = "search_empty") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.oms_empty_songs),
                            color = colors.onSurfaceVariant,
                            fontSize = 14.sp,
                        )
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Collection / Mix / Artist Detail Screens
// -----------------------------------------------------------------------------

@Composable
private fun CollectionDetailScreen(
    state: CollectionDetailState,
    activeVideoId: String?,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onStartRadio: () -> Unit,
    onSongClick: (Int) -> Unit,
    onSongMore: (SongItem) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val heroSong = state.songs.firstOrNull()
    val artTheme = rememberArtworkVisualTheme(heroSong?.videoId, state.coverUrl ?: heroSong?.thumbnailUrl)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomContentPadding),
        ) {
            item(key = "hero") {
                Box(modifier = Modifier.fillMaxWidth()) {
                    ArtworkBlurredHeroHeaderBackdrop(
                        theme = artTheme,
                        backgroundColor = colors.background,
                        modifier = Modifier.matchParentSize(),
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.28f)),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tabler_arrow_left),
                                    contentDescription = "Back",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .size(196.dp)
                                .shadow(18.dp, RoundedCornerShape(18.dp))
                                .clip(RoundedCornerShape(18.dp))
                                .background(colors.surfaceVariant)
                                .border(0.7.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(18.dp)),
                        ) {
                            if (state.mosaicSongs.size >= 4) {
                                MosaicArtworkGrid(songs = state.mosaicSongs, modifier = Modifier.fillMaxSize())
                            } else {
                                ArtworkImage(
                                    videoId = state.songs.firstOrNull()?.videoId,
                                    fallbackUrl = state.coverUrl ?: state.songs.firstOrNull()?.thumbnailUrl,
                                    contentDescription = state.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = state.badge,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = Color.White.copy(alpha = 0.86f),
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = state.title,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.onBackground,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = pluralStringResource(
                                R.plurals.oms_playlist_detail_subtitle,
                                state.songs.size,
                                state.subtitle,
                                state.songs.size,
                            ),
                            fontSize = 13.sp,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = onPlayAll,
                                shape = CircleShape,
                                colors = if (artTheme.isLoaded) {
                                    ButtonDefaults.buttonColors(
                                        containerColor = artTheme.primaryColor,
                                        contentColor = Color.White,
                                    )
                                } else {
                                    ButtonDefaults.buttonColors()
                                },
                                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_play),
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.oms_action_play_all), fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onShuffleAll,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tabler_arrows_shuffle),
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.oms_action_shuffle), fontWeight = FontWeight.SemiBold)
                            }
                            IconButton(
                                onClick = onStartRadio,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceContainerHigh),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tabler_broadcast),
                                    contentDescription = stringResource(R.string.oms_action_radio),
                                    tint = colors.onSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (state.isLoading) {
                item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator(color = colors.primary)
                    }
                }
            } else {
                itemsIndexed(state.songs, key = { idx, s -> "col_${s.videoId}_$idx" }) { idx, song ->
                    Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                        CompactTrackRow(
                            song = song,
                            rank = idx + 1,
                            isPlayingThis = song.videoId == activeVideoId,
                            onClick = { onSongClick(idx) },
                            onMore = { onSongMore(song) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun ArtistDetailScreen(
    state: ArtistDetailState,
    activeVideoId: String?,
    bottomContentPadding: Dp,
    onBack: () -> Unit,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onStartRadio: () -> Unit,
    onSongClick: (Int) -> Unit,
    onSongMore: (SongItem) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val fallback = stringResource(R.string.oms_artist_fallback)
    val heroArtUrl = state.artist.avatarUrl.ifBlank { state.songs.firstOrNull()?.thumbnailUrl.orEmpty() }
    val artTheme = rememberArtworkVisualTheme(null, heroArtUrl)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomContentPadding),
        ) {
            item(key = "artist_hero") {
                Box(modifier = Modifier.fillMaxWidth()) {
                    ArtworkBlurredHeroHeaderBackdrop(
                        theme = artTheme,
                        backgroundColor = colors.background,
                        modifier = Modifier.matchParentSize(),
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                    ) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.28f)),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tabler_arrow_left),
                                    contentDescription = "Back",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .size(156.dp)
                                .shadow(16.dp, CircleShape)
                                .clip(CircleShape)
                                .background(colors.surfaceVariant)
                                .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (state.artist.avatarUrl.isNotBlank()) {
                                GlideImage(
                                    model = state.artist.avatarUrl,
                                    contentDescription = state.artist.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tabler_user_circle),
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(72.dp),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = state.artist.name,
                            fontSize = 25.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.onBackground,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = pluralStringResource(
                                R.plurals.oms_artist_detail_subtitle,
                                state.songs.size,
                                formatAudienceCount(state.artist.subscriberCount, fallback),
                                state.songs.size,
                            ),
                            fontSize = 13.sp,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = onPlayAll,
                                shape = CircleShape,
                                colors = if (artTheme.isLoaded) {
                                    ButtonDefaults.buttonColors(
                                        containerColor = artTheme.primaryColor,
                                        contentColor = Color.White,
                                    )
                                } else {
                                    ButtonDefaults.buttonColors()
                                },
                                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 10.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_play),
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.oms_action_play_all), fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onShuffleAll,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tabler_arrows_shuffle),
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.oms_action_shuffle), fontWeight = FontWeight.SemiBold)
                            }
                            IconButton(
                                onClick = onStartRadio,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(colors.surfaceContainerHigh),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_tabler_broadcast),
                                    contentDescription = stringResource(R.string.oms_action_radio),
                                    tint = colors.onSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (state.isLoading) {
                item(key = "artist_loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LoadingIndicator(color = colors.primary)
                    }
                }
            } else {
                itemsIndexed(state.songs, key = { idx, s -> "ar_${s.videoId}_$idx" }) { idx, song ->
                    Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                        CompactTrackRow(
                            song = song,
                            rank = idx + 1,
                            isPlayingThis = song.videoId == activeVideoId,
                            onClick = { onSongClick(idx) },
                            onMore = { onSongMore(song) },
                        )
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Quick Actions Sheet & Taste Profile Sheet
// -----------------------------------------------------------------------------

@Composable
private fun SongQuickActionsSheet(
    song: SongItem,
    isFavorite: Boolean,
    isDownloaded: Boolean,
    isDownloading: Boolean,
    downloadProgress: Float,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onStartRadio: () -> Unit,
    onDownload: () -> Unit,
    onToggleFavorite: () -> Unit,
    onHideArtist: () -> Unit,
    onShare: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MaterialTheme.colorScheme
    val dur = formatDuration(song.duration)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 28.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtworkImage(
                    videoId = song.videoId,
                    fallbackUrl = song.thumbnailUrl,
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceVariant),
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = song.title,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (dur.isNotEmpty()) "${song.artist} • $dur" else song.artist,
                        fontSize = 13.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) ImageVector.vectorResource(R.drawable.ic_tabler_heart_filled)
                        else ImageVector.vectorResource(R.drawable.ic_tabler_heart),
                        contentDescription = "Favorite",
                        tint = if (isFavorite) Color(0xFFFF3B5C) else colors.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                color = colors.outlineVariant.copy(alpha = 0.4f),
            )
            SheetActionRow(R.drawable.ic_tabler_playlist_add, stringResource(R.string.oms_action_play_next), onPlayNext)
            SheetActionRow(R.drawable.ic_tabler_playlist, stringResource(R.string.oms_action_add_to_queue), onAddToQueue)
            SheetActionRow(R.drawable.ic_tabler_broadcast, stringResource(R.string.oms_action_start_radio), onStartRadio)
            val dlPct = (downloadProgress * 100f).toInt().coerceIn(0, 100)
            SheetActionRow(
                iconRes = if (isDownloaded) R.drawable.ic_tabler_check else R.drawable.ic_tabler_download,
                label = when {
                    isDownloading && downloadProgress >= 0.92f -> stringResource(R.string.omp_embedding_cover)
                    isDownloading -> stringResource(R.string.omp_downloading_pct, dlPct)
                    isDownloaded -> stringResource(R.string.oms_action_downloaded)
                    else -> stringResource(R.string.oms_action_download_song)
                },
                onClick = onDownload,
            )
            SheetActionRow(
                iconRes = if (isFavorite) R.drawable.ic_tabler_heart_filled else R.drawable.ic_tabler_heart,
                label = if (isFavorite) stringResource(R.string.oms_action_remove_favorite) else stringResource(R.string.oms_action_add_favorite),
                onClick = onToggleFavorite,
            )
            SheetActionRow(R.drawable.ic_tabler_eye_off, stringResource(R.string.oms_action_hide_artist, song.artist), onHideArtist)
            SheetActionRow(R.drawable.ic_tabler_share, stringResource(R.string.oms_action_share_song), onShare)
        }
    }
}

@Composable
private fun SheetActionRow(
    iconRes: Int,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(21.dp),
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TasteProfileSheet(
    favoriteCount: Int,
    recentlyPlayedCount: Int,
    topArtists: List<String>,
    hiddenArtists: Set<String>,
    onUnhideArtist: (String) -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tabler_user_circle),
                        contentDescription = null,
                        tint = colors.onPrimaryContainer,
                        modifier = Modifier.size(28.dp),
                    )
                }
                Column {
                    Text(stringResource(R.string.oms_profile_you), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                    Text(
                        stringResource(R.string.oms_profile_account_free),
                        fontSize = 12.5.sp,
                        color = colors.onSurfaceVariant,
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceContainerHigh,
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("$favoriteCount", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = colors.primary)
                        Text(stringResource(R.string.oms_stat_favorites), fontSize = 12.sp, color = colors.onSurfaceVariant)
                    }
                }
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceContainerHigh,
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("$recentlyPlayedCount", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = colors.primary)
                        Text(stringResource(R.string.oms_stat_recently_played), fontSize = 12.sp, color = colors.onSurfaceVariant)
                    }
                }
            }

            if (topArtists.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.oms_profile_taste_artists),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        topArtists.forEach { artist ->
                            Surface(
                                shape = CircleShape,
                                color = colors.primaryContainer.copy(alpha = 0.55f),
                            ) {
                                Text(
                                    text = artist,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (hiddenArtists.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.oms_profile_hidden_artists),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        hiddenArtists.forEach { artist ->
                            Surface(
                                shape = CircleShape,
                                color = colors.surfaceContainerHigh,
                                border = BorderStroke(0.7.dp, colors.outlineVariant),
                                modifier = Modifier.clickable { onUnhideArtist(artist) },
                            ) {
                                Text(
                                    text = artist.replaceFirstChar { it.uppercase() },
                                    fontSize = 12.5.sp,
                                    color = colors.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onClearHistory,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                border = BorderStroke(1.dp, colors.error.copy(alpha = 0.4f)),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_tabler_trash),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.oms_profile_clear_history), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// -----------------------------------------------------------------------------
// Legacy-compatible Public Helpers (SongListItem & OnlineMiniPlayer)
// -----------------------------------------------------------------------------

@Composable
fun SongListItem(
    song: SongItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CompactTrackRow(
        song = song,
        rank = null,
        isPlayingThis = false,
        onClick = onClick,
        onMore = onClick,
    )
}

@Composable
fun OnlineMiniPlayer(
    song: SongItem,
    isPlaying: Boolean,
    isLoading: Boolean,
    progress: Float,
    isFavorite: Boolean,
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit,
    backdrop: GlassBackdropState? = null,
) {
    val colors = MaterialTheme.colorScheme
    val isDark = colors.background.luminance() < 0.5f
    val density = LocalDensity.current
    val miniShape = RoundedCornerShape(22.dp)

    val miniContent: @Composable BoxScope.() -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (isDark) Color.White.copy(alpha = 0.08f) else colors.surfaceVariant)
                    .border(
                        width = 0.6.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(11.dp),
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onPlayPauseClick() },
                contentAlignment = Alignment.Center,
            ) {
                ArtworkImage(
                    videoId = song.videoId,
                    fallbackUrl = song.thumbnailUrl,
                    contentDescription = "Album Art",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isLoading) {
                        LoadingIndicator(modifier = Modifier.size(18.dp), color = Color.White)
                    } else {
                        Icon(
                            painter = painterResource(id = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    color = if (isDark) Color.White else colors.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = song.artist,
                    color = if (isDark) Color.White.copy(alpha = 0.68f) else colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onNextClick, modifier = Modifier.size(38.dp)) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_tabler_player_skip_forward),
                        contentDescription = "Next Track",
                        tint = if (isDark) Color.White.copy(alpha = 0.92f) else colors.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(onClick = onToggleFavorite, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = if (isFavorite) ImageVector.vectorResource(R.drawable.ic_tabler_heart_filled)
                        else ImageVector.vectorResource(R.drawable.ic_tabler_heart),
                        contentDescription = "Favorite",
                        tint = if (isFavorite) Color(0xFFFF3B5C)
                        else if (isDark) Color.White.copy(alpha = 0.88f) else colors.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp)
                .height(2.dp)
                .clip(CircleShape)
                .background(if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.10f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .clip(CircleShape)
                    .background(if (isDark) Color.White.copy(alpha = 0.88f) else colors.primary),
            )
        }
    }

    if (backdrop != null && backdrop.glassEnabled) {
        PrismalGlassSurface(
            backdrop = backdrop.prismalLayer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            shape = { PrismalRoundedRectangle(22.dp) },
            onClick = onClick,
            blurRadius = 14.dp,
            refractionHeightPx = with(density) { 14.dp.toPx() },
            refractionAmountPx = with(density) { 26.dp.toPx() },
            chromaticAberration = 0.18f,
            saturation = 1.45f,
            surfaceColor = if (isDark) Color(0xFF161820).copy(alpha = 0.48f) else Color.White.copy(alpha = 0.54f),
            content = miniContent,
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp)
                .shadow(
                    elevation = 8.dp,
                    shape = miniShape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.24f else 0.08f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.38f else 0.16f),
                )
                .clip(miniShape)
                .background(colors.surfaceContainerHigh)
                .border(
                    width = 0.8.dp,
                    color = colors.outlineVariant.copy(alpha = if (isDark) 0.30f else 0.45f),
                    shape = miniShape,
                )
                .clickable { onClick() },
            content = miniContent,
        )
    }
}
