@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.vidmax.player.ui.screen

import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.vidmax.player.R
import com.vidmax.player.data.model.FolderItem
import com.vidmax.player.data.model.VideoItem
import com.vidmax.player.ui.components.AddToPlaylistDialog
import com.vidmax.player.ui.components.EmptyState
import com.vidmax.player.ui.components.SortViewOptionsSheet
import com.vidmax.player.ui.components.FolderPickerDialog
import com.vidmax.player.ui.components.MetaChip
import com.vidmax.player.ui.components.DialogCancelButton
import com.vidmax.player.ui.components.DialogConfirmButton
import com.vidmax.player.ui.components.DialogHeaderBadge
import com.vidmax.player.ui.components.GlassActionGroupPill
import com.vidmax.player.ui.components.GlassCircleButton
import com.vidmax.player.ui.components.GlassEdgeStrokes
import com.vidmax.player.ui.components.GlassTopScrim
import com.vidmax.player.ui.components.SelectionBottomBar
import com.vidmax.player.ui.components.glassBackdropSource
import com.vidmax.player.ui.components.glassCapsuleBackdrop
import com.vidmax.player.ui.components.glassEdgeRim
import com.vidmax.player.ui.components.glassSurfaceBackdrop
import com.vidmax.player.ui.components.rememberGlassBackdrop
import com.vidmax.player.ui.screen.tools.VaultQuickHideHost
import com.vidmax.player.ui.selection.VideoSelection
import com.vidmax.player.viewmodel.LibraryViewModel
import com.vidmax.player.viewmodel.RenameConsentRequiredException
import com.vidmax.player.viewmodel.SortOrder
import java.io.File
import kotlinx.coroutines.launch

enum class HomeViewStyle {
  LIST,
  GRID_MEDIUM,
  GRID_LARGE
}

// 🔥 UPDATE: Added 2 new modes for the segmented button
enum class HomeContentMode {
  VIDEO,
  FOLDER,
  FAVORITES,
  PLAYLISTS
}

enum class HomeVideoFilter {
  ALL,
  FAVORITES,
  NEW,
  HD_4K,
  UNWATCHED,
  LARGE
}

private fun normalizeAddedMs(dateAdded: Long): Long =
    if (dateAdded > 10_000_000_000L) dateAdded else dateAdded * 1000L

private fun isVideoNew(video: VideoItem, nowMs: Long, watchedMs: Long): Boolean {
  if (video.dateAdded <= 0L || watchedMs > 0L) return false
  val addedMs = normalizeAddedMs(video.dateAdded)
  return nowMs - addedMs in 0L..(48L * 3_600_000L)
}

private fun watchedFraction(video: VideoItem, prefs: SharedPreferences): Float {
  if (video.duration <= 0L) return 0f
  val watchedMs = prefs.getLong("resume_pos_${video.path}", 0L)
  if (watchedMs <= 0L) return 0f
  return (watchedMs.toFloat() / video.duration.toFloat()).coerceIn(0f, 1f)
}

private fun resolutionBadgeColors(resolution: String, primary: Color, onSurfaceVariant: Color): Pair<Color, Color> {
  return when {
    resolution.contains("4K", ignoreCase = true) || resolution.contains("2160") ->
        Color(0xFFF59E0B).copy(alpha = 0.14f) to Color(0xFFFBBF24)
    else ->
        onSurfaceVariant.copy(alpha = 0.11f) to onSurfaceVariant.copy(alpha = 0.92f)
  }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: LibraryViewModel,
    onVideoClick: (List<VideoItem>, Int) -> Unit,
    onSettingsClick: () -> Unit,
    onOpenTool: (ToolLaunchRequest) -> Unit = {}
) {
  val context = LocalContext.current
  val prefs: SharedPreferences = remember {
    context.getSharedPreferences("vidmax_settings", Context.MODE_PRIVATE)
  }

  val hostActivity = remember(context) { context as? ComponentActivity }
  var resumeTick by remember { mutableIntStateOf(0) }
  DisposableEffect(hostActivity) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) resumeTick++
    }
    hostActivity?.lifecycle?.addObserver(observer)
    onDispose { hostActivity?.lifecycle?.removeObserver(observer) }
  }

  val videos by viewModel.filteredVideos.collectAsState()
  val searchQuery by viewModel.searchQuery.collectAsState()
  val isLoading by viewModel.isLoading.collectAsState()
  val hasPermission by viewModel.hasPermission.collectAsState()
  val libraryError by viewModel.libraryError.collectAsState()
  val favoriteVideoPaths by viewModel.favoriteVideoPaths.collectAsState()
  val recentVideos by viewModel.recentVideos.collectAsState()
  val videoPlaylists by viewModel.videoPlaylists.collectAsState()

  val recentVideoPath by viewModel.recentVideoPath.collectAsState()

  var showDeleteConfirmDialog by remember { mutableStateOf(false) }
  var showAddToPlaylistDialog by remember { mutableStateOf(false) }
  // Path-keyed selection (REX-inspired): MediaStore ids change on every
  // rescan, so ids silently broke selection across refreshes. Paths are
  // stable, survive recomposition + refresh, and resolve against the
  // current list on every read.
  var selection by remember { mutableStateOf(VideoSelection()) }
  val inSelectionMode = selection.isInSelectionMode
  // Snackbar feedback for delete results (audit: migrate Toast -> SnackbarHost).
  val snackbarHostState = remember { SnackbarHostState() }
  val snackbarScope = rememberCoroutineScope()
  // Copy/Move destination picker: "copy", "move", or null when closed.
  var folderPickerMode by remember { mutableStateOf<String?>(null) }
  var pickerBusy by remember { mutableStateOf(false) }
  var pickerError by remember { mutableStateOf<String?>(null) }
  var detailsVideo by remember { mutableStateOf<VideoItem?>(null) }
  var actionMenuVideo by remember { mutableStateOf<VideoItem?>(null) }
  var vaultHideTargets by remember { mutableStateOf<List<VideoItem>>(emptyList()) }
  var topOverflowOpen by remember { mutableStateOf(false) }
  val openedVideoPlaylist by viewModel.openedVideoPlaylist.collectAsState()
  var isVideoSearchOpen by rememberSaveable { mutableStateOf(false) }
  var folderSearchPath by rememberSaveable { mutableStateOf<String?>(null) }
  var isPlaylistSearchOpen by rememberSaveable { mutableStateOf(false) }
  var activeFilter by rememberSaveable { mutableStateOf(HomeVideoFilter.ALL) }

  val nowMs = remember(resumeTick, videos.size) { System.currentTimeMillis() }
  val recentPathSet = remember(recentVideos) { recentVideos.map { it.path }.toSet() }
  val favoriteCount = remember(videos, favoriteVideoPaths) {
    videos.count { favoriteVideoPaths.contains(it.path) }
  }
  val newCount = remember(videos, nowMs, resumeTick) {
    videos.count { isVideoNew(it, nowMs, prefs.getLong("resume_pos_${it.path}", 0L)) }
  }
  val displayedVideos = remember(videos, activeFilter, favoriteVideoPaths, recentPathSet, nowMs, resumeTick) {
    when (activeFilter) {
      HomeVideoFilter.ALL -> videos
      HomeVideoFilter.FAVORITES -> videos.filter { favoriteVideoPaths.contains(it.path) }
      HomeVideoFilter.NEW -> videos.filter {
        it.dateAdded > 0L && (nowMs - normalizeAddedMs(it.dateAdded)) in 0L..(7L * 86_400_000L)
      }
      HomeVideoFilter.HD_4K -> videos.filter {
        maxOf(it.width, it.height) >= 1920 || minOf(it.width, it.height) >= 1080
      }
      HomeVideoFilter.UNWATCHED -> videos.filter {
        !recentPathSet.contains(it.path) && prefs.getLong("resume_pos_${it.path}", 0L) == 0L
      }
      HomeVideoFilter.LARGE -> videos.filter { it.size >= 100L * 1024L * 1024L }
    }
  }

  // Resume (continue watching) action — lives in the top bar next to Search
  // so it can never overlap the playlist Create button.
  val resumeLastVideo = {
    var targetIndex = videos.indexOfFirst { it.path == recentVideoPath }
    if (targetIndex == -1 && recentVideoPath.isNotEmpty()) {
      val recentFileName = File(recentVideoPath).name
      targetIndex = videos.indexOfFirst { File(it.path).name == recentFileName }
    }
    if (targetIndex == -1) targetIndex = 0
    onVideoClick(videos, targetIndex)
  }

  var currentViewStyle by remember {
    val savedStyle =
        prefs.getString("home_view_style", HomeViewStyle.LIST.name) ?: HomeViewStyle.LIST.name
    mutableStateOf(HomeViewStyle.valueOf(savedStyle))
  }

  // Scroll states for the Videos list layouts; the Last played bar shows
  // only while the visible list is scrolled back to the very top.
  val videoListState = rememberLazyListState()
  val videoGridState = rememberLazyGridState()
  val videoLargeListState = rememberLazyListState()
  val videoListAtTop by remember {
    derivedStateOf {
      when (currentViewStyle) {
        HomeViewStyle.LIST -> videoListState.firstVisibleItemIndex == 0 &&
            videoListState.firstVisibleItemScrollOffset == 0
        HomeViewStyle.GRID_MEDIUM -> videoGridState.firstVisibleItemIndex == 0 &&
            videoGridState.firstVisibleItemScrollOffset == 0
        HomeViewStyle.GRID_LARGE -> videoLargeListState.firstVisibleItemIndex == 0 &&
            videoLargeListState.firstVisibleItemScrollOffset == 0
      }
    }
  }

  var currentContentMode by remember {
    val savedMode =
        prefs.getString("home_content_mode", HomeContentMode.VIDEO.name)
            ?: HomeContentMode.VIDEO.name
    mutableStateOf(
        try {
          HomeContentMode.valueOf(savedMode)
        } catch (e: IllegalArgumentException) {
          HomeContentMode.VIDEO
        })
  }

  val density = LocalDensity.current
  val haptic = LocalHapticFeedback.current
  var isQuickFiltersRevealed by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(currentContentMode, inSelectionMode) {
    if (currentContentMode != HomeContentMode.VIDEO || inSelectionMode) {
      isQuickFiltersRevealed = false
    }
  }

  val latestIsVideoTab by rememberUpdatedState(
      currentContentMode == HomeContentMode.VIDEO && !inSelectionMode && videos.isNotEmpty()
  )
  val latestAtTop by rememberUpdatedState(videoListAtTop)
  val latestRevealed by rememberUpdatedState(isQuickFiltersRevealed)
  val latestCanAutoHide by rememberUpdatedState(activeFilter == HomeVideoFilter.ALL)

  val revealThresholdPx = with(density) { 38.dp.toPx() }
  val hideThresholdPx = with(density) { 32.dp.toPx() }

  val quickFilterNestedScroll = remember(revealThresholdPx, hideThresholdPx) {
    object : NestedScrollConnection {
      private var pullDownAccumPx = 0f
      private var pullUpAccumPx = 0f

      override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (latestIsVideoTab && source == NestedScrollSource.UserInput) {
          if (available.y < 0f) {
            pullDownAccumPx = 0f
            if (latestRevealed && latestCanAutoHide) {
              pullUpAccumPx += -available.y
              if (pullUpAccumPx >= hideThresholdPx) {
                isQuickFiltersRevealed = false
                pullUpAccumPx = 0f
              }
            }
          } else if (available.y > 0f) {
            pullUpAccumPx = 0f
          }
        }
        return Offset.Zero
      }

      override fun onPostScroll(
          consumed: Offset,
          available: Offset,
          source: NestedScrollSource
      ): Offset {
        if (latestIsVideoTab && source == NestedScrollSource.UserInput &&
            latestAtTop && !latestRevealed && available.y > 0f
        ) {
          pullDownAccumPx += available.y
          if (pullDownAccumPx >= revealThresholdPx) {
            isQuickFiltersRevealed = true
            pullDownAccumPx = 0f
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          }
          // Consume only the reveal pull so PullToRefresh doesn't fire prematurely;
          // subsequent pulls after reveal pass through normally.
          return Offset(0f, available.y)
        }
        return Offset.Zero
      }

      override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        pullDownAccumPx = 0f
        pullUpAccumPx = 0f
        return Velocity.Zero
      }
    }
  }

  val folders by viewModel.folders.collectAsState()
  val folderVideos by viewModel.folderVideos.collectAsState()
  val currentFolderPath by viewModel.currentFolderPath.collectAsState()
  val isInsideFolder = currentFolderPath.isNotEmpty()

  // Resolved against every visible video list (Videos tab + open folder)
  // so one selection system serves all browsing screens; paths are unique.
  val selectedVideos = remember(selection, videos, folderVideos) {
    (selection.getSelected(videos) + selection.getSelected(folderVideos))
        .distinctBy { it.path }
  }

  val deleteLauncher =
      rememberLauncherForActivityResult(
          contract = ActivityResultContracts.StartIntentSenderForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
              snackbarScope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.home_toast_selected_deleted))
              }
              selection = selection.clear()
            } else {
              snackbarScope.launch {
                snackbarHostState.showSnackbar(context.getString(R.string.home_toast_delete_cancelled))
              }
            }
          }

  if (showAddToPlaylistDialog) {
    AddToPlaylistDialog(
        viewModel = viewModel,
        videos = selectedVideos,
        onDismiss = {
          showAddToPlaylistDialog = false
          selection = selection.clear()
        })
  }

  if (showDeleteConfirmDialog) {
    AlertDialog(
        onDismissRequest = { showDeleteConfirmDialog = false },
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
          DialogHeaderBadge(
              icon = ImageVector.vectorResource(R.drawable.ic_tabler_trash),
              containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
              contentColor = MaterialTheme.colorScheme.error)
        },
        title = { Text(stringResource(R.string.home_delete_title), fontWeight = FontWeight.Bold, fontSize = 20.sp) },
        text = {
          Text(
              stringResource(R.string.home_delete_message, selectedVideos.size))
        },
        confirmButton = {
          DialogConfirmButton(
              label = stringResource(R.string.home_delete_confirm),
              danger = true,
              onClick = {
                showDeleteConfirmDialog = false
                val targets = selectedVideos
                if (targets.isEmpty()) {
                  selection = selection.clear()
                } else if (viewModel.hasFullStorageAccess()) {
                  // All-files access: direct delete, no consent dialog.
                  viewModel.deleteVideos(targets) { result ->
                    result.onSuccess { count ->
                      Toast.makeText(context, context.resources.getQuantityString(R.plurals.home_deleted_count, count, count), Toast.LENGTH_SHORT)
                          .show()
                      selection = selection.clear()
                    }.onFailure {
                      Toast.makeText(context, it.message ?: context.getString(R.string.home_delete_failed), Toast.LENGTH_SHORT)
                          .show()
                    }
                  }
                } else {
                val urisToDelete =
                    targets.mapNotNull { video ->
                      getVideoUriFromPathForMulti(context, video.path)
                    }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && urisToDelete.isNotEmpty()) {
                  val pendingIntent =
                      MediaStore.createDeleteRequest(context.contentResolver, urisToDelete)
                  deleteLauncher.launch(
                      IntentSenderRequest.Builder(pendingIntent.intentSender).build())
                } else {
                  var deletedCount = 0
                  targets.forEach { video ->
                    val path = video.path
                    val file = File(path)
                    if (file.exists() && file.delete()) {
                      deletedCount++
                    } else {
                      val uri = getVideoUriFromPathForMulti(context, path)
                      if (uri != null) {
                        val rows = context.contentResolver.delete(uri, null, null)
                        if (rows > 0) deletedCount++
                      }
                    }
                  }
                  Toast.makeText(context, context.resources.getQuantityString(R.plurals.home_deleted_count, deletedCount, deletedCount), Toast.LENGTH_SHORT)
                      .show()
                  selection = selection.clear()
                }
                }
              })
        },
        dismissButton = {
          DialogCancelButton(label = stringResource(R.string.home_cancel), onClick = { showDeleteConfirmDialog = false })
        })
  }

  // Telegram community promo: top-bar icon stays available forever; the
  // first-launch invitation shows only until it has been handled once.
  var showTelegramSheet by remember { mutableStateOf(false) }
  var showTelegramPromo by remember {
    mutableStateOf(!prefs.getBoolean("telegram_promo_dismissed", false))
  }
  fun dismissTelegramPromo() {
    prefs.edit().putBoolean("telegram_promo_dismissed", true).apply()
    showTelegramPromo = false
  }
  if (showTelegramPromo || showTelegramSheet) {
    TelegramPromoSheet(
        onJoin = {
          dismissTelegramPromo()
          showTelegramSheet = false
          openTelegramCommunity(context)
        },
        onDismiss = {
          if (showTelegramPromo) dismissTelegramPromo()
          showTelegramSheet = false
        })
  }

  val sortOrder by viewModel.sortOrder.collectAsState()
  val sortAscending by viewModel.sortAscending.collectAsState()
  val isRefreshing by viewModel.isRefreshing.collectAsState()
  val pullToRefreshState = rememberPullToRefreshState()
  var showSortViewSheet by remember { mutableStateOf(false) }
  var renameTarget by remember { mutableStateOf<VideoItem?>(null) }
  var renameError by remember { mutableStateOf<String?>(null) }
  var renameBusy by remember { mutableStateOf(false) }
  var pendingRename by remember { mutableStateOf<Pair<VideoItem, String>?>(null) }

  fun succeedRename() {
    renameBusy = false
    renameTarget = null
    renameError = null
    pendingRename = null
    // REX renameSelected: exit selection mode after a successful op.
    selection = selection.clear()
    Toast.makeText(context, context.getString(R.string.home_toast_renamed), Toast.LENGTH_SHORT).show()
  }

  fun failRename(message: String?) {
    renameBusy = false
    renameError = message ?: context.getString(R.string.home_rename_failed)
  }

  val renameWriteLauncher =
      rememberLauncherForActivityResult(
          contract = ActivityResultContracts.StartIntentSenderForResult()) { result ->
            val pending = pendingRename
            pendingRename = null
            if (result.resultCode == Activity.RESULT_OK && pending != null) {
              viewModel.renameVideo(pending.first, pending.second) { retryResult ->
                retryResult.onSuccess { succeedRename() }.onFailure { failRename(it.message) }
              }
            } else {
              failRename(context.getString(R.string.home_rename_cancelled))
            }
          }

  fun handleRenameResult(target: VideoItem, base: String, result: Result<String>) {
    result
        .onSuccess { succeedRename() }
        .onFailure {
          if (it is RenameConsentRequiredException &&
              Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            pendingRename = target to base
            val pendingIntent =
                MediaStore.createWriteRequest(context.contentResolver, it.uris)
            renameWriteLauncher.launch(
                IntentSenderRequest.Builder(pendingIntent.intentSender).build())
          } else {
            failRename(it.message)
          }
        }
  }

  var gridColumnsOverride by remember { mutableIntStateOf(prefs.getInt("home_grid_columns", 0)) }

  fun setGridColumns(value: Int) {
    gridColumnsOverride = value
    prefs.edit().putInt("home_grid_columns", value).apply()
  }

  fun performDeleteRequest(video: VideoItem) {
    if (viewModel.hasFullStorageAccess()) {
      // All-files access: direct delete, no "Allow VidMax to delete?" prompt.
      viewModel.deleteVideo(video) { result ->
        result.onSuccess {
          Toast.makeText(context, context.getString(R.string.home_toast_video_deleted), Toast.LENGTH_SHORT).show()
        }.onFailure {
          Toast.makeText(context, it.message ?: context.getString(R.string.home_delete_failed), Toast.LENGTH_SHORT).show()
        }
      }
      return
    }
    val uri = getVideoUriFromPathForMulti(context, video.path)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && uri != null) {
      val pendingIntent =
          MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
      deleteLauncher.launch(
          IntentSenderRequest.Builder(pendingIntent.intentSender).build())
    } else {
      val deleted =
          if (File(video.path).exists()) File(video.path).delete()
          else
              getVideoUriFromPathForMulti(context, video.path)?.let { u ->
                context.contentResolver.delete(u, null, null) > 0
              } ?: false
      Toast.makeText(
              context,
              if (deleted) context.getString(R.string.home_toast_video_deleted) else context.getString(R.string.home_delete_failed),
              Toast.LENGTH_SHORT)
          .show()
    }
  }

  if (showSortViewSheet) {
    SortViewOptionsSheet(
        sortOrder = sortOrder,
        sortAscending = sortAscending,
        viewStyle = currentViewStyle,
        gridColumns = gridColumnsOverride,
        onSort = { order, ascending -> viewModel.setSort(order, ascending) },
        onViewStyle = { style ->
          currentViewStyle = style
          prefs.edit().putString("home_view_style", style.name).apply()
        },
        onGridColumns = { cols -> setGridColumns(cols) },
        onRefresh = { viewModel.refreshVideos() },
        onDismiss = { showSortViewSheet = false })
  }

  renameTarget?.let { target ->
    RenameVideoDialog(
        currentBaseName =
            File(target.path).nameWithoutExtension.ifEmpty { target.title },
        extension = File(target.path).extension.ifEmpty { "mp4" },
        error = renameError,
        busy = renameBusy,
        onDismiss = {
          if (!renameBusy) {
            renameTarget = null
            renameError = null
          }
        },
        onConfirm = { base ->
          renameBusy = true
          renameError = null
          viewModel.renameVideo(target, base) { result ->
            handleRenameResult(target, base, result)
          }
        })
  }

  val colors = MaterialTheme.colorScheme
  val isDark = colors.background.luminance() < 0.5f
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val contentBackdrop = rememberGlassBackdrop(backgroundColor = colors.background)
  var headerHeightPx by remember { mutableIntStateOf(0) }
  val topContentInset = when {
    openedVideoPlaylist != null -> 0.dp
    headerHeightPx > 0 -> with(density) { headerHeightPx.toDp() }
    else -> statusBarTop + (if (isInsideFolder || inSelectionMode) 68.dp else 124.dp)
  }

  Box(modifier = Modifier.fillMaxSize().background(colors.background)) {
    // Layer 1: Full-bleed scrolling media content sampled by Liquid Glass chrome
    Box(
        modifier = Modifier
            .fillMaxSize()
            .glassBackdropSource(contentBackdrop),
        contentAlignment = Alignment.TopCenter) {
      PullToRefreshBox(
          isRefreshing = isRefreshing,
          onRefresh = { viewModel.refreshVideos() },
          state = pullToRefreshState,
          indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pullToRefreshState,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topContentInset))
          },
          modifier = Modifier.fillMaxHeight().fillMaxWidth().widthIn(max = 1100.dp).padding(horizontal = 16.dp)) {
        Crossfade(targetState = isLoading, animationSpec = tween(400), label = "loadingAnim") {
            loading ->
        when {
          loading -> {
            Box(modifier = Modifier.fillMaxSize().padding(top = topContentInset), contentAlignment = Alignment.Center) {
              LoadingIndicator(
                  modifier = Modifier.size(48.dp),
                  color = MaterialTheme.colorScheme.primary)
            }
          }
          !hasPermission -> {
            Box(modifier = Modifier.fillMaxSize().padding(top = topContentInset), contentAlignment = Alignment.Center) {
              Text(
                  text = stringResource(R.string.home_storage_permission),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  fontSize = 15.sp,
                  lineHeight = 22.sp,
                  textAlign = TextAlign.Center)
            }
          }
          videos.isEmpty() && !(currentContentMode == HomeContentMode.FOLDER && folders.isNotEmpty()) -> {
            Box(modifier = Modifier.fillMaxSize().padding(top = topContentInset), contentAlignment = Alignment.Center) {
              EmptyState(
                  icon = ImageVector.vectorResource(R.drawable.ic_tabler_folder),
                  title =
                      if (libraryError != null) libraryError!!
                      else if (searchQuery.isNotEmpty()) stringResource(R.string.home_no_videos_match, searchQuery)
                      else stringResource(R.string.home_no_videos_found),
                  subtitle = stringResource(R.string.home_storage_permission),
                  actionLabel = if (libraryError != null && hasPermission) stringResource(R.string.home_retry) else null,
                  onAction = if (libraryError != null && hasPermission) { { viewModel.refreshVideos() } } else null)
            }
          }
          else -> {
            Crossfade(
                targetState = currentContentMode,
                animationSpec = tween(400),
                label = "homeContentAnim") { mode ->
                  when (mode) {
                    HomeContentMode.VIDEO -> {
                      Box(modifier = Modifier.fillMaxSize().nestedScroll(quickFilterNestedScroll)) {
                        val lastPlayedVideoIndex =
                            remember(videos, recentVideoPath) {
                              videos.indexOfFirst { it.path == recentVideoPath }
                            }
                        val lastVideo = videos.getOrNull(lastPlayedVideoIndex)
                        if (displayedVideos.isEmpty() && activeFilter != HomeVideoFilter.ALL) {
                          Box(modifier = Modifier.fillMaxSize().padding(top = topContentInset), contentAlignment = Alignment.Center) {
                            EmptyState(
                                icon = ImageVector.vectorResource(R.drawable.ic_tabler_adjustments),
                                title = stringResource(R.string.home_filter_empty_title),
                                subtitle = stringResource(R.string.home_filter_empty_subtitle),
                                actionLabel = stringResource(R.string.home_filter_show_all),
                                onAction = { activeFilter = HomeVideoFilter.ALL })
                          }
                        } else {
                      Crossfade(
                          targetState = currentViewStyle,
                          animationSpec = tween(400),
                          modifier = Modifier.fillMaxSize(),
                          label = "videoViewAnim") { style ->
                            when (style) {
                              HomeViewStyle.LIST -> {
                                LazyColumn(
                                    state = videoListState,
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    contentPadding = PaddingValues(top = topContentInset + 6.dp, bottom = 130.dp)) {
                                      if (lastVideo != null && activeFilter == HomeVideoFilter.ALL) {
                                        item(key = "continue_watching") {
                                          ContinueWatchingPill(
                                              video = lastVideo,
                                              formatTime = viewModel::formatDuration,
                                              visible = true,
                                              onResume = { resumeLastVideo() },
                                              resumeTick = resumeTick,
                                              modifier = Modifier.fillMaxWidth())
                                        }
                                      }
                                      itemsIndexed(
                                          items = displayedVideos, key = { _, video -> video.id }) {
                                          index,
                                          video ->
                                        val isSelected = selection.isSelected(video.path)
                                        val watchedMs = remember(video.path, resumeTick) {
                                          prefs.getLong("resume_pos_${video.path}", 0L)
                                        }
                                        val progress = remember(video.duration, watchedMs) {
                                          if (video.duration > 0L && watchedMs > 0L) {
                                            (watchedMs.toFloat() / video.duration.toFloat()).coerceIn(0f, 1f)
                                          } else 0f
                                        }
                                        Box(modifier = Modifier.animateItem()) {
                                          PremiumVideoListCard(
                                              video = video,
                                              duration = viewModel.formatDuration(video.duration),
                                              size = viewModel.formatSize(video.size),
                                              resolution = viewModel.getResolutionLabel(video.width, video.height),
                                              isSelected = isSelected,
                                              isFavorite = favoriteVideoPaths.contains(video.path),
                                              watchedProgress = progress,
                                              isNew = isVideoNew(video, nowMs, watchedMs),
                                              onMoreClick = { actionMenuVideo = video },
                                              onClick = {
                                                if (inSelectionMode) {
                                                  selection = selection.toggle(video.path)
                                                } else {
                                                  onVideoClick(displayedVideos, index)
                                                }
                                              },
                                              onLongClick = {
                                                selection = selection.toggle(video.path)
                                              })
                                        }
                                      }
                                    }
                              }
                              HomeViewStyle.GRID_MEDIUM -> {
                                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                  val autoColumns =
                                      (maxWidth / 170.dp).toInt().coerceIn(2, 12)
                                  val gridColumns =
                                      if (gridColumnsOverride == 0) autoColumns
                                      else gridColumnsOverride.coerceIn(1, 12)
                                  LazyVerticalGrid(
                                      state = videoGridState,
                                      columns = GridCells.Fixed(gridColumns),
                                      horizontalArrangement = Arrangement.spacedBy(12.dp),
                                      verticalArrangement = Arrangement.spacedBy(12.dp),
                                      contentPadding = PaddingValues(top = topContentInset + 6.dp, bottom = 130.dp)) {
                                        if (lastVideo != null && activeFilter == HomeVideoFilter.ALL) {
                                          item(
                                              key = "continue_watching",
                                              span = { GridItemSpan(maxLineSpan) }) {
                                            ContinueWatchingPill(
                                                video = lastVideo,
                                                formatTime = viewModel::formatDuration,
                                                visible = true,
                                                onResume = { resumeLastVideo() },
                                                resumeTick = resumeTick,
                                                modifier = Modifier.fillMaxWidth())
                                          }
                                        }
                                        itemsIndexed(
                                            items = displayedVideos, key = { _, video -> video.id }) {
                                          index,
                                          video ->
                                        val isSelected = selection.isSelected(video.path)
                                        val watchedMs = remember(video.path, resumeTick) {
                                          prefs.getLong("resume_pos_${video.path}", 0L)
                                        }
                                        val progress = remember(video.duration, watchedMs) {
                                          if (video.duration > 0L && watchedMs > 0L) {
                                            (watchedMs.toFloat() / video.duration.toFloat()).coerceIn(0f, 1f)
                                          } else 0f
                                        }
                                        Box(modifier = Modifier.animateItem()) {
                                          CustomVideoGridCard(
                                              video = video,
                                              duration = viewModel.formatDuration(video.duration),
                                              isSelected = isSelected,
                                              isFavorite = favoriteVideoPaths.contains(video.path),
                                              watchedProgress = progress,
                                              isNew = isVideoNew(video, nowMs, watchedMs),
                                              onMoreClick = { actionMenuVideo = video },
                                              onClick = {
                                                if (inSelectionMode) {
                                                  selection = selection.toggle(video.path)
                                                } else {
                                                  onVideoClick(displayedVideos, index)
                                                }
                                              },
                                              onLongClick = {
                                                selection = selection.toggle(video.path)
                                              })
                                        }
                                      }
                                    }
                                }
                              }
                              HomeViewStyle.GRID_LARGE -> {
                                LazyColumn(
                                    state = videoLargeListState,
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                    contentPadding = PaddingValues(top = topContentInset + 6.dp, bottom = 130.dp)) {
                                      if (lastVideo != null && activeFilter == HomeVideoFilter.ALL) {
                                        item(key = "continue_watching") {
                                          ContinueWatchingPill(
                                              video = lastVideo,
                                              formatTime = viewModel::formatDuration,
                                              visible = true,
                                              onResume = { resumeLastVideo() },
                                              resumeTick = resumeTick,
                                              modifier = Modifier.fillMaxWidth())
                                        }
                                      }
                                      itemsIndexed(
                                          items = displayedVideos, key = { _, video -> video.id }) {
                                          index,
                                          video ->
                                        val isSelected = selection.isSelected(video.path)
                                        val watchedMs = remember(video.path, resumeTick) {
                                          prefs.getLong("resume_pos_${video.path}", 0L)
                                        }
                                        val progress = remember(video.duration, watchedMs) {
                                          if (video.duration > 0L && watchedMs > 0L) {
                                            (watchedMs.toFloat() / video.duration.toFloat()).coerceIn(0f, 1f)
                                          } else 0f
                                        }
                                        Box(modifier = Modifier.animateItem()) {
                                          CustomVideoLargeCard(
                                              video = video,
                                              duration = viewModel.formatDuration(video.duration),
                                              size = viewModel.formatSize(video.size),
                                              isSelected = isSelected,
                                              isFavorite = favoriteVideoPaths.contains(video.path),
                                              watchedProgress = progress,
                                              isNew = isVideoNew(video, nowMs, watchedMs),
                                              onMoreClick = { actionMenuVideo = video },
                                              onClick = {
                                                if (inSelectionMode) {
                                                  selection = selection.toggle(video.path)
                                                } else {
                                                  onVideoClick(displayedVideos, index)
                                                }
                                              },
                                              onLongClick = {
                                                selection = selection.toggle(video.path)
                                              })
                                        }
                                      }
                                    }
                              }
                            }
                          }
                        }
                      }
                    }
                    HomeContentMode.FOLDER -> {
                      if (isInsideFolder) {
                        Box(modifier = Modifier.fillMaxSize()) {
                          val lastPlayedIndex =
                              remember(folderVideos, recentVideoPath) {
                                folderVideos.indexOfFirst { it.path == recentVideoPath }
                              }
                          val folderLastVideo = folderVideos.getOrNull(lastPlayedIndex)

                          if (folderVideos.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize().padding(top = topContentInset),
                                contentAlignment = Alignment.Center) {
                              Text(
                                  text = stringResource(R.string.home_folder_empty),
                                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                                  fontSize = 15.sp)
                            }
                          } else {
                          Crossfade(
                              targetState = currentViewStyle,
                              animationSpec = tween(400),
                              label = "folderVideoViewAnim") { style ->
                                when (style) {
                                  HomeViewStyle.LIST -> {
                                    LazyColumn(
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(top = topContentInset + 6.dp, bottom = 130.dp)) {
                                          if (folderLastVideo != null) {
                                            item(key = "folder_continue_watching") {
                                              ContinueWatchingPill(
                                                  video = folderLastVideo,
                                                  formatTime = viewModel::formatDuration,
                                                  visible = true,
                                                  onResume = { onVideoClick(folderVideos, lastPlayedIndex) },
                                                  resumeTick = resumeTick,
                                                  modifier = Modifier.fillMaxWidth())
                                            }
                                          }
                                          itemsIndexed(
                                              items = folderVideos,
                                              key = { _, video -> video.id }) { index, video ->
                                            val watchedMs = remember(video.path, resumeTick) {
                                              prefs.getLong("resume_pos_${video.path}", 0L)
                                            }
                                            val progress = remember(video.duration, watchedMs) {
                                              if (video.duration > 0L && watchedMs > 0L) {
                                                (watchedMs.toFloat() / video.duration.toFloat()).coerceIn(0f, 1f)
                                              } else 0f
                                            }
                                            Box(modifier = Modifier.animateItem()) {
                                              PremiumVideoListCard(
                                                  video = video,
                                                  duration = viewModel.formatDuration(video.duration),
                                                  size = viewModel.formatSize(video.size),
                                                  resolution = viewModel.getResolutionLabel(video.width, video.height),
                                                  isSelected = selection.isSelected(video.path),
                                                  isFavorite = favoriteVideoPaths.contains(video.path),
                                                  watchedProgress = progress,
                                                  isNew = isVideoNew(video, nowMs, watchedMs),
                                                  onMoreClick = { actionMenuVideo = video },
                                                  onClick = {
                                                    if (inSelectionMode) selection = selection.toggle(video.path)
                                                    else onVideoClick(folderVideos, index)
                                                  },
                                                  onLongClick = { selection = selection.toggle(video.path) })
                                            }
                                          }
                                        }
                                  }
                                  HomeViewStyle.GRID_MEDIUM -> {
                                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                      val autoColumns =
                                          (maxWidth / 170.dp).toInt().coerceIn(2, 12)
                                      val gridColumns =
                                          if (gridColumnsOverride == 0) autoColumns
                                          else gridColumnsOverride.coerceIn(1, 12)
                                      LazyVerticalGrid(
                                          columns = GridCells.Fixed(gridColumns),
                                          horizontalArrangement = Arrangement.spacedBy(12.dp),
                                          verticalArrangement = Arrangement.spacedBy(12.dp),
                                          contentPadding = PaddingValues(top = topContentInset + 6.dp, bottom = 130.dp)) {
                                            if (folderLastVideo != null) {
                                              item(
                                                  key = "folder_continue_watching",
                                                  span = { GridItemSpan(maxLineSpan) }) {
                                                ContinueWatchingPill(
                                                    video = folderLastVideo,
                                                    formatTime = viewModel::formatDuration,
                                                    visible = true,
                                                    onResume = { onVideoClick(folderVideos, lastPlayedIndex) },
                                                    resumeTick = resumeTick,
                                                    modifier = Modifier.fillMaxWidth())
                                              }
                                            }
                                            itemsIndexed(
                                                items = folderVideos,
                                                key = { _, video -> video.id }) { index, video ->
                                              val watchedMs = remember(video.path, resumeTick) {
                                                prefs.getLong("resume_pos_${video.path}", 0L)
                                              }
                                              val progress = remember(video.duration, watchedMs) {
                                                if (video.duration > 0L && watchedMs > 0L) {
                                                  (watchedMs.toFloat() / video.duration.toFloat()).coerceIn(0f, 1f)
                                                } else 0f
                                              }
                                              CustomVideoGridCard(
                                                  video = video,
                                                  duration = viewModel.formatDuration(video.duration),
                                                  isSelected = selection.isSelected(video.path),
                                                  isFavorite = favoriteVideoPaths.contains(video.path),
                                                  watchedProgress = progress,
                                                  isNew = isVideoNew(video, nowMs, watchedMs),
                                                  onMoreClick = { actionMenuVideo = video },
                                                  onClick = {
                                                    if (inSelectionMode) selection = selection.toggle(video.path)
                                                    else onVideoClick(folderVideos, index)
                                                  },
                                                  onLongClick = { selection = selection.toggle(video.path) })
                                            }
                                          }
                                    }
                                  }
                                  HomeViewStyle.GRID_LARGE -> {
                                    LazyColumn(
                                        verticalArrangement = Arrangement.spacedBy(16.dp),
                                        contentPadding = PaddingValues(top = topContentInset + 6.dp, bottom = 130.dp)) {
                                          if (folderLastVideo != null) {
                                            item(key = "folder_continue_watching") {
                                              ContinueWatchingPill(
                                                  video = folderLastVideo,
                                                  formatTime = viewModel::formatDuration,
                                                  visible = true,
                                                  onResume = { onVideoClick(folderVideos, lastPlayedIndex) },
                                                  resumeTick = resumeTick,
                                                  modifier = Modifier.fillMaxWidth())
                                            }
                                          }
                                          itemsIndexed(
                                              items = folderVideos,
                                              key = { _, video -> video.id }) { index, video ->
                                            val watchedMs = remember(video.path, resumeTick) {
                                              prefs.getLong("resume_pos_${video.path}", 0L)
                                            }
                                            val progress = remember(video.duration, watchedMs) {
                                              if (video.duration > 0L && watchedMs > 0L) {
                                                (watchedMs.toFloat() / video.duration.toFloat()).coerceIn(0f, 1f)
                                              } else 0f
                                            }
                                            CustomVideoLargeCard(
                                                video = video,
                                                duration = viewModel.formatDuration(video.duration),
                                                size = viewModel.formatSize(video.size),
                                                isSelected = selection.isSelected(video.path),
                                                isFavorite = favoriteVideoPaths.contains(video.path),
                                                watchedProgress = progress,
                                                isNew = isVideoNew(video, nowMs, watchedMs),
                                                onMoreClick = { actionMenuVideo = video },
                                                onClick = {
                                                  if (inSelectionMode) selection = selection.toggle(video.path)
                                                  else onVideoClick(folderVideos, index)
                                                },
                                                onLongClick = { selection = selection.toggle(video.path) })
                                          }
                                        }
                                  }
                                }
                              }
                        }
                        }
                      } else {
                        Crossfade(
                            targetState = currentViewStyle,
                            animationSpec = tween(400),
                            label = "folderViewAnim") { style ->
                              when (style) {
                                HomeViewStyle.LIST -> {
                                  LazyColumn(
                                      verticalArrangement = Arrangement.spacedBy(10.dp),
                                      contentPadding = PaddingValues(top = topContentInset + 6.dp, bottom = 130.dp)) {
                                        itemsIndexed(
                                            items = folders,
                                            key = { _, folder -> folder.path }) { _, folder ->
                                          Box(modifier = Modifier.animateItem()) {
                                            HomeFolderListCard(
                                                folder = folder,
                                                onClick = { selection = selection.clear(); viewModel.openFolder(folder.path) })
                                          }
                                        }
                                      }
                                }
                                HomeViewStyle.GRID_MEDIUM -> {
                                  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                    val autoColumns =
                                        (maxWidth / 170.dp).toInt().coerceIn(2, 12)
                                    val gridColumns =
                                        if (gridColumnsOverride == 0) autoColumns
                                        else gridColumnsOverride.coerceIn(1, 12)
                                    LazyVerticalGrid(
                                        columns = GridCells.Fixed(gridColumns),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                        contentPadding = PaddingValues(top = topContentInset + 6.dp, bottom = 130.dp)) {
                                          itemsIndexed(
                                              items = folders,
                                              key = { _, folder -> folder.path }) { _, folder ->
                                            HomeFolderGridCard(
                                                folder = folder,
                                                onClick = { selection = selection.clear(); viewModel.openFolder(folder.path) })
                                          }
                                        }
                                  }
                                }
                                HomeViewStyle.GRID_LARGE -> {
                                  LazyColumn(
                                      verticalArrangement = Arrangement.spacedBy(16.dp),
                                      contentPadding = PaddingValues(top = topContentInset + 6.dp, bottom = 130.dp)) {
                                        itemsIndexed(
                                            items = folders,
                                            key = { _, folder -> folder.path }) { _, folder ->
                                          HomeFolderLargeCard(
                                              folder = folder,
                                              onClick = { selection = selection.clear(); viewModel.openFolder(folder.path) })
                                        }
                                      }
                                }
                              }
                            }
                      }
                    }

                    HomeContentMode.FAVORITES -> {
                        VideoRecentContent(
                            viewModel = viewModel,
                            selection = selection,
                            onSelectionChange = { selection = it },
                            onPlayVideos = onVideoClick,
                            onMoreClick = { actionMenuVideo = it },
                            favoritePaths = favoriteVideoPaths,
                            resumeTick = resumeTick,
                            topContentPadding = topContentInset + 6.dp)
                    }
                    HomeContentMode.PLAYLISTS -> {
                        VideoPlaylistsContent(
                            viewModel = viewModel,
                            selection = selection,
                            onSelectionChange = { selection = it },
                            onPlayVideos = onVideoClick,
                            onDeleteRequest = { performDeleteRequest(it) },
                            topContentPadding = topContentInset + 6.dp)
                    }
                  }
                }
          }
          }
        }
      }
    }

    // Layer 2: Floating Transparent Liquid Glass Header Overlay
    if (openedVideoPlaylist == null) {
      Box(
          modifier = Modifier
              .align(Alignment.TopCenter)
              .fillMaxWidth()
              .zIndex(2f)) {
        GlassTopScrim(
            modifier = Modifier.matchParentSize(),
            backgroundColor = colors.background)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally) {
          Column(
              modifier = Modifier
                  .fillMaxWidth()
                  .widthIn(max = 1100.dp)
                  .onSizeChanged { headerHeightPx = it.height }
                  .statusBarsPadding()
                  .padding(horizontal = 16.dp)) {
      if (inSelectionMode) {
        val visibleVideosForSelection = if (isInsideFolder) folderVideos else displayedVideos
        val visibleTotalForSelection = visibleVideosForSelection.size
        val selectedTotalBytes = remember(selectedVideos) { selectedVideos.sumOf { it.size } }
        val selectedTotalMs = remember(selectedVideos) { selectedVideos.sumOf { it.duration } }
        val allSelectedFav = remember(selectedVideos, favoriteVideoPaths) {
          selectedVideos.isNotEmpty() && selectedVideos.all { favoriteVideoPaths.contains(it.path) }
        }
        val allVisibleSelected =
            visibleTotalForSelection > 0 && selection.selectedCount >= visibleTotalForSelection
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .shadow(
                        elevation = 10.dp,
                        shape = RoundedCornerShape(22.dp),
                        ambientColor = Color.Black.copy(alpha = if (isDark) 0.26f else 0.08f),
                        spotColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.16f))
                    .clip(RoundedCornerShape(22.dp))
                    .glassSurfaceBackdrop(
                        backdrop = contentBackdrop,
                        isDark = isDark,
                        fallbackColor = colors.surfaceContainer,
                        cornerRadius = 22.dp,
                        blurRadius = 22.dp,
                        stroke = if (isDark) GlassEdgeStrokes.CapsuleDark else GlassEdgeStrokes.CapsuleLight)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
              Row(
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.weight(1f)) {
                IconButton(onClick = { selection = selection.clear() }) {
                  Icon(
                      painter = painterResource(id = R.drawable.ic_tabler_x),
                      contentDescription = stringResource(R.string.home_cd_close_selection),
                      tint = MaterialTheme.colorScheme.onBackground,
                      modifier = Modifier.size(22.dp))
                }
                Column {
                  Text(
                      text = stringResource(R.string.home_selection_count, selection.selectedCount, visibleTotalForSelection),
                      color = MaterialTheme.colorScheme.onBackground,
                      fontSize = 15.sp,
                      fontWeight = FontWeight.Bold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis)
                  if (selectedVideos.isNotEmpty()) {
                    Text(
                        text = stringResource(
                            R.string.home_meta_format,
                            viewModel.formatSize(selectedTotalBytes),
                            viewModel.formatDuration(selectedTotalMs)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                  }
                }
              }
              Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                      if (selectedVideos.isNotEmpty()) {
                        onVideoClick(selectedVideos, 0)
                        selection = selection.clear()
                      }
                    },
                    modifier = Modifier.size(40.dp)) {
                      Icon(
                          imageVector = Icons.Rounded.PlayArrow,
                          contentDescription = stringResource(R.string.home_cd_play_selected),
                          tint = MaterialTheme.colorScheme.primary,
                          modifier = Modifier.size(24.dp))
                    }
                IconButton(
                    onClick = {
                      selection =
                          if (allVisibleSelected) selection.clear()
                          else selection.selectAll(visibleVideosForSelection.map { it.path })
                    },
                    modifier = Modifier.size(40.dp)) {
                      Icon(
                          painter = painterResource(id = R.drawable.ic_tabler_checkbox),
                          contentDescription =
                              if (allVisibleSelected) stringResource(R.string.home_menu_deselect_all)
                              else stringResource(R.string.home_menu_select_all),
                          tint = MaterialTheme.colorScheme.primary,
                          modifier = Modifier.size(21.dp))
                    }
                Box {
                  IconButton(
                      onClick = { topOverflowOpen = true },
                      modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_dots_vertical),
                        contentDescription = stringResource(R.string.home_cd_more_options),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp))
                  }
                  DropdownMenu(
                      expanded = topOverflowOpen,
                      onDismissRequest = { topOverflowOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.home_menu_share)) },
                            leadingIcon = {
                              Icon(
                                  painter = painterResource(id = R.drawable.ic_tabler_share),
                                  contentDescription = null,
                                  modifier = Modifier.size(20.dp))
                            },
                            onClick = {
                              topOverflowOpen = false
                              val uris =
                                  selectedVideos
                                      .mapNotNull { video ->
                                        getVideoUriFromPathForMulti(context, video.path)
                                      }
                                      .toCollection(ArrayList())
                              if (uris.isNotEmpty()) {
                                val intent =
                                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                      type = "video/*"
                                      putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                context.startActivity(
                                    Intent.createChooser(intent, context.resources.getQuantityString(R.plurals.home_share_count, uris.size, uris.size)))
                                selection = selection.clear()
                              }
                            })
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.home_menu_send_localsend)) },
                            leadingIcon = {
                              Icon(
                                  imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_send),
                                  contentDescription = null,
                                  modifier = Modifier.size(20.dp))
                            },
                            onClick = {
                              topOverflowOpen = false
                              val targets = selectedVideos
                              selection = selection.clear()
                              if (targets.isNotEmpty()) {
                                onOpenTool(ToolLaunchRequest.SendFiles(targets))
                              }
                            })
                        DropdownMenuItem(
                            text = {
                              Text(
                                  if (allSelectedFav) stringResource(R.string.home_menu_remove_favorites)
                                  else stringResource(R.string.home_menu_add_favorites))
                            },
                            leadingIcon = {
                              Icon(
                                  imageVector = ImageVector.vectorResource(
                                      if (allSelectedFav) R.drawable.ic_tabler_heart_filled
                                      else R.drawable.ic_tabler_heart),
                                  contentDescription = null,
                                  modifier = Modifier.size(20.dp))
                            },
                            onClick = {
                              topOverflowOpen = false
                              val targets = selectedVideos
                              if (targets.isNotEmpty()) {
                                if (allSelectedFav) {
                                  targets.forEach { if (favoriteVideoPaths.contains(it.path)) viewModel.toggleVideoFavorite(it.path) }
                                  snackbarScope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.home_toast_removed_favorites))
                                  }
                                } else {
                                  targets.forEach { if (!favoriteVideoPaths.contains(it.path)) viewModel.toggleVideoFavorite(it.path) }
                                  snackbarScope.launch {
                                    snackbarHostState.showSnackbar(context.getString(R.string.home_toast_added_favorites))
                                  }
                                }
                              }
                              selection = selection.clear()
                            })
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.home_menu_hide_vault)) },
                            leadingIcon = {
                              Icon(
                                  imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_shield_lock),
                                  contentDescription = null,
                                  modifier = Modifier.size(20.dp))
                            },
                            onClick = {
                              topOverflowOpen = false
                              if (selectedVideos.isNotEmpty()) {
                                vaultHideTargets = selectedVideos
                              }
                            })
                        if (selection.isSingleSelection) {
                          val single = selectedVideos.firstOrNull()
                          if (single != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.home_menu_convert_mp3)) },
                                leadingIcon = {
                                  Icon(
                                      imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_file_music),
                                      contentDescription = null,
                                      modifier = Modifier.size(20.dp))
                                },
                                onClick = {
                                  topOverflowOpen = false
                                  selection = selection.clear()
                                  onOpenTool(ToolLaunchRequest.VideoToMp3(single))
                                })
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.home_menu_trim_video)) },
                                leadingIcon = {
                                  Icon(
                                      imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_scissors),
                                      contentDescription = null,
                                      modifier = Modifier.size(20.dp))
                                },
                                onClick = {
                                  topOverflowOpen = false
                                  selection = selection.clear()
                                  onOpenTool(ToolLaunchRequest.TrimVideo(single))
                                })
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.home_cd_details)) },
                                leadingIcon = {
                                  Icon(
                                      imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_info_circle),
                                      contentDescription = null,
                                      modifier = Modifier.size(20.dp))
                                },
                                onClick = {
                                  topOverflowOpen = false
                                  detailsVideo = single
                                })
                          }
                        }
                        DropdownMenuItem(
                            text = {
                              Text(
                                  if (allVisibleSelected) stringResource(R.string.home_menu_deselect_all)
                                  else stringResource(R.string.home_menu_select_all))
                            },
                            leadingIcon = {
                              Icon(
                                  painter = painterResource(id = R.drawable.ic_tabler_checkbox),
                                  contentDescription = null,
                                  modifier = Modifier.size(20.dp))
                            },
                            onClick = {
                              topOverflowOpen = false
                              selection =
                                  if (allVisibleSelected) selection.clear()
                                  else selection.selectAll(visibleVideosForSelection.map { it.path })
                            })
                      }
                }
              }
            }
      } else {

        if (isInsideFolder) {
          val folderName: String =
              folders.firstOrNull { it.path == currentFolderPath }?.name ?: stringResource(R.string.home_folder_fallback)
          val folderTotalSize = remember(folderVideos) { folderVideos.sumOf { it.size } }
          val iconTint = if (isDark) Color.White.copy(alpha = 0.92f) else colors.onSurface
          Row(
              modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 8.dp),
              verticalAlignment = Alignment.CenterVertically) {
            GlassCircleButton(
                backdrop = contentBackdrop,
                onClick = { selection = selection.clear(); viewModel.closeFolder() },
                contentDescription = "Back",
                size = 38.dp) {
              Icon(
                  imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_arrow_left),
                  contentDescription = null,
                  tint = iconTint,
                  modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                  text = folderName,
                  color = colors.onBackground,
                  fontSize = 18.sp,
                  fontWeight = FontWeight.Bold,
                  letterSpacing = (-0.2).sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis)
              Text(
                  text = stringResource(
                      R.string.home_meta_format,
                      pluralStringResource(R.plurals.home_videos_count, folderVideos.size, folderVideos.size),
                      viewModel.formatSize(folderTotalSize)),
                  color = colors.onSurfaceVariant.copy(alpha = 0.72f),
                  fontSize = 12.sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis)
            }
            Spacer(modifier = Modifier.width(8.dp))
            GlassActionGroupPill(backdrop = contentBackdrop) {
              if (folderVideos.isNotEmpty()) {
                IconButton(
                    onClick = {
                      val shuffled = folderVideos.shuffled()
                      onVideoClick(shuffled, 0)
                    },
                    modifier = Modifier.size(36.dp)) {
                  Icon(
                      painter = painterResource(id = R.drawable.ic_tabler_arrows_shuffle),
                      contentDescription = stringResource(R.string.home_shuffle),
                      tint = iconTint,
                      modifier = Modifier.size(19.dp))
                }
              }
              IconButton(
                  onClick = { showSortViewSheet = true },
                  modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_adjustments),
                    contentDescription = "Sort & View Options",
                    tint = iconTint,
                    modifier = Modifier.size(19.dp))
              }
              IconButton(
                  onClick = {
                    folderSearchPath = currentFolderPath
                    isVideoSearchOpen = true
                  },
                  modifier = Modifier.size(36.dp)) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_tabler_search),
                    contentDescription = "Search in folder",
                    tint = iconTint,
                    modifier = Modifier.size(19.dp))
              }
            }
          }
        } else {
        val totalVideoSize = remember(videos) { videos.sumOf { it.size } }
        val iconTint = if (isDark) Color.White.copy(alpha = 0.92f) else colors.onSurface
        val headerSubtitle = when (currentContentMode) {
          HomeContentMode.VIDEO -> if (videos.isNotEmpty()) {
            stringResource(
                R.string.home_meta_format,
                pluralStringResource(R.plurals.home_videos_count, videos.size, videos.size),
                viewModel.formatSize(totalVideoSize))
          } else null
          HomeContentMode.FOLDER -> if (folders.isNotEmpty()) {
            stringResource(R.string.home_stats_folders_videos, folders.size, videos.size)
          } else null
          HomeContentMode.FAVORITES -> if (recentVideos.isNotEmpty()) {
            pluralStringResource(R.plurals.home_videos_count, recentVideos.size, recentVideos.size)
          } else null
          HomeContentMode.PLAYLISTS -> if (videoPlaylists.isNotEmpty()) {
            pluralStringResource(R.plurals.home_stats_playlists, videoPlaylists.size, videoPlaylists.size)
          } else null
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
                text = when (currentContentMode) {
                  HomeContentMode.VIDEO -> stringResource(R.string.home_title_videos)
                  HomeContentMode.FOLDER -> stringResource(R.string.home_title_folders)
                  HomeContentMode.FAVORITES -> stringResource(R.string.home_title_recent)
                  HomeContentMode.PLAYLISTS -> stringResource(R.string.home_title_playlists)
                },
                color = colors.onBackground,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            if (headerSubtitle != null) {
              Text(
                  text = headerSubtitle,
                  color = colors.onSurfaceVariant.copy(alpha = 0.72f),
                  fontSize = 12.sp,
                  fontWeight = FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis)
            }
          }

          Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassActionGroupPill(backdrop = contentBackdrop) {
              IconButton(
                  onClick = {
                    if (currentContentMode == HomeContentMode.PLAYLISTS) {
                      isPlaylistSearchOpen = true
                    } else {
                      folderSearchPath = null
                      isVideoSearchOpen = true
                    }
                  },
                  modifier = Modifier.size(36.dp)) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_tabler_search),
                    contentDescription = "Search",
                    tint = iconTint,
                    modifier = Modifier.size(19.dp))
              }

              IconButton(
                  onClick = { showSortViewSheet = true },
                  modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_adjustments),
                    contentDescription = "Sort & View Options",
                    tint = iconTint,
                    modifier = Modifier.size(19.dp))
              }

              IconButton(
                  onClick = { showTelegramSheet = true },
                  modifier = Modifier.size(36.dp)) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_tabler_brand_telegram),
                    contentDescription = "Join VidMax on Telegram",
                    tint = iconTint,
                    modifier = Modifier.size(19.dp))
              }
            }

            GlassCircleButton(
                backdrop = contentBackdrop,
                onClick = onSettingsClick,
                contentDescription = "Settings",
                size = 40.dp) {
              Icon(
                  imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_settings),
                  contentDescription = null,
                  tint = iconTint,
                  modifier = Modifier.size(20.dp))
            }
          }
        }

        // 4-Segmented Liquid Glass Capsule Switcher
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.Center
        ) {
          BoxWithConstraints(
              modifier = Modifier
                  .fillMaxWidth()
                  .height(44.dp)
                  .shadow(
                      elevation = 8.dp,
                      shape = CircleShape,
                      ambientColor = Color.Black.copy(alpha = if (isDark) 0.24f else 0.08f),
                      spotColor = Color.Black.copy(alpha = if (isDark) 0.36f else 0.14f))
                  .clip(CircleShape)
                  .glassCapsuleBackdrop(
                      backdrop = contentBackdrop,
                      isDark = isDark,
                      fallbackColor = colors.surfaceContainer,
                      blurRadius = 22.dp,
                      stroke = if (isDark) GlassEdgeStrokes.CapsuleDark else GlassEdgeStrokes.CapsuleLight)
                  .padding(3.5.dp)) {
            val segmentWidth = maxWidth / 4f
            val indicatorOffset by animateDpAsState(
                targetValue = when (currentContentMode) {
                  HomeContentMode.VIDEO -> 0.dp
                  HomeContentMode.FOLDER -> segmentWidth
                  HomeContentMode.FAVORITES -> segmentWidth * 2
                  HomeContentMode.PLAYLISTS -> segmentWidth * 3
                },
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                ),
                label = "contentModeIndicator")

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(segmentWidth)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(
                        if (isDark) Color.White.copy(alpha = 0.16f)
                        else Color.White.copy(alpha = 0.80f))
                    .background(
                        Brush.verticalGradient(
                            colors = if (isDark) listOf(
                                Color.White.copy(alpha = 0.12f),
                                Color.Transparent,
                                Color.White.copy(alpha = 0.04f))
                            else listOf(
                                Color.White.copy(alpha = 0.45f),
                                Color.Transparent)))
                    .glassEdgeRim(
                        config = if (isDark) GlassEdgeStrokes.IndicatorDark else GlassEdgeStrokes.IndicatorLight,
                        isDark = isDark))

            Row(modifier = Modifier.fillMaxSize()) {
              HomeContentSegment(
                  label = stringResource(R.string.home_segment_video),
                  isActive = currentContentMode == HomeContentMode.VIDEO,
                  modifier = Modifier.weight(1f).fillMaxHeight(),
                  onClick = {
                    if (currentContentMode != HomeContentMode.VIDEO) {
                      currentContentMode = HomeContentMode.VIDEO
                      viewModel.closeFolder()
                      selection = selection.clear()
                      prefs.edit().putString("home_content_mode", HomeContentMode.VIDEO.name).apply()
                    }
                  }) { tint, scale ->
                Icon(painterResource(id = R.drawable.ic_video_library), contentDescription = null, tint = tint, modifier = Modifier.size(16.dp).scale(scale))
              }
              HomeContentSegment(
                  label = stringResource(R.string.home_segment_folder),
                  isActive = currentContentMode == HomeContentMode.FOLDER,
                  modifier = Modifier.weight(1f).fillMaxHeight(),
                  onClick = {
                    if (currentContentMode != HomeContentMode.FOLDER) {
                      currentContentMode = HomeContentMode.FOLDER
                      viewModel.closeFolder()
                      selection = selection.clear()
                      prefs.edit().putString("home_content_mode", HomeContentMode.FOLDER.name).apply()
                    }
                  }) { tint, scale ->
                Icon(painterResource(id = R.drawable.ic_tabler_folder), contentDescription = null, tint = tint, modifier = Modifier.size(16.dp).scale(scale))
              }
              HomeContentSegment(
                  label = stringResource(R.string.home_segment_recent),
                  isActive = currentContentMode == HomeContentMode.FAVORITES,
                  modifier = Modifier.weight(1f).fillMaxHeight(),
                  onClick = {
                    if (currentContentMode != HomeContentMode.FAVORITES) {
                      currentContentMode = HomeContentMode.FAVORITES
                      viewModel.closeFolder()
                      selection = selection.clear()
                      prefs.edit().putString("home_content_mode", HomeContentMode.FAVORITES.name).apply()
                    }
                  }) { tint, scale ->
                Icon(ImageVector.vectorResource(R.drawable.ic_tabler_history), contentDescription = null, tint = tint, modifier = Modifier.size(16.dp).scale(scale))
              }
              HomeContentSegment(
                  label = stringResource(R.string.home_segment_playlists),
                  isActive = currentContentMode == HomeContentMode.PLAYLISTS,
                  modifier = Modifier.weight(1f).fillMaxHeight(),
                  onClick = {
                    if (currentContentMode != HomeContentMode.PLAYLISTS) {
                      currentContentMode = HomeContentMode.PLAYLISTS
                      viewModel.closeFolder()
                      selection = selection.clear()
                      prefs.edit().putString("home_content_mode", HomeContentMode.PLAYLISTS.name).apply()
                    }
                  }) { tint, scale ->
                Icon(painterResource(id = R.drawable.ic_playlists_tab), contentDescription = null, tint = tint, modifier = Modifier.size(16.dp).scale(scale))
              }
            }
          }
        }

        // Quick Smart Filter & Shuffle Bar — hidden by default; pull down at top to reveal
        val showQuickFilterBar =
            currentContentMode == HomeContentMode.VIDEO &&
                !inSelectionMode &&
                videos.isNotEmpty() &&
                (isQuickFiltersRevealed || activeFilter != HomeVideoFilter.ALL)

        AnimatedVisibility(
            visible = showQuickFilterBar,
            enter = expandVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeIn(animationSpec = tween(220)),
            exit = shrinkVertically(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            ) + fadeOut(animationSpec = tween(180))
        ) {
          val filterChips = listOf(
              HomeVideoFilter.ALL to stringResource(R.string.home_filter_all),
              HomeVideoFilter.FAVORITES to (if (favoriteCount > 0) "${stringResource(R.string.home_filter_favorites)} ($favoriteCount)" else stringResource(R.string.home_filter_favorites)),
              HomeVideoFilter.NEW to (if (newCount > 0) "${stringResource(R.string.home_filter_new)} ($newCount)" else stringResource(R.string.home_filter_new)),
              HomeVideoFilter.HD_4K to stringResource(R.string.home_filter_hd),
              HomeVideoFilter.UNWATCHED to stringResource(R.string.home_filter_unwatched),
              HomeVideoFilter.LARGE to stringResource(R.string.home_filter_large),
          )
          LazyRow(
              modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically) {
            item(key = "shuffle_pill") {
              Row(
                  modifier = Modifier
                      .clip(CircleShape)
                      .glassCapsuleBackdrop(
                          backdrop = contentBackdrop,
                          isDark = isDark,
                          fallbackColor = colors.surfaceContainer,
                          blurRadius = 18.dp,
                          stroke = if (isDark) GlassEdgeStrokes.ControlDark else GlassEdgeStrokes.ControlLight)
                      .clickable {
                        val queue = displayedVideos.ifEmpty { videos }.shuffled()
                        if (queue.isNotEmpty()) onVideoClick(queue, 0)
                      }
                      .padding(horizontal = 12.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_tabler_arrows_shuffle),
                    contentDescription = null,
                    tint = if (isDark) Color.White.copy(alpha = 0.92f) else colors.onSurface,
                    modifier = Modifier.size(14.dp))
                Text(
                    text = stringResource(R.string.home_shuffle),
                    color = if (isDark) Color.White.copy(alpha = 0.92f) else colors.onSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1)
              }
            }
            items(filterChips, key = { it.first.name }) { (filter, label) ->
              val selected = activeFilter == filter
              Row(
                  modifier = Modifier
                      .clip(CircleShape)
                      .then(
                          if (selected) {
                            Modifier.background(if (isDark) Color.White else colors.onSurface)
                          } else {
                            Modifier.glassCapsuleBackdrop(
                                backdrop = contentBackdrop,
                                isDark = isDark,
                                fallbackColor = colors.surfaceContainer,
                                blurRadius = 18.dp,
                                stroke = if (isDark) GlassEdgeStrokes.ControlDark else GlassEdgeStrokes.ControlLight)
                          })
                      .clickable { activeFilter = filter }
                      .padding(horizontal = 12.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = label,
                    color = if (selected) {
                      if (isDark) Color(0xFF0E0E12) else colors.surface
                    } else {
                      if (isDark) Color.White.copy(alpha = 0.80f) else colors.onSurfaceVariant
                    },
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1)
              }
            }
          }
        }
        }
      }
          }
          Spacer(modifier = Modifier.height(14.dp))
        }
      }
    }

    SelectionBottomBar(
        visible = inSelectionMode,
        isSingleSelection = selection.isSingleSelection,
        onCopyClick = {
          pickerError = null
          folderPickerMode = "copy"
        },
        onMoveClick = {
          pickerError = null
          folderPickerMode = "move"
        },
        onRenameClick = {
          selectedVideos.firstOrNull()?.let {
            renameTarget = it
            renameError = null
          }
        },
        onAddToPlaylistClick = {
          if (selectedVideos.isNotEmpty()) showAddToPlaylistDialog = true
        },
        onHideToVaultClick = {
          if (selectedVideos.isNotEmpty()) vaultHideTargets = selectedVideos
        },
        onDeleteClick = { showDeleteConfirmDialog = true },
        backdrop = contentBackdrop,
        modifier = Modifier.align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = 92.dp))

    SnackbarHost(
        hostState = snackbarHostState,
        modifier = Modifier.align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(bottom = 160.dp))
  }

  BackHandler(enabled = inSelectionMode) {
    selection = selection.clear()
  }

  BackHandler(enabled = isVideoSearchOpen) {
    isVideoSearchOpen = false
    folderSearchPath = null
  }

  // ── Copy/Move destination picker (REX CopyPasteDialog destination role,
  // VidMax folder-list look). Batch ops verify every file, then scan once
  // and refresh; selection clears on success like REX onOperationComplete.
  folderPickerMode?.let { mode ->
    val isCopy = mode == "copy"
    FolderPickerDialog(
        title = if (isCopy) stringResource(R.string.home_copy_to_folder) else stringResource(R.string.home_move_to_folder),
        folders = folders,
        busy = pickerBusy,
        error = pickerError,
        emptyText = stringResource(R.string.home_no_folders),
        onFolderClick = { folder ->
          val targets = selectedVideos
          if (targets.isEmpty()) {
            folderPickerMode = null
            selection = selection.clear()
          } else {
            pickerBusy = true
            pickerError = null
            if (isCopy) {
              viewModel.copyVideosToFolder(targets, folder.path) { result ->
                pickerBusy = false
                result.onSuccess { r ->
                  folderPickerMode = null
                  selection = selection.clear()
                  val skipNote = if (r.skipped > 0) context.getString(R.string.home_copied_skipped_suffix, r.skipped) else ""
                  Toast.makeText(
                          context,
                          context.resources.getQuantityString(R.plurals.home_copied_count, r.newPaths.size, r.newPaths.size, skipNote),
                          Toast.LENGTH_SHORT)
                      .show()
                }.onFailure {
                  pickerError = it.message ?: context.getString(R.string.home_copy_failed)
                }
              }
            } else {
              viewModel.moveVideosToFolder(targets, folder.path) { result ->
                pickerBusy = false
                result.onSuccess { r ->
                  folderPickerMode = null
                  selection = selection.clear()
                  val skipNote = if (r.skipped > 0) context.getString(R.string.home_moved_already_suffix, r.skipped) else ""
                  Toast.makeText(
                          context,
                          context.resources.getQuantityString(R.plurals.home_moved_count, r.newPaths.size, r.newPaths.size, skipNote),
                          Toast.LENGTH_SHORT)
                      .show()
                }.onFailure {
                  pickerError = it.message ?: context.getString(R.string.home_move_failed)
                }
              }
            }
          }
        },
        onDismiss = {
          if (!pickerBusy) {
            folderPickerMode = null
            pickerError = null
          }
        })
  }

  // REX top-bar Info action: rich details for the single selected video.
  detailsVideo?.let { v ->
    VideoDetailsDialog(video = v, onDismiss = { detailsVideo = null })
  }

  VideoActionMenuHost(
      viewModel = viewModel,
      video = actionMenuVideo,
      onPlay = { video ->
        val sourceList =
            if (isInsideFolder) folderVideos
            else if (currentContentMode == HomeContentMode.FAVORITES) recentVideos
            else displayedVideos
        val idx = sourceList.indexOfFirst { it.path == video.path }.coerceAtLeast(0)
        if (sourceList.isNotEmpty()) onVideoClick(sourceList, idx)
        else onVideoClick(listOf(video), 0)
        actionMenuVideo = null
      },
      onDeleteRequest = {
        actionMenuVideo = null
        performDeleteRequest(it)
      },
      onDismiss = { actionMenuVideo = null },
      onHideToVault = { video -> vaultHideTargets = listOf(video) },
      onSendViaLocalSend = { video -> onOpenTool(ToolLaunchRequest.SendFiles(listOf(video))) },
      onConvertToMp3 = { video -> onOpenTool(ToolLaunchRequest.VideoToMp3(video)) },
      onTrimVideo = { video -> onOpenTool(ToolLaunchRequest.TrimVideo(video)) })

  VaultQuickHideHost(
      videos = vaultHideTargets,
      viewModel = viewModel,
      onCompleted = {
        vaultHideTargets = emptyList()
        selection = selection.clear()
      },
      onDismiss = { vaultHideTargets = emptyList() })

  if (isVideoSearchOpen) {
    SearchScreen(
        scope = SearchScope.VIDEOS,
        viewModel = viewModel,
        folderPath = folderSearchPath,
        onBack = {
          isVideoSearchOpen = false
          folderSearchPath = null
        },
        onPlayVideos = { videos, index -> onVideoClick(videos, index) },
        onDeleteVideo = { performDeleteRequest(it) })
  }

  if (isPlaylistSearchOpen) {
    SearchScreen(
        scope = SearchScope.PLAYLISTS,
        viewModel = viewModel,
        onBack = { isPlaylistSearchOpen = false },
        onOpenPlaylist = { entry ->
          isPlaylistSearchOpen = false
          viewModel.openVideoPlaylist(entry.playlist.id)
        })
  }

  BackHandler(enabled = isPlaylistSearchOpen) {
    isPlaylistSearchOpen = false
  }
}

/**
 * Modern "Continue Watching" card with blurred frame backdrop, crisp thumbnail
 * preview with circular play ring, remaining time readout, and bottom progress bar.
 */
@OptIn(ExperimentalGlideComposeApi::class)
@Composable
private fun ContinueWatchingPill(
    video: VideoItem,
    formatTime: (Long) -> String,
    visible: Boolean,
    onResume: () -> Unit,
    modifier: Modifier = Modifier,
    resumeTick: Int = 0
) {
  val context = LocalContext.current
  val watchedMs = remember(video.path, resumeTick) {
    context
        .getSharedPreferences("vidmax_settings", Context.MODE_PRIVATE)
        .getLong("resume_pos_${video.path}", 0L)
  }
  val safeDuration = video.duration.coerceAtLeast(0L)
  val progress =
      if (safeDuration > 0L) (watchedMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
      else 0f
  val remainingMs = (safeDuration - watchedMs).coerceAtLeast(0L)
  val timeSummary =
      if (watchedMs > 0L && remainingMs > 60_000L) {
        "${formatTime(watchedMs)} / ${formatTime(safeDuration)} • ${stringResource(R.string.home_time_left, formatTime(remainingMs))}"
      } else {
        "${formatTime(watchedMs)} / ${formatTime(safeDuration)}"
      }

  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val pressScale by
      animateFloatAsState(
          targetValue = if (pressed) 0.97f else 1f,
          animationSpec =
              spring(
                  dampingRatio = Spring.DampingRatioMediumBouncy,
                  stiffness = Spring.StiffnessMedium),
          label = "cwPressScale")

  AnimatedVisibility(
      visible = visible,
      enter = fadeIn(animationSpec = tween(300)) + expandVertically(
          animationSpec = spring(
              dampingRatio = Spring.DampingRatioLowBouncy,
              stiffness = Spring.StiffnessMediumLow)),
      exit = fadeOut(animationSpec = tween(250)) + shrinkVertically(
          animationSpec = spring(
              dampingRatio = Spring.DampingRatioNoBouncy,
              stiffness = Spring.StiffnessMediumLow)),
      modifier = modifier) {
    Box(
        modifier =
            Modifier.fillMaxWidth()
                .defaultMinSize(minHeight = 86.dp)
                .height(IntrinsicSize.Min)
                .scale(pressScale)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(
                    width = 0.75.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.22f),
                            Color.White.copy(alpha = 0.05f))),
                    shape = RoundedCornerShape(20.dp))
                .clickable(
                    interactionSource = interaction, indication = null, onClick = onResume),
        contentAlignment = Alignment.Center) {
          GlideImage(
              model = File(video.path),
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier.matchParentSize().blur(20.dp)) { requestBuilder ->
                requestBuilder.diskCacheStrategy(DiskCacheStrategy.ALL).override(600)
              }

          Box(
              modifier =
                  Modifier.matchParentSize()
                      .background(
                          Brush.verticalGradient(
                              listOf(
                                  Color.Black.copy(alpha = 0.36f),
                                  Color.Black.copy(alpha = 0.80f)))))

          Row(
              modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 15.dp),
              verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(width = 68.dp, height = 46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.Black.copy(alpha = 0.4f))
                        .border(0.6.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center) {
                  GlideImage(
                      model = File(video.path),
                      contentDescription = null,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize()) { requestBuilder ->
                        requestBuilder.diskCacheStrategy(DiskCacheStrategy.ALL).override(240)
                      }
                  Box(
                      modifier = Modifier
                          .fillMaxSize()
                          .background(Color.Black.copy(alpha = 0.35f)))
                  Box(modifier = Modifier.size(30.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = Color.White.copy(alpha = 0.35f),
                        strokeWidth = 2.5.dp,
                        strokeCap = StrokeCap.Round)
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp))
                  }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                      text = stringResource(R.string.home_continue_watching),
                      color = Color.White.copy(alpha = 0.78f),
                      fontSize = 10.sp,
                      lineHeight = 13.sp,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis)
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                      text = cleanVideoTitle(video.title),
                      color = Color.White,
                      fontSize = 14.sp,
                      lineHeight = 18.sp,
                      fontWeight = FontWeight.SemiBold,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis)
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                      text = timeSummary,
                      color = Color.White.copy(alpha = 0.72f),
                      fontSize = 10.5.sp,
                      lineHeight = 14.sp,
                      fontWeight = FontWeight.Medium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = onResume,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.height(34.dp),
                    contentPadding = PaddingValues(horizontal = 13.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.94f),
                            contentColor = Color(0xFF0E0E12))) {
                      Icon(
                          imageVector = Icons.Rounded.PlayArrow,
                          contentDescription = null,
                          modifier = Modifier.size(15.dp))
                      Spacer(modifier = Modifier.width(3.dp))
                      Text(
                          text = stringResource(R.string.home_resume),
                          fontSize = 12.sp,
                          fontWeight = FontWeight.SemiBold)
                    }
              }

          LinearProgressIndicator(
              progress = { progress },
              modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.5.dp),
              color = Color.White.copy(alpha = 0.90f),
              trackColor = Color.White.copy(alpha = 0.16f),
              strokeCap = StrokeCap.Square)
        }
  }
}

/** Strips the file extension and common release/size suffixes for display. */
private fun cleanVideoTitle(raw: String): String {
  var cleaned = raw
  cleaned = cleaned.replace(Regex("\\.[A-Za-z0-9]{2,5}$"), "") // .mp4 / .mkv
  cleaned = cleaned.replace(Regex("\\[[^\\]]*\\]"), " ") // [1080p]
  cleaned = cleaned.replace(Regex("\\([^)]*\\)"), " ") // (HD)
  cleaned = cleaned.replace(Regex("(?i)[ _.-]v\\d+\\b"), " ") // _v2
  cleaned =
      cleaned.replace(
          Regex(
              "(?i)\\b(1080p|720p|480p|360p|2160p|4k|hdr|h264|x264|x265|hevc|aac|bluray|webrip|web-dl)\\b"),
          " ")
  cleaned = cleaned.replace(Regex("[ _.-]{2,}"), " ")
  cleaned = cleaned.replace(Regex("^[ _.-]+|[ _.-]+$"), "")
  return cleaned.ifBlank { raw }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalGlideComposeApi::class)
@Composable
fun PremiumVideoListCard(
    video: VideoItem,
    duration: String,
    size: String,
    resolution: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    isFavorite: Boolean = false,
    watchedProgress: Float = 0f,
    isNew: Boolean = false,
    onMoreClick: (() -> Unit)? = null
) {
  val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val folderName = File(video.path).parentFile?.name ?: stringResource(R.string.home_unknown_folder)
  val (resBg, resFg) = resolutionBadgeColors(
      resolution = resolution,
      primary = MaterialTheme.colorScheme.primary,
      onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant)

  Row(
      modifier =
          Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(16.dp))
              .background(
                  if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
                  else if (isDark) Color.White.copy(alpha = 0.045f)
                  else MaterialTheme.colorScheme.surfaceContainerLow)
              .border(
                  width = if (isSelected) 1.5.dp else 0.6.dp,
                  color = if (isSelected) MaterialTheme.colorScheme.primary
                  else if (isDark) Color.White.copy(alpha = 0.08f)
                  else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.20f),
                  shape = RoundedCornerShape(16.dp))
              .combinedClickable(onClick = onClick, onLongClick = onLongClick)
              .padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = if (onMoreClick != null && !isSelected) 4.dp else 10.dp),
      verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier =
                Modifier.size(width = 122.dp, height = 69.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .border(
                        width = 0.5.dp,
                        color = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f),
                        shape = RoundedCornerShape(12.dp))) {
              GlideImage(
                  model = File(video.path),
                  contentDescription = "Thumbnail",
                  contentScale = ContentScale.Crop,
                  modifier = Modifier.fillMaxSize()
              ) { requestBuilder ->
                  requestBuilder
                      .diskCacheStrategy(DiskCacheStrategy.ALL)
                      .override(300)
              }

              if (isFavorite || isNew) {
                Row(
                    modifier = Modifier.align(Alignment.TopStart).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                  if (isFavorite) {
                    Box(
                        modifier = Modifier
                            .size(17.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f)),
                        contentAlignment = Alignment.Center) {
                      Icon(
                          imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_heart_filled),
                          contentDescription = null,
                          tint = Color(0xFFF43F5E),
                          modifier = Modifier.size(10.dp))
                    }
                  }
                  if (isNew) {
                    Text(
                        text = stringResource(R.string.home_badge_new),
                        color = Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xFF22C55E))
                            .padding(horizontal = 4.dp, vertical = 1.dp))
                  }
                }
              }

              Text(
                  text = duration,
                  color = Color.White,
                  fontSize = 9.sp,
                  fontWeight = FontWeight.Bold,
                  modifier =
                      Modifier.align(Alignment.BottomEnd)
                          .padding(bottom = if (watchedProgress > 0.01f) 6.dp else 4.dp, end = 4.dp)
                          .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
                          .border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                          .padding(horizontal = 5.dp, vertical = 1.5.dp))

              if (watchedProgress > 0.01f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.25f))) {
                  Box(
                      modifier = Modifier
                          .fillMaxHeight()
                          .fillMaxWidth(watchedProgress.coerceIn(0f, 1f))
                          .background(MaterialTheme.colorScheme.primary))
                }
              }
            }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
          Text(
              text = video.title,
              color = MaterialTheme.colorScheme.onSurface,
              fontSize = 14.5.sp,
              lineHeight = 18.sp,
              letterSpacing = (-0.1).sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis)

          Spacer(modifier = Modifier.height(6.dp))

          Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier =
                    Modifier.background(color = resBg, shape = RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)) {
                  Text(
                      text = resolution,
                      color = resFg,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.Bold)
                }

            Spacer(modifier = Modifier.width(8.dp))

            Text(
                text = stringResource(R.string.home_meta_format, size, folderName),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis)
          }
        }

        if (isSelected) {
          Box(
              modifier = Modifier
                  .padding(start = 6.dp)
                  .size(22.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.primary),
              contentAlignment = Alignment.Center) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check),
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(14.dp))
          }
        } else if (onMoreClick != null) {
          IconButton(
              onClick = onMoreClick,
              modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_dots_vertical),
                contentDescription = stringResource(R.string.home_cd_more_options),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                modifier = Modifier.size(18.dp))
          }
        }
      }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalGlideComposeApi::class)
@Composable
fun CustomVideoGridCard(
    video: VideoItem,
    duration: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    isFavorite: Boolean = false,
    watchedProgress: Float = 0f,
    isNew: Boolean = false,
    onMoreClick: (() -> Unit)? = null
) {
  val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  Card(
      modifier =
          Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(16.dp))
              .combinedClickable(onClick = onClick, onLongClick = onLongClick)
              .border(
                  width = if (isSelected) 1.5.dp else 0.6.dp,
                  color = if (isSelected) MaterialTheme.colorScheme.primary
                  else if (isDark) Color.White.copy(alpha = 0.08f)
                  else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.20f),
                  shape = RoundedCornerShape(16.dp)),
      shape = RoundedCornerShape(16.dp),
      colors =
          CardDefaults.cardColors(
              containerColor =
                  if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
                  else if (isDark) Color.White.copy(alpha = 0.045f)
                  else MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column {
          Box(
              modifier = Modifier
                  .fillMaxWidth()
                  .aspectRatio(16f / 9f)
                  .background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            GlideImage(
                model = File(video.path),
                contentDescription = "Thumbnail",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            ) { requestBuilder ->
                requestBuilder
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .override(400)
            }

            if (isFavorite || isNew) {
              Row(
                  modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                  horizontalArrangement = Arrangement.spacedBy(4.dp),
                  verticalAlignment = Alignment.CenterVertically) {
                if (isFavorite) {
                  Box(
                      modifier = Modifier
                          .size(19.dp)
                          .clip(CircleShape)
                          .background(Color.Black.copy(alpha = 0.65f)),
                      contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_heart_filled),
                        contentDescription = null,
                        tint = Color(0xFFF43F5E),
                        modifier = Modifier.size(11.dp))
                  }
                }
                if (isNew) {
                  Text(
                      text = stringResource(R.string.home_badge_new),
                      color = Color.White,
                      fontSize = 8.sp,
                      fontWeight = FontWeight.ExtraBold,
                      modifier = Modifier
                          .clip(RoundedCornerShape(4.dp))
                          .background(MaterialTheme.colorScheme.primary)
                          .padding(horizontal = 4.dp, vertical = 1.dp))
                }
              }
            }

            Text(
                text = duration,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier =
                    Modifier.align(Alignment.BottomEnd)
                        .padding(bottom = if (watchedProgress > 0.01f) 7.dp else 6.dp, end = 6.dp)
                        .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp))

            if (watchedProgress > 0.01f) {
              Box(
                  modifier = Modifier
                      .align(Alignment.BottomStart)
                      .fillMaxWidth()
                      .height(3.dp)
                      .background(Color.White.copy(alpha = 0.25f))) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(watchedProgress.coerceIn(0f, 1f))
                        .background(MaterialTheme.colorScheme.primary))
              }
            }

            if (isSelected) {
              Box(
                  modifier =
                      Modifier.fillMaxSize()
                          .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)))
              Box(
                  modifier = Modifier
                      .align(Alignment.TopEnd)
                      .padding(6.dp)
                      .size(22.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.primary),
                  contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check),
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp))
              }
            }
          }

          Row(
              modifier = Modifier
                  .fillMaxWidth()
                  .padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = if (onMoreClick != null && !isSelected) 2.dp else 10.dp),
              verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = video.title,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                lineHeight = 16.sp,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f))
            if (onMoreClick != null && !isSelected) {
              IconButton(
                  onClick = onMoreClick,
                  modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_dots_vertical),
                    contentDescription = stringResource(R.string.home_cd_more_options),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalGlideComposeApi::class)
@Composable
fun CustomVideoLargeCard(
    video: VideoItem,
    duration: String,
    size: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    isFavorite: Boolean = false,
    watchedProgress: Float = 0f,
    isNew: Boolean = false,
    onMoreClick: (() -> Unit)? = null
) {
  val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val folderName = File(video.path).parentFile?.name ?: stringResource(R.string.home_unknown_folder)

  Card(
      modifier =
          Modifier.fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .combinedClickable(onClick = onClick, onLongClick = onLongClick)
              .border(
                  width = if (isSelected) 1.5.dp else 0.6.dp,
                  color = if (isSelected) MaterialTheme.colorScheme.primary
                  else if (isDark) Color.White.copy(alpha = 0.08f)
                  else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.20f),
                  shape = RoundedCornerShape(18.dp)),
      shape = RoundedCornerShape(18.dp),
      colors = CardDefaults.cardColors(
          containerColor =
              if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)
              else if (isDark) Color.White.copy(alpha = 0.045f)
              else MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column {
          Box(
              modifier = Modifier
                  .fillMaxWidth()
                  .aspectRatio(16f / 9f)
                  .background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
            GlideImage(
                model = File(video.path),
                contentDescription = "Thumbnail",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            ) { requestBuilder ->
                requestBuilder
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .override(600)
            }

            if (isFavorite || isNew) {
              Row(
                  modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                  verticalAlignment = Alignment.CenterVertically) {
                if (isFavorite) {
                  Box(
                      modifier = Modifier
                          .size(24.dp)
                          .clip(CircleShape)
                          .background(Color.Black.copy(alpha = 0.65f)),
                      contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_heart_filled),
                        contentDescription = null,
                        tint = Color(0xFFF43F5E),
                        modifier = Modifier.size(13.dp))
                  }
                }
                if (isNew) {
                  Text(
                      text = stringResource(R.string.home_badge_new),
                      color = Color.White,
                      fontSize = 10.sp,
                      fontWeight = FontWeight.ExtraBold,
                      modifier = Modifier
                          .clip(RoundedCornerShape(6.dp))
                          .background(Color(0xFF22C55E))
                          .padding(horizontal = 6.dp, vertical = 2.dp))
                }
              }
            }

            if (watchedProgress > 0.01f) {
              Box(
                  modifier = Modifier
                      .align(Alignment.BottomStart)
                      .fillMaxWidth()
                      .height(3.5.dp)
                      .background(Color.White.copy(alpha = 0.25f))) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(watchedProgress.coerceIn(0f, 1f))
                        .background(MaterialTheme.colorScheme.primary))
              }
            }

            if (isSelected) {
              Box(
                  modifier =
                      Modifier.fillMaxSize()
                          .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)))
              Box(
                  modifier = Modifier
                      .align(Alignment.TopEnd)
                      .padding(12.dp)
                      .size(26.dp)
                      .clip(CircleShape)
                      .background(MaterialTheme.colorScheme.primary),
                  contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check),
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(16.dp))
              }
            }
          }

          Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                      text = video.title,
                      fontWeight = FontWeight.Bold,
                      fontSize = 16.sp,
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis)
                  Spacer(modifier = Modifier.height(4.dp))
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier =
                            Modifier.background(
                                    MaterialTheme.colorScheme.primaryContainer,
                                    RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)) {
                          Text(
                              text = duration,
                              color = MaterialTheme.colorScheme.onPrimaryContainer,
                              fontSize = 11.sp,
                              fontWeight = FontWeight.Bold)
                        }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.home_meta_format, size, folderName),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                  }
                }

                if (onMoreClick != null && !isSelected) {
                  IconButton(
                      onClick = onMoreClick,
                      modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_dots_vertical),
                        contentDescription = stringResource(R.string.home_cd_more_options),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp))
                  }
                }

                Spacer(modifier = Modifier.width(4.dp))

                Box(
                    modifier =
                        Modifier.size(42.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center) {
                      Icon(
                          imageVector = Icons.Rounded.PlayArrow,
                          contentDescription = null,
                          tint = MaterialTheme.colorScheme.onPrimary,
                          modifier = Modifier.size(22.dp))
                    }
              }
        }
      }
}

fun getVideoUriFromPathForMulti(context: Context, path: String): Uri? {
  val cursor =
      context.contentResolver.query(
          MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
          arrayOf(MediaStore.Video.Media._ID),
          MediaStore.Video.Media.DATA + "=?",
          arrayOf(path),
          null)
  return cursor?.use {
    if (it.moveToFirst()) {
      val id = it.getLong(it.getColumnIndexOrThrow(MediaStore.Video.Media._ID))
      ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
    } else null
  }
}

@Composable
fun HomeContentSegment(
    label: String,
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable (Color, Float) -> Unit
) {
  val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val contentColor by
      animateColorAsState(
          targetValue =
              if (isActive) {
                if (isDark) Color.White else MaterialTheme.colorScheme.onSurface
              } else {
                if (isDark) Color.White.copy(alpha = 0.60f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
              },
          animationSpec = tween(200),
          label = "homeSegmentColor")

  val iconScale by animateFloatAsState(
      targetValue = if (isActive) 1.08f else 1.0f,
      animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
      label = "homeSegmentScale")

  Row(
      modifier =
          modifier.clip(RoundedCornerShape(50)).clickable(onClick = onClick),
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically) {
        icon(contentColor, iconScale)
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            color = contentColor,
            fontSize = 12.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis)
      }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun HomeFolderListCard(folder: FolderItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  Surface(
      onClick = onClick,
      modifier = modifier
          .fillMaxWidth()
          .heightIn(min = 72.dp, max = 78.dp),
      shape = RoundedCornerShape(16.dp),
      color = if (isDark) Color.White.copy(alpha = 0.045f) else MaterialTheme.colorScheme.surfaceContainerLow,
      border = BorderStroke(
          0.6.dp,
          if (isDark) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.20f))) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
          Box(
              modifier =
                  Modifier.size(width = 60.dp, height = 46.dp)
                      .clip(RoundedCornerShape(12.dp))
                      .background(
                          MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
              contentAlignment = Alignment.Center) {
                if (folder.firstVideoPath.isNotEmpty()) {
                  GlideImage(
                      model = File(folder.firstVideoPath),
                      contentDescription = null,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize()) { requestBuilder ->
                    requestBuilder
                        .diskCacheStrategy(DiskCacheStrategy.ALL)
                        .override(200)
                  }
                  Box(
                      modifier = Modifier
                          .align(Alignment.BottomEnd)
                          .padding(3.dp)
                          .size(16.dp)
                          .clip(CircleShape)
                          .background(Color.Black.copy(alpha = 0.65f)),
                      contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_folder),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(10.dp))
                  }
                } else {
                  Icon(
                      imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_folder),
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(24.dp))
                }
              }

          Spacer(modifier = Modifier.width(12.dp))

          Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleMedium,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis)

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = folderMetaLabel(folder),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                    .padding(horizontal = 8.dp, vertical = 2.dp))
          }

          Spacer(modifier = Modifier.width(8.dp))

          Icon(
              imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_chevron_right),
              contentDescription = "Open folder",
              tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
              modifier = Modifier.size(22.dp))
        }
  }
}

@Composable
private fun folderMetaLabel(folder: FolderItem): String {
  val count = pluralStringResource(R.plurals.home_videos_count, folder.videoCount, folder.videoCount)
  val size = formatCompactSize(folder.totalSize)
  return if (size.isNotEmpty()) stringResource(R.string.home_meta_format, count, size) else count
}

private fun formatCompactSize(bytes: Long): String {
  if (bytes <= 0) return ""
  return when {
    bytes >= 1_073_741_824L -> "%.1f GB".format(bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> "%.1f MB".format(bytes / 1_048_576.0)
    bytes >= 1_024L -> "%d KB".format(bytes / 1_024)
    else -> "$bytes B"
  }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun HomeFolderGridCard(folder: FolderItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  Card(
      onClick = onClick,
      modifier = modifier.fillMaxWidth(),
      shape = RoundedCornerShape(16.dp),
      colors =
          CardDefaults.cardColors(
              containerColor = if (isDark) Color.White.copy(alpha = 0.045f) else MaterialTheme.colorScheme.surfaceContainerLow),
      border = BorderStroke(
          0.6.dp,
          if (isDark) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.20f))) {
        Column {
          Box(
              modifier = Modifier
                  .fillMaxWidth()
                  .aspectRatio(16f / 9f)
                  .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
              contentAlignment = Alignment.Center) {
                if (folder.firstVideoPath.isNotEmpty()) {
                  GlideImage(
                      model = File(folder.firstVideoPath),
                      contentDescription = null,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize()) { requestBuilder ->
                        requestBuilder
                            .diskCacheStrategy(DiskCacheStrategy.ALL)
                            .override(400)
                      }
                } else {
                  Box(
                      modifier =
                          Modifier.size(52.dp)
                              .clip(RoundedCornerShape(14.dp))
                              .background(
                                  MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                      contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_folder),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp))
                      }
                }
                if (folder.firstVideoPath.isNotEmpty()) {
                  Surface(
                      shape = RoundedCornerShape(50),
                      color = Color.Black.copy(alpha = 0.55f),
                      modifier = Modifier.align(Alignment.TopStart).padding(8.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                      Icon(
                          imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_folder),
                          contentDescription = null,
                          tint = Color.White,
                          modifier = Modifier.size(14.dp))
                      Spacer(modifier = Modifier.width(4.dp))
                      Text(
                          text = "${folder.videoCount}",
                          color = Color.White,
                          fontSize = 11.sp,
                          fontWeight = FontWeight.Bold)
                    }
                  }
                }
              }

          Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = folderMetaLabel(folder),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis)
          }
        }
      }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun HomeFolderLargeCard(folder: FolderItem, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  Card(
      onClick = onClick,
      modifier = modifier.fillMaxWidth(),
      shape = RoundedCornerShape(20.dp),
      colors =
          CardDefaults.cardColors(
              containerColor = if (isDark) Color.White.copy(alpha = 0.045f) else MaterialTheme.colorScheme.surfaceContainerLow),
      border = BorderStroke(
          0.6.dp,
          if (isDark) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.20f))) {
        Column(modifier = Modifier.padding(12.dp)) {
          Box(
              modifier = Modifier
                  .fillMaxWidth()
                  .aspectRatio(16f / 9f)
                  .clip(RoundedCornerShape(14.dp))
                  .background(
                      Brush.verticalGradient(
                          0f to MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                          1f to MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f))),
              contentAlignment = Alignment.Center) {
                if (folder.firstVideoPath.isNotEmpty()) {
                  GlideImage(
                      model = File(folder.firstVideoPath),
                      contentDescription = null,
                      contentScale = ContentScale.Crop,
                      modifier = Modifier.fillMaxSize()) { requestBuilder ->
                        requestBuilder
                            .diskCacheStrategy(DiskCacheStrategy.ALL)
                            .override(600)
                      }
                  Box(
                      modifier = Modifier.fillMaxSize().background(
                          Brush.verticalGradient(
                              0f to Color.Transparent,
                              1f to Color.Black.copy(alpha = 0.45f))))
                } else {
                  Box(
                      modifier =
                          Modifier.size(64.dp)
                              .clip(RoundedCornerShape(16.dp))
                              .background(
                                  MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                      contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_folders),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp))
                      }
                }
              }

          Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                      text = folder.name,
                      style = MaterialTheme.typography.titleMedium,
                      fontSize = 16.sp,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis)
                  Spacer(modifier = Modifier.height(6.dp))
                  Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val countLabel =
                        pluralStringResource(R.plurals.home_videos_count, folder.videoCount, folder.videoCount)
                    MetaChip(text = countLabel, highlighted = true)
                    val sizeLabel = formatCompactSize(folder.totalSize)
                    if (sizeLabel.isNotEmpty()) MetaChip(text = sizeLabel)
                  }
                }

                Spacer(modifier = Modifier.width(12.dp))

                FilledTonalIconButton(
                    onClick = onClick,
                    modifier = Modifier.size(48.dp),
                    colors =
                        IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary)) {
                  Icon(
                      imageVector = Icons.Default.PlayArrow,
                      contentDescription = "Open folder",
                      modifier = Modifier.size(24.dp))
                }
              }
        }
      }
}

