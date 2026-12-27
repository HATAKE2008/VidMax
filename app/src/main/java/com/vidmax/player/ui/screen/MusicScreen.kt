package com.vidmax.player.ui.screen

import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.signature.ObjectKey
import com.vidmax.player.R
import com.vidmax.player.data.model.AudioItem
import com.vidmax.player.ui.components.GlassActionGroupPill
import com.vidmax.player.ui.components.GlassCircleButton
import com.vidmax.player.ui.components.GlassEdgeStrokes
import com.vidmax.player.ui.components.GlassTopScrim
import com.vidmax.player.ui.components.PrismalLiquidSegmentedBar
import com.vidmax.player.ui.components.glassBackdropSource
import com.vidmax.player.ui.components.glassSurfaceBackdrop
import com.vidmax.player.ui.components.rememberGlassBackdrop
import com.vidmax.player.utils.OfflineArtworkManager
import com.vidmax.player.viewmodel.LibraryViewModel
import java.io.File
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

enum class OfflineAudioSort {
  NEWEST,
  TITLE,
  ARTIST,
  DURATION,
  SIZE
}

// Playlist Data Model
data class VidMaxPlaylist(val name: String, val paths: List<String>)

fun loadPlaylists(context: Context): List<VidMaxPlaylist> {
  val prefs = context.getSharedPreferences("VidMaxPlaylists", Context.MODE_PRIVATE)
  val jsonString = prefs.getString("playlists_data", "[]") ?: "[]"
  return try {
    val jsonArray = JSONArray(jsonString)
    List(jsonArray.length()) { i ->
      val jsonObj = jsonArray.getJSONObject(i)
      val name = jsonObj.getString("name")
      val pathsArray = jsonObj.getJSONArray("paths")
      val paths = List(pathsArray.length()) { j -> pathsArray.getString(j) }
      VidMaxPlaylist(name, paths)
    }
  } catch (e: Exception) {
    e.printStackTrace()
    emptyList()
  }
}

fun savePlaylists(context: Context, playlists: List<VidMaxPlaylist>) {
  val prefs = context.getSharedPreferences("VidMaxPlaylists", Context.MODE_PRIVATE)
  val jsonArray = JSONArray()
  for (playlist in playlists) {
    val jsonObj = JSONObject()
    jsonObj.put("name", playlist.name)
    val pathsArray = JSONArray()
    for (path in playlist.paths) {
      pathsArray.put(path)
    }
    jsonObj.put("paths", pathsArray)
    jsonArray.put(jsonObj)
  }
  prefs.edit().putString("playlists_data", jsonArray.toString()).apply()
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MusicScreen(
    viewModel: LibraryViewModel,
    onSettingsClick: () -> Unit,
    onAudioClick: (List<AudioItem>, Int) -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenMyMix: () -> Unit
) {
  val context = LocalContext.current
  val prefs = remember { context.getSharedPreferences("vidmax_settings", Context.MODE_PRIVATE) }
  val audioList by viewModel.filteredAudio.collectAsState()

  val currentlyPlayingPath by viewModel.recentlyPlayedPath.collectAsState()
  val isAudioPlaying by viewModel.isAudioPlaying.collectAsState()
  val favoritePaths by viewModel.favoriteAudioPaths.collectAsState()

  // Refresh immediately on enter and whenever returning to foreground
  LaunchedEffect(Unit) {
    viewModel.refreshAudio()
  }
  val hostActivity = remember(context) { context as? ComponentActivity }
  DisposableEffect(hostActivity) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.refreshAudio()
      }
    }
    hostActivity?.lifecycle?.addObserver(observer)
    onDispose { hostActivity?.lifecycle?.removeObserver(observer) }
  }

  var isRefreshing by remember { mutableStateOf(false) }
  LaunchedEffect(isRefreshing) {
    if (isRefreshing) {
      viewModel.refreshAudio()
      delay(650)
      isRefreshing = false
    }
  }

  var selectedAudioIds by remember { mutableStateOf(emptySet<Long>()) }
  var pendingDeleteIds by remember { mutableStateOf<Set<Long>?>(null) }
  var showDeleteConfirmDialog by remember { mutableStateOf(false) }
  var pendingPlaylistAudio by remember { mutableStateOf<AudioItem?>(null) }
  var actionMenuAudio by remember { mutableStateOf<AudioItem?>(null) }
  var infoAudio by remember { mutableStateOf<AudioItem?>(null) }

  val inSelectionMode = selectedAudioIds.isNotEmpty()
  var isMusicSearchOpen by rememberSaveable { mutableStateOf(false) }

  var currentTab by rememberSaveable { mutableStateOf("Songs") }
  var sortMenuExpanded by remember { mutableStateOf(false) }
  var sortOrder by remember {
    val saved = prefs.getString("offline_audio_sort", OfflineAudioSort.NEWEST.name)
    mutableStateOf(
        runCatching { OfflineAudioSort.valueOf(saved ?: OfflineAudioSort.NEWEST.name) }
            .getOrDefault(OfflineAudioSort.NEWEST))
  }

  var userPlaylists by remember { mutableStateOf(loadPlaylists(context)) }
  var activePlaylist by remember { mutableStateOf<VidMaxPlaylist?>(null) }
  var showCreatePlaylistDialog by remember { mutableStateOf(false) }
  var showAddToPlaylistDialog by remember { mutableStateOf(false) }
  var newPlaylistName by remember { mutableStateOf("") }
  var playlistToDelete by remember { mutableStateOf<VidMaxPlaylist?>(null) }

  var activeAlbumName by remember { mutableStateOf<String?>(null) }
  val unknownAlbum = stringResource(R.string.msc_unknown_album)
  val albumsMap = remember(audioList, unknownAlbum) {
    audioList.groupBy { audio ->
      runCatching { File(audio.path).parentFile?.name }.getOrNull().takeUnless { it.isNullOrBlank() } ?: unknownAlbum
    }
  }

  var activeFolderPath by remember { mutableStateOf<String?>(null) }
  val unknownFolder = stringResource(R.string.msc_unknown_folder)
  val foldersMap = remember(audioList, unknownFolder) {
    audioList.groupBy { audio ->
      runCatching { File(audio.path).parentFile?.absolutePath }.getOrNull().takeUnless { it.isNullOrBlank() } ?: unknownFolder
    }
  }
  val activeFolderLabel = remember(activeFolderPath, unknownFolder) {
    activeFolderPath?.let { path ->
      runCatching { File(path).name }.getOrNull().takeUnless { it.isNullOrBlank() } ?: path
    } ?: unknownFolder
  }

  val listState = rememberLazyListState()

  val rawDisplayedList = remember(
      currentTab,
      audioList,
      favoritePaths,
      activePlaylist,
      activeAlbumName,
      activeFolderPath,
      albumsMap,
      foldersMap
  ) {
    when {
      currentTab == "Songs" -> audioList
      currentTab == "Favorites" -> audioList.filter { it.path in favoritePaths }
      currentTab == "Playlists" && activePlaylist != null -> {
        val paths = activePlaylist!!.paths.toSet()
        audioList.filter { it.path in paths }
      }
      currentTab == "Albums" && activeAlbumName != null -> albumsMap[activeAlbumName] ?: emptyList()
      currentTab == "Folders" && activeFolderPath != null -> foldersMap[activeFolderPath] ?: emptyList()
      else -> emptyList()
    }
  }

  val displayedList = remember(rawDisplayedList, sortOrder) {
    when (sortOrder) {
      OfflineAudioSort.NEWEST -> rawDisplayedList.sortedByDescending { it.dateAdded }
      OfflineAudioSort.TITLE -> rawDisplayedList.sortedBy { it.title.lowercase() }
      OfflineAudioSort.ARTIST -> rawDisplayedList.sortedBy { it.artist.lowercase() }
      OfflineAudioSort.DURATION -> rawDisplayedList.sortedByDescending { it.duration }
      OfflineAudioSort.SIZE -> rawDisplayedList.sortedByDescending { it.size }
    }
  }

  BackHandler(
      enabled = inSelectionMode ||
          isMusicSearchOpen ||
          activePlaylist != null ||
          activeFolderPath != null ||
          activeAlbumName != null
  ) {
    when {
      inSelectionMode -> selectedAudioIds = emptySet()
      isMusicSearchOpen -> isMusicSearchOpen = false
      activePlaylist != null -> activePlaylist = null
      activeFolderPath != null -> activeFolderPath = null
      activeAlbumName != null -> activeAlbumName = null
    }
  }

  val deleteLauncher = rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartIntentSenderForResult()
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      Toast.makeText(context, context.getString(R.string.msc_toast_deleted_success), Toast.LENGTH_SHORT).show()
      selectedAudioIds = emptySet()
      pendingDeleteIds = null
      viewModel.refreshAudio()
    } else {
      Toast.makeText(context, context.getString(R.string.msc_toast_delete_cancelled), Toast.LENGTH_SHORT).show()
      pendingDeleteIds = null
    }
  }

  // --- DIALOGS & SHEETS ---
  val effectiveDeleteIds = pendingDeleteIds ?: selectedAudioIds
  if (showDeleteConfirmDialog && effectiveDeleteIds.isNotEmpty()) {
    AlertDialog(
        onDismissRequest = {
          showDeleteConfirmDialog = false
          pendingDeleteIds = null
        },
        title = { Text(text = stringResource(R.string.msc_dialog_delete_audios_title), fontWeight = FontWeight.Bold) },
        text = {
          Text(stringResource(R.string.msc_dialog_delete_audios_msg, effectiveDeleteIds.size))
        },
        confirmButton = {
          TextButton(
              onClick = {
                val idsToDelete = effectiveDeleteIds
                showDeleteConfirmDialog = false
                pendingDeleteIds = null
                val urisToDelete = idsToDelete.mapNotNull { id ->
                  audioList.find { it.id == id }?.path?.let { getAudioUriFromPathForMulti(context, it) }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && urisToDelete.isNotEmpty()) {
                  val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, urisToDelete)
                  deleteLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
                } else {
                  var deletedCount = 0
                  idsToDelete.forEach { id ->
                    val path = audioList.find { it.id == id }?.path ?: return@forEach
                    val file = File(path)
                    if (file.exists() && file.delete()) {
                      deletedCount++
                    } else {
                      getAudioUriFromPathForMulti(context, path)?.let { uri ->
                        if (context.contentResolver.delete(uri, null, null) > 0) deletedCount++
                      }
                    }
                  }
                  Toast.makeText(context, context.resources.getQuantityString(R.plurals.msc_audios_deleted, deletedCount, deletedCount), Toast.LENGTH_SHORT).show()
                  selectedAudioIds = emptySet()
                  viewModel.refreshAudio()
                }
              }) {
            Text(stringResource(R.string.msc_action_delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = {
            showDeleteConfirmDialog = false
            pendingDeleteIds = null
          }) {
            Text(stringResource(R.string.msc_action_cancel), color = MaterialTheme.colorScheme.onSurface)
          }
        })
  }

  if (playlistToDelete != null) {
    AlertDialog(
        onDismissRequest = { playlistToDelete = null },
        title = { Text(stringResource(R.string.msc_dialog_delete_playlist_title), fontWeight = FontWeight.Bold) },
        text = { Text(stringResource(R.string.msc_dialog_delete_playlist_msg, playlistToDelete?.name.orEmpty())) },
        confirmButton = {
          TextButton(
              onClick = {
                val updatedPlaylists = userPlaylists.toMutableList().apply { remove(playlistToDelete) }
                userPlaylists = updatedPlaylists
                savePlaylists(context, updatedPlaylists)
                playlistToDelete = null
                Toast.makeText(context, context.getString(R.string.msc_toast_playlist_deleted), Toast.LENGTH_SHORT).show()
              }) {
            Text(stringResource(R.string.msc_action_delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { playlistToDelete = null }) {
            Text(stringResource(R.string.msc_action_cancel), color = MaterialTheme.colorScheme.onSurface)
          }
        })
  }

  if (showCreatePlaylistDialog) {
    AlertDialog(
        onDismissRequest = { showCreatePlaylistDialog = false },
        title = { Text(stringResource(R.string.msc_dialog_new_playlist_title), fontWeight = FontWeight.Bold) },
        text = {
          OutlinedTextField(
              value = newPlaylistName,
              onValueChange = { newPlaylistName = it },
              placeholder = { Text(stringResource(R.string.msc_hint_playlist_name)) },
              singleLine = true,
              colors = OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = MaterialTheme.colorScheme.primary,
                  cursorColor = MaterialTheme.colorScheme.primary
              )
          )
        },
        confirmButton = {
          TextButton(
              onClick = {
                if (newPlaylistName.isNotBlank()) {
                  val initialPaths = pendingPlaylistAudio?.let { listOf(it.path) } ?: emptyList()
                  val updatedPlaylists = userPlaylists.toMutableList().apply {
                    add(VidMaxPlaylist(newPlaylistName.trim(), initialPaths))
                  }
                  userPlaylists = updatedPlaylists
                  savePlaylists(context, updatedPlaylists)
                  newPlaylistName = ""
                  pendingPlaylistAudio = null
                  showCreatePlaylistDialog = false
                  Toast.makeText(context, context.getString(R.string.msc_toast_playlist_created), Toast.LENGTH_SHORT).show()
                }
              }) {
            Text(stringResource(R.string.msc_action_create), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = {
            showCreatePlaylistDialog = false
            pendingPlaylistAudio = null
          }) {
            Text(stringResource(R.string.msc_action_cancel), color = MaterialTheme.colorScheme.onSurface)
          }
        })
  }

  if (showAddToPlaylistDialog) {
    AlertDialog(
        onDismissRequest = {
          showAddToPlaylistDialog = false
          pendingPlaylistAudio = null
        },
        title = { Text(stringResource(R.string.msc_dialog_add_to_playlist_title), fontWeight = FontWeight.Bold) },
        text = {
          LazyColumn {
            item {
              Row(
                  modifier = Modifier
                      .fillMaxWidth()
                      .clickable {
                        showAddToPlaylistDialog = false
                        showCreatePlaylistDialog = true
                      }
                      .padding(vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    ImageVector.vectorResource(R.drawable.ic_tabler_circle_plus),
                    contentDescription = "New",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(
                    stringResource(R.string.msc_create_new_playlist),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
              }
            }
            itemsIndexed(userPlaylists) { _, playlist ->
              Row(
                  modifier = Modifier
                      .fillMaxWidth()
                      .clickable {
                        val singleTarget = pendingPlaylistAudio
                        val pathsToAdd = if (singleTarget != null) {
                          listOf(singleTarget.path)
                        } else {
                          selectedAudioIds.mapNotNull { id -> audioList.find { it.id == id }?.path }
                        }
                        val updatedPaths = (playlist.paths + pathsToAdd).distinct()
                        val updatedPlaylists = userPlaylists.toMutableList()

                        val index = updatedPlaylists.indexOf(playlist)
                        if (index != -1) {
                          updatedPlaylists[index] = VidMaxPlaylist(playlist.name, updatedPaths)
                        }

                        userPlaylists = updatedPlaylists
                        savePlaylists(context, updatedPlaylists)

                        showAddToPlaylistDialog = false
                        pendingPlaylistAudio = null
                        selectedAudioIds = emptySet()
                        Toast.makeText(context, context.getString(R.string.msc_toast_added_to_playlist, playlist.name), Toast.LENGTH_SHORT).show()
                      }
                      .padding(vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(id = R.drawable.ic_tabler_playlist),
                    contentDescription = "Playlist",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(modifier = Modifier.width(16.dp))
                Text(playlist.name, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
              }
            }
          }
        },
        confirmButton = {
          TextButton(onClick = {
            showAddToPlaylistDialog = false
            pendingPlaylistAudio = null
          }) {
            Text(stringResource(R.string.msc_action_cancel), color = MaterialTheme.colorScheme.onSurface)
          }
        })
  }

  actionMenuAudio?.let { song ->
    val isFav = song.path in favoritePaths
    val currentPl = activePlaylist
    OfflineSongActionsSheet(
        audio = song,
        durationText = viewModel.formatDuration(song.duration),
        isFavorite = isFav,
        inPlaylist = currentPl != null,
        onDismiss = { actionMenuAudio = null },
        onPlay = {
          actionMenuAudio = null
          val idx = displayedList.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
          onAudioClick(displayedList, idx)
        },
        onToggleFavorite = {
          actionMenuAudio = null
          viewModel.toggleFavorite(song.path)
        },
        onAddToPlaylist = {
          actionMenuAudio = null
          pendingPlaylistAudio = song
          showAddToPlaylistDialog = true
        },
        onRemoveFromPlaylist = {
          actionMenuAudio = null
          if (currentPl != null) {
            val updatedPl = currentPl.copy(paths = currentPl.paths.filterNot { it == song.path })
            val updatedAll = userPlaylists.map { if (it.name == currentPl.name && it.paths == currentPl.paths) updatedPl else it }
            userPlaylists = updatedAll
            activePlaylist = updatedPl
            savePlaylists(context, updatedAll)
          }
        },
        onShare = {
          actionMenuAudio = null
          val shareUri = getAudioUriFromPathForMulti(context, song.path)
          if (shareUri != null) {
            val intent = Intent(Intent.ACTION_SEND).apply {
              type = "audio/*"
              putExtra(Intent.EXTRA_STREAM, shareUri)
              addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            runCatching { context.startActivity(Intent.createChooser(intent, song.title)) }
          } else {
            Toast.makeText(context, context.getString(R.string.mps_toast_share_failed), Toast.LENGTH_SHORT).show()
          }
        },
        onInfo = {
          actionMenuAudio = null
          infoAudio = song
        },
        onDelete = {
          actionMenuAudio = null
          pendingDeleteIds = setOf(song.id)
          showDeleteConfirmDialog = true
        },
    )
  }

  infoAudio?.let { song ->
    AlertDialog(
        onDismissRequest = { infoAudio = null },
        title = { Text(stringResource(R.string.msc_action_song_info), fontWeight = FontWeight.Bold) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.mps_prop_title, song.title), fontSize = 13.5.sp)
            Text(stringResource(R.string.mps_prop_artist, song.artist), fontSize = 13.5.sp)
            Text(stringResource(R.string.mps_prop_size, viewModel.formatSize(song.size)), fontSize = 13.5.sp)
            Text(viewModel.formatDuration(song.duration), fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.mps_prop_path, song.path), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        },
        confirmButton = {
          TextButton(onClick = { infoAudio = null }) {
            Text(stringResource(R.string.mps_action_close), fontWeight = FontWeight.Bold)
          }
        },
    )
  }

  // --- MAIN LAYOUT ---
  val colors = MaterialTheme.colorScheme
  val isDark = colors.background.luminance() < 0.5f
  val density = LocalDensity.current
  val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val musicBackdrop = rememberGlassBackdrop(backgroundColor = colors.background)
  var headerHeightPx by remember { mutableIntStateOf(0) }
  val topContentInset = if (headerHeightPx > 0) {
    with(density) { headerHeightPx.toDp() }
  } else {
    statusBarTop + 114.dp
  }
  val hasMiniPlayer = currentlyPlayingPath.isNotEmpty()
  val listBottomPadding = if (hasMiniPlayer) 188.dp else 116.dp
  val fabBottomPadding = if (hasMiniPlayer) 164.dp else 100.dp

  val currentTabLabel = when (currentTab) {
    "Songs" -> stringResource(R.string.msc_tab_songs)
    "Folders" -> stringResource(R.string.msc_tab_folders)
    "Playlists" -> stringResource(R.string.msc_tab_playlists)
    "Favorites" -> stringResource(R.string.msc_tab_favorites)
    else -> currentTab
  }

  val tabsList = listOf("Songs", "Folders", "Playlists", "Favorites")
  val selectedTabIndex = tabsList.indexOf(currentTab).coerceAtLeast(0)

  val isShowingSongList = (currentTab != "Playlists" || activePlaylist != null) &&
      (currentTab != "Albums" || activeAlbumName != null) &&
      (currentTab != "Folders" || activeFolderPath != null)

  Box(
      modifier = Modifier
          .fillMaxSize()
          .background(colors.background)) {
    // Full-bleed scrolling list captured by musicBackdrop with pull-to-refresh
    Box(
        modifier = Modifier
            .fillMaxSize()
            .glassBackdropSource(musicBackdrop)) {
      PullToRefreshBox(
          isRefreshing = isRefreshing,
          onRefresh = { isRefreshing = true },
          modifier = Modifier.fillMaxSize(),
      ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topContentInset + 6.dp,
                bottom = listBottomPadding)) {

          // HEADER COUNT + PLAY ALL / SHUFFLE ACTIONS
          item(key = "music_header_controls") {
            if (isShowingSongList) {
              Row(
                  modifier = Modifier
                      .fillMaxWidth()
                      .padding(top = 2.dp, bottom = 4.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                    text = pluralStringResource(R.plurals.msc_songs_count, displayedList.size, displayedList.size),
                    color = colors.onSurfaceVariant.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (displayedList.isNotEmpty()) {
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.primary)
                            .clickable { onAudioClick(displayedList, 0) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                      Icon(
                          painter = painterResource(id = R.drawable.ic_play),
                          contentDescription = null,
                          tint = colors.onPrimary,
                          modifier = Modifier.size(12.dp),
                      )
                      Text(
                          text = stringResource(R.string.msc_action_play_all),
                          color = colors.onPrimary,
                          fontSize = 12.sp,
                          fontWeight = FontWeight.Bold,
                      )
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.surfaceContainerHigh)
                            .clickable { onAudioClick(displayedList.shuffled(), 0) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                      Icon(
                          painter = painterResource(id = R.drawable.ic_tabler_arrows_shuffle),
                          contentDescription = null,
                          tint = colors.onSurface,
                          modifier = Modifier.size(13.dp),
                      )
                      Text(
                          text = stringResource(R.string.msc_action_shuffle),
                          color = colors.onSurface,
                          fontSize = 12.sp,
                          fontWeight = FontWeight.SemiBold,
                      )
                    }
                  }
                }
              }
            } else {
              val countText = when {
                currentTab == "Albums" && activeAlbumName == null ->
                  pluralStringResource(R.plurals.msc_albums_count, albumsMap.size, albumsMap.size)
                currentTab == "Folders" && activeFolderPath == null ->
                  pluralStringResource(R.plurals.msc_folders_count, foldersMap.size, foldersMap.size)
                else -> null
              }
              if (countText != null) {
                Text(
                    text = countText,
                    color = colors.onSurfaceVariant.copy(alpha = 0.85f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                )
              }
            }
          }

          if (currentTab == "Albums" && activeAlbumName == null) {
            if (albumsMap.isEmpty()) {
              item {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                  Text(stringResource(R.string.msc_empty_albums), color = colors.onSurface.copy(alpha = 0.5f), fontSize = 16.sp)
                }
              }
            } else {
              itemsIndexed(albumsMap.keys.toList()) { _, albumName ->
                val albumSongs = albumsMap[albumName] ?: emptyList()
                val firstSong = albumSongs.firstOrNull()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceVariant.copy(alpha = 0.35f))
                        .clickable { activeAlbumName = albumName }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                  AlbumThumbnail(
                      path = firstSong?.path.orEmpty(),
                      audioId = firstSong?.id ?: -1L,
                      title = firstSong?.title,
                  )
                  Spacer(modifier = Modifier.width(14.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(albumName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(pluralStringResource(R.plurals.msc_songs_count, albumSongs.size, albumSongs.size), fontSize = 13.sp, color = colors.onSurfaceVariant)
                  }
                }
              }
            }
          } else if (currentTab == "Folders" && activeFolderPath == null) {
            if (foldersMap.isEmpty()) {
              item {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                  Text(stringResource(R.string.msc_empty_folders), color = colors.onSurface.copy(alpha = 0.5f), fontSize = 16.sp)
                }
              }
            } else {
              itemsIndexed(foldersMap.keys.toList().sortedBy { File(it).name.lowercase() }) { _, folderPath ->
                val folderSongs = foldersMap[folderPath] ?: emptyList()
                val firstSong = folderSongs.firstOrNull()
                val folderName = runCatching { File(folderPath).name }.getOrNull().takeUnless { it.isNullOrBlank() } ?: folderPath
                val parentLabel = runCatching { File(folderPath).parent }.getOrNull().orEmpty()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceVariant.copy(alpha = 0.35f))
                        .clickable { activeFolderPath = folderPath }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                  if (firstSong != null) {
                    AlbumThumbnail(
                        path = firstSong.path,
                        audioId = firstSong.id,
                        title = firstSong.title,
                    )
                  } else {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.primary.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center) {
                      Icon(painterResource(id = R.drawable.ic_tabler_folder), contentDescription = null, tint = colors.primary, modifier = Modifier.size(26.dp))
                    }
                  }
                  Spacer(modifier = Modifier.width(14.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(folderName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (parentLabel.isNotBlank()) {
                          "${pluralStringResource(R.plurals.msc_songs_count, folderSongs.size, folderSongs.size)}  •  $parentLabel"
                        } else {
                          pluralStringResource(R.plurals.msc_songs_count, folderSongs.size, folderSongs.size)
                        },
                        fontSize = 12.5.sp,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                  }
                }
              }
            }
          } else if (currentTab == "Playlists" && activePlaylist == null) {
            if (userPlaylists.isEmpty()) {
              item {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                  Text(stringResource(R.string.msc_empty_playlists), color = colors.onSurface.copy(alpha = 0.5f), fontSize = 16.sp)
                }
              }
            } else {
              itemsIndexed(userPlaylists) { _, playlist ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceVariant.copy(alpha = 0.45f))
                        .clickable { activePlaylist = playlist }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                  PlaylistStackedThumbnail(paths = playlist.paths)

                  Spacer(modifier = Modifier.width(14.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(playlist.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(pluralStringResource(R.plurals.msc_songs_count, playlist.paths.size, playlist.paths.size), fontSize = 13.sp, color = colors.onSurfaceVariant)
                  }

                  IconButton(onClick = { playlistToDelete = playlist }) {
                    Icon(ImageVector.vectorResource(R.drawable.ic_tabler_trash), contentDescription = "Delete Playlist", tint = colors.error)
                  }
                }
              }
            }
          } else {
            // SHOW SONGS LIST
            if (displayedList.isEmpty()) {
              item {
                Box(modifier = Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                  Text(
                      text = when {
                        currentTab == "Favorites" -> stringResource(R.string.msc_empty_favorites)
                        activePlaylist != null -> stringResource(R.string.msc_empty_playlist_songs)
                        else -> stringResource(R.string.msc_empty_in_tab, currentTabLabel)
                      },
                      color = colors.onSurface.copy(alpha = 0.5f),
                      fontSize = 16.sp
                  )
                }
              }
            } else {
              itemsIndexed(items = displayedList, key = { _, item -> item.id }) { index, audio ->
                val isSelected = selectedAudioIds.contains(audio.id)
                val isPlayingNow = currentlyPlayingPath == audio.path
                val isFavorite = audio.path in favoritePaths

                AudioCard(
                    audio = audio,
                    duration = viewModel.formatDuration(audio.duration),
                    isSelected = isSelected,
                    isPlayingNow = isPlayingNow,
                    isAudioPlayingState = isAudioPlaying,
                    isFavorite = isFavorite,
                    showMoreButton = !inSelectionMode,
                    onClick = {
                      if (inSelectionMode) {
                        selectedAudioIds = if (isSelected) selectedAudioIds - audio.id else selectedAudioIds + audio.id
                      } else {
                        onAudioClick(displayedList, index)
                      }
                    },
                    onLongClick = {
                      selectedAudioIds = if (isSelected) selectedAudioIds - audio.id else selectedAudioIds + audio.id
                    },
                    onMoreClick = {
                      actionMenuAudio = audio
                    },
                )
              }
            }
          }
        }
      }

      // FLOATING ACTION BUTTON (cleared above mini player + floating nav bar)
      val fabScale by animateFloatAsState(
          targetValue = if (currentTab == "Playlists" && activePlaylist == null) 1f else 0f,
          animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
          label = "fabScale"
      )

      if (fabScale > 0.01f) {
        FloatingActionButton(
            onClick = {
              pendingPlaylistAudio = null
              showCreatePlaylistDialog = true
            },
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = fabBottomPadding)
                .scale(fabScale)) {
          Icon(ImageVector.vectorResource(R.drawable.ic_tabler_plus), contentDescription = "New Playlist", modifier = Modifier.size(28.dp))
        }
      }
    }

    // FLOATING TRANSPARENT GLASS HEADER (keep .onSizeChanged BEFORE .statusBarsPadding())
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .zIndex(2f)) {
      GlassTopScrim(
          modifier = Modifier.matchParentSize(),
          backgroundColor = colors.background,
          backdrop = musicBackdrop)
      Column(
          modifier = Modifier
              .fillMaxWidth()
              .onSizeChanged { if (it.height > 0) headerHeightPx = it.height }
              .statusBarsPadding()
              .padding(horizontal = 16.dp)) {
        if (inSelectionMode) {
          Row(
              modifier = Modifier
                  .fillMaxWidth()
                  .padding(top = 6.dp, bottom = 6.dp)
                  .glassSurfaceBackdrop(
                      backdrop = musicBackdrop,
                      isDark = isDark,
                      fallbackColor = colors.surfaceContainer,
                      cornerRadius = 22.dp,
                      blurRadius = 22.dp,
                      stroke = if (isDark) GlassEdgeStrokes.CapsuleDark else GlassEdgeStrokes.CapsuleLight)
                  .padding(horizontal = 6.dp, vertical = 4.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              IconButton(onClick = { selectedAudioIds = emptySet() }) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_tabler_x),
                    contentDescription = "Close",
                    tint = if (isDark) Color.White else colors.onBackground,
                    modifier = Modifier.size(22.dp)
                )
              }
              Text(
                  text = stringResource(R.string.msc_selected_count, selectedAudioIds.size),
                  color = if (isDark) Color.White else colors.onBackground,
                  fontSize = 15.sp,
                  fontWeight = FontWeight.SemiBold
              )
            }
            Row {
              IconButton(onClick = {
                pendingPlaylistAudio = null
                showAddToPlaylistDialog = true
              }) {
                Icon(
                    ImageVector.vectorResource(R.drawable.ic_tabler_plus),
                    contentDescription = "Add to Playlist",
                    tint = if (isDark) Color.White.copy(alpha = 0.92f) else colors.primary,
                    modifier = Modifier.size(22.dp)
                )
              }
              IconButton(
                  onClick = {
                    selectedAudioIds = if (selectedAudioIds.size == displayedList.size) {
                      emptySet()
                    } else {
                      displayedList.map { it.id }.toSet()
                    }
                  }) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_tabler_checkbox),
                    contentDescription = "Select All",
                    tint = if (isDark) Color.White.copy(alpha = 0.92f) else colors.primary,
                    modifier = Modifier.size(22.dp)
                )
              }
              IconButton(
                  onClick = {
                    val uris = selectedAudioIds.mapNotNull { id ->
                      audioList.find { it.id == id }?.path?.let { getAudioUriFromPathForMulti(context, it) }
                    }.toCollection(ArrayList())

                    if (uris.isNotEmpty()) {
                      val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = "audio/*"
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                      }
                      context.startActivity(Intent.createChooser(intent, context.getString(R.string.msc_share_audios_title, uris.size)))
                      selectedAudioIds = emptySet()
                    }
                  }) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_tabler_share),
                    contentDescription = "Share",
                    tint = if (isDark) Color.White.copy(alpha = 0.92f) else colors.primary,
                    modifier = Modifier.size(22.dp)
                )
              }
              IconButton(onClick = {
                pendingDeleteIds = null
                showDeleteConfirmDialog = true
              }) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_tabler_trash),
                    contentDescription = "Delete",
                    tint = colors.error,
                    modifier = Modifier.size(22.dp)
                )
              }
            }
          }
        } else {
          Row(
              modifier = Modifier
                  .fillMaxWidth()
                  .padding(top = 6.dp, bottom = 6.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)) {
              val hasBack = (currentTab == "Playlists" && activePlaylist != null) ||
                  (currentTab == "Albums" && activeAlbumName != null) ||
                  (currentTab == "Folders" && activeFolderPath != null)
              if (hasBack) {
                GlassCircleButton(
                    backdrop = musicBackdrop,
                    onClick = {
                      when (currentTab) {
                        "Playlists" -> activePlaylist = null
                        "Albums" -> activeAlbumName = null
                        "Folders" -> activeFolderPath = null
                      }
                    },
                    contentDescription = "Back",
                    size = 38.dp) {
                  Icon(
                      ImageVector.vectorResource(R.drawable.ic_tabler_arrow_left),
                      contentDescription = null,
                      tint = if (isDark) Color.White.copy(alpha = 0.92f) else colors.onSurface,
                      modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
              }

              val titleText = when {
                currentTab == "Playlists" && activePlaylist != null -> activePlaylist!!.name
                currentTab == "Albums" && activeAlbumName != null -> activeAlbumName!!
                currentTab == "Folders" && activeFolderPath != null -> activeFolderLabel
                else -> stringResource(R.string.msc_title_music)
              }

              Text(
                  text = titleText,
                  color = colors.onBackground,
                  fontSize = 26.sp,
                  fontWeight = FontWeight.Bold,
                  letterSpacing = (-0.5).sp,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
              )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              GlassActionGroupPill(backdrop = musicBackdrop) {
                Box {
                  IconButton(
                      onClick = { sortMenuExpanded = true },
                      modifier = Modifier.size(36.dp)) {
                    Icon(
                        painterResource(id = R.drawable.ic_tabler_arrows_sort),
                        contentDescription = "Sort",
                        tint = if (isDark) Color.White.copy(alpha = 0.92f) else colors.onSurface,
                        modifier = Modifier.size(19.dp))
                  }
                  DropdownMenu(
                      expanded = sortMenuExpanded,
                      onDismissRequest = { sortMenuExpanded = false },
                  ) {
                    val options = listOf(
                        OfflineAudioSort.NEWEST to stringResource(R.string.msc_sort_newest),
                        OfflineAudioSort.TITLE to stringResource(R.string.msc_sort_title),
                        OfflineAudioSort.ARTIST to stringResource(R.string.msc_sort_artist),
                        OfflineAudioSort.DURATION to stringResource(R.string.msc_sort_duration),
                        OfflineAudioSort.SIZE to stringResource(R.string.msc_sort_size),
                    )
                    options.forEach { (option, label) ->
                      val selected = sortOrder == option
                      DropdownMenuItem(
                          text = {
                            Text(
                                text = label,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) colors.primary else colors.onSurface,
                            )
                          },
                          trailingIcon = if (selected) {
                            {
                              Icon(
                                  painter = painterResource(id = R.drawable.ic_tabler_check),
                                  contentDescription = null,
                                  tint = colors.primary,
                                  modifier = Modifier.size(16.dp),
                              )
                            }
                          } else null,
                          onClick = {
                            sortOrder = option
                            prefs.edit().putString("offline_audio_sort", option.name).apply()
                            sortMenuExpanded = false
                          },
                      )
                    }
                  }
                }
                IconButton(
                    onClick = { isMusicSearchOpen = true },
                    modifier = Modifier.size(36.dp)) {
                  Icon(
                      painterResource(id = R.drawable.ic_tabler_search),
                      contentDescription = "Search",
                      tint = if (isDark) Color.White.copy(alpha = 0.92f) else colors.onSurface,
                      modifier = Modifier.size(20.dp))
                }
              }
              GlassCircleButton(
                  backdrop = musicBackdrop,
                  onClick = onSettingsClick,
                  contentDescription = "Settings",
                  size = 40.dp) {
                Icon(
                    ImageVector.vectorResource(R.drawable.ic_tabler_settings),
                    contentDescription = null,
                    tint = if (isDark) Color.White.copy(alpha = 0.92f) else colors.onSurface,
                    modifier = Modifier.size(20.dp))
              }
            }
          }

          Row(
              modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
              horizontalArrangement = Arrangement.Center
          ) {
            PrismalLiquidSegmentedBar(
                backdrop = musicBackdrop,
                segmentCount = tabsList.size,
                selectedIndex = selectedTabIndex,
                onSelected = { index ->
                  val targetTab = tabsList.getOrNull(index) ?: return@PrismalLiquidSegmentedBar
                  currentTab = targetTab
                  activePlaylist = null
                  activeAlbumName = null
                  activeFolderPath = null
                },
                height = 44.dp
            ) { index, isSelected ->
              val tabKey = tabsList[index]
              val contentColor by animateColorAsState(
                  targetValue = if (isSelected) {
                    if (isDark) Color.White else colors.onSurface
                  } else {
                    if (isDark) Color.White.copy(alpha = 0.60f) else colors.onSurface.copy(alpha = 0.58f)
                  },
                  animationSpec = tween(200),
                  label = "musicTabColor"
              )
              val iconScale by animateFloatAsState(
                  targetValue = if (isSelected) 1.08f else 1.0f,
                  animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
                  label = "musicTabScale"
              )
              val tabLabel = when (tabKey) {
                "Songs" -> stringResource(R.string.msc_tab_songs)
                "Folders" -> stringResource(R.string.msc_tab_folders)
                "Playlists" -> stringResource(R.string.msc_tab_playlists)
                else -> stringResource(R.string.msc_tab_favorites)
              }
              Row(
                  horizontalArrangement = Arrangement.Center,
                  verticalAlignment = Alignment.CenterVertically,
                  modifier = Modifier.padding(horizontal = 4.dp)
              ) {
                when (tabKey) {
                  "Songs" -> Icon(painterResource(id = R.drawable.ic_tabler_music), contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp).scale(iconScale))
                  "Folders" -> Icon(painterResource(id = R.drawable.ic_tabler_folder), contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp).scale(iconScale))
                  "Playlists" -> Icon(painterResource(id = R.drawable.ic_tabler_playlist), contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp).scale(iconScale))
                  else -> Icon(ImageVector.vectorResource(R.drawable.ic_tabler_heart), contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp).scale(iconScale))
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = tabLabel,
                    color = contentColor,
                    fontSize = 12.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
              }
            }
          }
        }
      }
    }
  }

  if (isMusicSearchOpen) {
    SearchScreen(
        scope = SearchScope.MUSIC,
        viewModel = viewModel,
        onBack = { isMusicSearchOpen = false },
        onPlayAudio = { list, index -> onAudioClick(list, index) })
  }
}

// SLEEK TAB ITEM WITH PROPER SIZING
@Composable
fun RowScope.TabItem(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    icon: @Composable (Color, Float) -> Unit
) {
  val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val contentColor by animateColorAsState(
      targetValue = if (isSelected) {
        if (isDark) Color.White else MaterialTheme.colorScheme.onSurface
      } else {
        if (isDark) Color.White.copy(alpha = 0.60f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
      },
      animationSpec = tween(200),
      label = "colorAnim"
  )

  val iconScale by animateFloatAsState(
      targetValue = if (isSelected) 1.08f else 1.0f,
      animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow),
      label = "scaleAnim"
  )

  Row(
      modifier = Modifier
          .weight(1f)
          .fillMaxHeight()
          .clip(RoundedCornerShape(50)) // Pill shape
          .clickable { onClick() },
      horizontalArrangement = Arrangement.Center,
      verticalAlignment = Alignment.CenterVertically) {
    icon(contentColor, iconScale)
    Spacer(modifier = Modifier.width(4.dp))
    Text(
        text = title,
        color = contentColor,
        fontSize = 12.sp,
        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
  }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun AlbumThumbnail(
    path: String,
    audioId: Long = -1L,
    title: String? = null,
) {
  val context = LocalContext.current
  var artByteArray by remember(path) { mutableStateOf<ByteArray?>(OfflineArtworkManager.peekMemory(path)) }
  var isArtLoaded by remember(path) { mutableStateOf(artByteArray != null) }

  LaunchedEffect(path, audioId, title) {
    if (artByteArray == null && path.isNotEmpty()) {
      artByteArray = OfflineArtworkManager.getArtwork(context, path, audioId, title)
      isArtLoaded = true
    }
  }

  Box(
      modifier = Modifier
          .size(56.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
      contentAlignment = Alignment.Center) {
    if (isArtLoaded && artByteArray != null) {
      GlideImage(
          model = artByteArray,
          contentDescription = "Album Art",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()) {
        it.diskCacheStrategy(DiskCacheStrategy.ALL).signature(ObjectKey(path)).override(150)
      }
    } else if (isArtLoaded) {
      Icon(painterResource(id = R.drawable.ic_tabler_music), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
    }
  }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun PlaylistStackedThumbnail(paths: List<String>) {
  val context = LocalContext.current
  val displayPaths = remember(paths) { paths.take(3) }
  var byteArrays by remember(displayPaths) { mutableStateOf<List<ByteArray?>>(displayPaths.map { OfflineArtworkManager.peekMemory(it) }) }
  var isLoaded by remember(displayPaths) { mutableStateOf(byteArrays.any { it != null } || displayPaths.isEmpty()) }

  LaunchedEffect(displayPaths) {
    if (!isLoaded && displayPaths.isNotEmpty()) {
      byteArrays = displayPaths.map { OfflineArtworkManager.getArtwork(context, it) }
      isLoaded = true
    }
  }

  Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
    if (displayPaths.isEmpty()) {
      Box(
          modifier = Modifier
              .fillMaxSize()
              .clip(RoundedCornerShape(12.dp))
              .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
          contentAlignment = Alignment.Center) {
        Icon(painterResource(id = R.drawable.ic_tabler_playlist), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
      }
    } else if (isLoaded) {
      if (byteArrays.none { it != null }) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center) {
          Icon(painterResource(id = R.drawable.ic_tabler_playlist), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
        }
      } else {
        if (byteArrays.size >= 3 && byteArrays[2] != null) {
          GlideImage(
              model = byteArrays[2],
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier
                  .size(42.dp)
                  .offset(x = 7.dp, y = (-5).dp)
                  .graphicsLayer { rotationZ = 12f }
                  .clip(RoundedCornerShape(8.dp))
                  .alpha(0.5f)) {
            it.diskCacheStrategy(DiskCacheStrategy.ALL).signature(ObjectKey(displayPaths[2])).override(100)
          }
        }

        if (byteArrays.size >= 2 && byteArrays[1] != null) {
          GlideImage(
              model = byteArrays[1],
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier
                  .size(46.dp)
                  .offset(x = (-5).dp, y = 2.dp)
                  .graphicsLayer { rotationZ = -10f }
                  .clip(RoundedCornerShape(8.dp))
                  .alpha(0.8f)) {
            it.diskCacheStrategy(DiskCacheStrategy.ALL).signature(ObjectKey(displayPaths[1])).override(100)
          }
        }

        if (byteArrays.isNotEmpty() && byteArrays[0] != null) {
          GlideImage(
              model = byteArrays[0],
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier
                  .size(50.dp)
                  .shadow(6.dp, RoundedCornerShape(10.dp))
                  .clip(RoundedCornerShape(10.dp))
                  .background(MaterialTheme.colorScheme.surfaceVariant)) {
            it.diskCacheStrategy(DiskCacheStrategy.ALL).signature(ObjectKey(displayPaths[0])).override(150)
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalGlideComposeApi::class)
@Composable
fun AudioCard(
    audio: AudioItem,
    duration: String,
    isSelected: Boolean = false,
    isPlayingNow: Boolean = false,
    isAudioPlayingState: Boolean = false,
    isFavorite: Boolean = false,
    showMoreButton: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    onMoreClick: () -> Unit = {},
) {
  val context = LocalContext.current
  val colors = MaterialTheme.colorScheme

  var artByteArray by remember(audio.path) { mutableStateOf<ByteArray?>(OfflineArtworkManager.peekMemory(audio.path)) }
  var isArtLoaded by remember(audio.path) { mutableStateOf(artByteArray != null) }

  LaunchedEffect(audio.path, audio.id, audio.title) {
    if (artByteArray == null) {
      artByteArray = OfflineArtworkManager.getArtwork(context, audio.path, audio.id, audio.title)
      isArtLoaded = true
    }
  }

  val backgroundColor by animateColorAsState(
      targetValue = when {
        isSelected -> colors.primary.copy(alpha = 0.14f)
        isPlayingNow -> colors.primary.copy(alpha = 0.08f)
        else -> Color.Transparent
      },
      label = "audioCardBg")
  val borderColor by animateColorAsState(
      targetValue = if (isSelected || isPlayingNow) colors.primary.copy(alpha = 0.55f) else Color.Transparent,
      label = "audioCardBorder")

  Row(
      modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(backgroundColor)
          .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(14.dp))
          .combinedClickable(onClick = onClick, onLongClick = onLongClick)
          .padding(start = 8.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
      verticalAlignment = Alignment.CenterVertically) {
    Box(
        modifier = Modifier
            .size(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.primary.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center) {

      if (isArtLoaded && artByteArray != null) {
        GlideImage(
            model = artByteArray,
            contentDescription = "Album Art",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()) {
          it.diskCacheStrategy(DiskCacheStrategy.ALL).signature(ObjectKey(audio.path)).override(150)
        }
      } else if (isArtLoaded) {
        Icon(
            painter = painterResource(id = R.drawable.ic_tabler_music),
            contentDescription = null,
            tint = colors.primary,
            modifier = Modifier.size(24.dp))
      }

      if (isPlayingNow && isAudioPlayingState) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center) {
          PlayingEqualizerAnim()
        }
      }
    }

    Spacer(modifier = Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
          text = audio.title,
          color = if (isPlayingNow) colors.primary else colors.onSurface,
          fontSize = 15.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
      )

      Spacer(modifier = Modifier.height(4.dp))

      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = audio.artist,
            color = colors.onSurfaceVariant,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .background(color = colors.primary.copy(alpha = 0.14f), shape = RoundedCornerShape(5.dp))
                .padding(horizontal = 5.dp, vertical = 1.5.dp)) {
          Text(text = duration, color = colors.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
      }
    }

    if (isFavorite && !isSelected) {
      Icon(
          painter = painterResource(id = R.drawable.ic_tabler_heart_filled),
          contentDescription = null,
          tint = Color(0xFFFF3B5C),
          modifier = Modifier.padding(start = 6.dp).size(15.dp),
      )
    }

    if (isSelected) {
      Icon(
          imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check),
          contentDescription = "Selected",
          tint = colors.primary,
          modifier = Modifier.padding(horizontal = 8.dp).size(22.dp))
    } else if (showMoreButton) {
      IconButton(onClick = onMoreClick, modifier = Modifier.size(36.dp)) {
        Icon(
            painter = painterResource(id = R.drawable.ic_tabler_dots_vertical),
            contentDescription = "More",
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
      }
    } else if (isPlayingNow) {
      Box(
          modifier = Modifier
              .padding(horizontal = 6.dp)
              .size(30.dp)
              .clip(CircleShape)
              .background(colors.primary.copy(alpha = 0.15f)),
          contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(id = if (isAudioPlayingState) R.drawable.ic_pause else R.drawable.ic_play),
            contentDescription = "Playing State",
            tint = colors.primary,
            modifier = Modifier.size(14.dp)
        )
      }
    }
  }
}

@Composable
fun PlayingEqualizerAnim() {
  val transition = rememberInfiniteTransition(label = "dj_eq_transition")

  val bar1 by transition.animateFloat(
      initialValue = 4f,
      targetValue = 4f,
      animationSpec = infiniteRepeatable(
          animation = keyframes { durationMillis = 450; 17f at 120 with EaseInOutSine; 9f at 280; 4f at 450 },
          repeatMode = RepeatMode.Restart),
      label = "bar1"
  )

  val bar2 by transition.animateFloat(
      initialValue = 5f,
      targetValue = 5f,
      animationSpec = infiniteRepeatable(
          animation = keyframes { durationMillis = 350; 15f at 90 with EaseInOutSine; 6f at 220; 5f at 350 },
          repeatMode = RepeatMode.Restart),
      label = "bar2"
  )

  val bar3 by transition.animateFloat(
      initialValue = 4f,
      targetValue = 4f,
      animationSpec = infiniteRepeatable(
          animation = keyframes { durationMillis = 500; 18f at 150 with EaseInOutSine; 11f at 320; 4f at 500 },
          repeatMode = RepeatMode.Restart),
      label = "bar3"
  )

  val bar4 by transition.animateFloat(
      initialValue = 4f,
      targetValue = 4f,
      animationSpec = infiniteRepeatable(
          animation = keyframes { durationMillis = 400; 14f at 100 with EaseInOutSine; 7f at 240; 4f at 400 },
          repeatMode = RepeatMode.Restart),
      label = "bar4"
  )

  Row(
      modifier = Modifier.height(18.dp),
      horizontalArrangement = Arrangement.spacedBy(2.5.dp),
      verticalAlignment = Alignment.Bottom) {
    Box(modifier = Modifier.width(3.dp).height(bar1.dp).background(Color.White, RoundedCornerShape(2.dp)))
    Box(modifier = Modifier.width(3.dp).height(bar2.dp).background(Color.White, RoundedCornerShape(2.dp)))
    Box(modifier = Modifier.width(3.dp).height(bar3.dp).background(Color.White, RoundedCornerShape(2.dp)))
    Box(modifier = Modifier.width(3.dp).height(bar4.dp).background(Color.White, RoundedCornerShape(2.dp)))
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OfflineSongActionsSheet(
    audio: AudioItem,
    durationText: String,
    isFavorite: Boolean,
    inPlaylist: Boolean,
    onDismiss: () -> Unit,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRemoveFromPlaylist: () -> Unit,
    onShare: () -> Unit,
    onInfo: () -> Unit,
    onDelete: () -> Unit,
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
            .padding(bottom = 24.dp),
    ) {
      Row(
          modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = 20.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        AlbumThumbnail(path = audio.path, audioId = audio.id, title = audio.title)
        Column(modifier = Modifier.weight(1f)) {
          Text(
              text = audio.title,
              fontSize = 15.5.sp,
              fontWeight = FontWeight.Bold,
              color = colors.onSurface,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
          )
          Text(
              text = "${audio.artist} • $durationText",
              fontSize = 12.5.sp,
              color = colors.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
          )
        }
        IconButton(onClick = onToggleFavorite) {
          Icon(
              painter = painterResource(
                  id = if (isFavorite) R.drawable.ic_tabler_heart_filled else R.drawable.ic_tabler_heart
              ),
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
      OfflineSheetRow(R.drawable.ic_play, stringResource(R.string.svc_action_play), colors.onSurface, onPlay)
      OfflineSheetRow(
          if (isFavorite) R.drawable.ic_tabler_heart_filled else R.drawable.ic_tabler_heart,
          if (isFavorite) stringResource(R.string.msc_action_unfavorite) else stringResource(R.string.msc_action_favorite),
          if (isFavorite) Color(0xFFFF3B5C) else colors.onSurface,
          onToggleFavorite,
      )
      OfflineSheetRow(R.drawable.ic_tabler_playlist_add, stringResource(R.string.msc_dialog_add_to_playlist_title), colors.onSurface, onAddToPlaylist)
      if (inPlaylist) {
        OfflineSheetRow(R.drawable.ic_tabler_x, stringResource(R.string.msc_action_remove_from_playlist), colors.onSurface, onRemoveFromPlaylist)
      }
      OfflineSheetRow(R.drawable.ic_tabler_share, stringResource(R.string.mps_share_audio_title), colors.onSurface, onShare)
      OfflineSheetRow(R.drawable.ic_tabler_info_circle, stringResource(R.string.msc_action_song_info), colors.onSurface, onInfo)
      OfflineSheetRow(R.drawable.ic_tabler_trash, stringResource(R.string.msc_action_delete), colors.error, onDelete)
    }
  }
}

@Composable
private fun OfflineSheetRow(
    iconRes: Int,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
  Row(
      modifier = Modifier
          .fillMaxWidth()
          .clickable(onClick = onClick)
          .padding(horizontal = 20.dp, vertical = 13.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Icon(
        painter = painterResource(iconRes),
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(20.dp),
    )
    Text(
        text = label,
        fontSize = 15.sp,
        fontWeight = FontWeight.Medium,
        color = tint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
  }
}


fun getAudioUriFromPathForMulti(context: Context, path: String): Uri? {
  return try {
    context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        arrayOf(MediaStore.Audio.Media._ID),
        MediaStore.Audio.Media.DATA + "=?",
        arrayOf(path),
        null
    )?.use { cursor ->
      if (cursor.moveToFirst()) {
        val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
        ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
      } else null
    }
  } catch (e: Exception) {
    null
  }
}
