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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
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
import com.vidmax.player.ui.components.glassBackdropSource
import com.vidmax.player.ui.components.glassCapsuleBackdrop
import com.vidmax.player.ui.components.glassEdgeRim
import com.vidmax.player.ui.components.glassSurfaceBackdrop
import com.vidmax.player.ui.components.rememberGlassBackdrop
import com.vidmax.player.viewmodel.LibraryViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

// --- FAST MEMORY EMBEDDED ART CACHE ENGINE FOR GLIDE ---
private object EmbeddedArtCache {
  private val maxMemory = (Runtime.getRuntime().maxMemory() / 1024).toInt()
  private val cacheSize = maxMemory / 8
  private val memoryCache =
      object : LruCache<String, ByteArray>(cacheSize) {
        override fun sizeOf(key: String, value: ByteArray): Int {
          return value.size / 1024
        }
      }

  fun get(path: String): ByteArray? = memoryCache.get(path)

  fun getOrFetch(context: Context, path: String): ByteArray? {
    if (path.isEmpty()) return null
    get(path)?.let { return it }

    val retriever = MediaMetadataRetriever()
    return try {
      val uri = if (path.startsWith("/")) Uri.fromFile(File(path)) else Uri.parse(path)
      retriever.setDataSource(context, uri)
      val art = retriever.embeddedPicture

      if (art != null) {
        memoryCache.put(path, art)
      }
      art
    } catch (e: Exception) {
      null
    } finally {
      try {
        retriever.release()
      } catch (e: Exception) {
        // Ignore release errors on older APIs
      }
    }
  }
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
  val audioList by viewModel.filteredAudio.collectAsState()

  val currentlyPlayingPath by viewModel.recentlyPlayedPath.collectAsState()
  val isAudioPlaying by viewModel.isAudioPlaying.collectAsState()
  val favoritePaths by viewModel.favoriteAudioPaths.collectAsState()

  var selectedAudioIds by remember { mutableStateOf(emptySet<Long>()) }
  var showDeleteConfirmDialog by remember { mutableStateOf(false) }

  val inSelectionMode = selectedAudioIds.isNotEmpty()
  var isMusicSearchOpen by rememberSaveable { mutableStateOf(false) }

  var currentTab by remember { mutableStateOf("Songs") }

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
      try {
        File(audio.path).parentFile?.name ?: unknownAlbum
      } catch (e: Exception) {
        unknownAlbum
      }
    }
  }

  var activeFolderName by remember { mutableStateOf<String?>(null) }
  val unknownFolder = stringResource(R.string.msc_unknown_folder)
  val foldersMap = remember(audioList, unknownFolder) {
    audioList.groupBy { audio ->
      try {
        File(audio.path).parentFile?.name ?: unknownFolder
      } catch (e: Exception) {
        unknownFolder
      }
    }
  }

  // --- AUTO HIDE TAB BAR ON SCROLL ENGINE ---
  val listState = rememberLazyListState()
  var isTabBarVisible by remember { mutableStateOf(true) }

  val nestedScrollConnection = remember {
    object : NestedScrollConnection {
      override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available.y < -12f) { // Scroll Down -> Hide
          isTabBarVisible = false
        } else if (available.y > 12f) { // Scroll Up -> Show
          isTabBarVisible = true
        }
        return Offset.Zero
      }
    }
  }

  val displayedList = remember(
      currentTab,
      audioList,
      favoritePaths,
      activePlaylist,
      activeAlbumName,
      activeFolderName,
      albumsMap,
      foldersMap
  ) {
    when {
      currentTab == "Songs" -> audioList
      currentTab == "Favorites" -> audioList.filter { it.path in favoritePaths }
      currentTab == "Playlists" && activePlaylist != null -> {
        val paths = activePlaylist!!.paths
        audioList.filter { it.path in paths }
      }
      currentTab == "Albums" && activeAlbumName != null -> albumsMap[activeAlbumName] ?: emptyList()
      currentTab == "Folders" && activeFolderName != null -> foldersMap[activeFolderName] ?: emptyList()
      else -> emptyList()
    }
  }

  BackHandler(
      enabled = inSelectionMode ||
          isMusicSearchOpen ||
          activePlaylist != null ||
          activeFolderName != null ||
          activeAlbumName != null
  ) {
    when {
      inSelectionMode -> selectedAudioIds = emptySet()
      isMusicSearchOpen -> isMusicSearchOpen = false
      activePlaylist != null -> activePlaylist = null
      activeFolderName != null -> activeFolderName = null
      activeAlbumName != null -> activeAlbumName = null
    }
  }

  val deleteLauncher = rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartIntentSenderForResult()
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      Toast.makeText(context, context.getString(R.string.msc_toast_deleted_success), Toast.LENGTH_SHORT).show()
      selectedAudioIds = emptySet()
    } else {
      Toast.makeText(context, context.getString(R.string.msc_toast_delete_cancelled), Toast.LENGTH_SHORT).show()
    }
  }

  // --- DIALOGS ---
  if (showDeleteConfirmDialog) {
    AlertDialog(
        onDismissRequest = { showDeleteConfirmDialog = false },
        title = { Text(text = stringResource(R.string.msc_dialog_delete_audios_title), fontWeight = FontWeight.Bold) },
        text = {
          Text(stringResource(R.string.msc_dialog_delete_audios_msg, selectedAudioIds.size))
        },
        confirmButton = {
          TextButton(
              onClick = {
                showDeleteConfirmDialog = false
                val urisToDelete = selectedAudioIds.mapNotNull { id ->
                  displayedList.find { it.id == id }?.path?.let { getAudioUriFromPathForMulti(context, it) }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && urisToDelete.isNotEmpty()) {
                  val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, urisToDelete)
                  deleteLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
                } else {
                  var deletedCount = 0
                  selectedAudioIds.forEach { id ->
                    val path = displayedList.find { it.id == id }?.path ?: return@forEach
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
                }
              }) {
            Text(stringResource(R.string.msc_action_delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { showDeleteConfirmDialog = false }) {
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
                  val updatedPlaylists = userPlaylists.toMutableList().apply {
                    add(VidMaxPlaylist(newPlaylistName, emptyList()))
                  }
                  userPlaylists = updatedPlaylists
                  savePlaylists(context, updatedPlaylists)
                  newPlaylistName = ""
                  showCreatePlaylistDialog = false
                  Toast.makeText(context, context.getString(R.string.msc_toast_playlist_created), Toast.LENGTH_SHORT).show()
                }
              }) {
            Text(stringResource(R.string.msc_action_create), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { showCreatePlaylistDialog = false }) {
            Text(stringResource(R.string.msc_action_cancel), color = MaterialTheme.colorScheme.onSurface)
          }
        })
  }

  if (showAddToPlaylistDialog) {
    AlertDialog(
        onDismissRequest = { showAddToPlaylistDialog = false },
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
                        val pathsToAdd = selectedAudioIds.mapNotNull { id ->
                          audioList.find { it.id == id }?.path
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
          TextButton(onClick = { showAddToPlaylistDialog = false }) {
            Text(stringResource(R.string.msc_action_cancel), color = MaterialTheme.colorScheme.onSurface)
          }
        })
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

  val currentTabLabel = when (currentTab) {
    "Songs" -> stringResource(R.string.msc_tab_songs)
    "Folders" -> stringResource(R.string.msc_tab_folders)
    "Playlists" -> stringResource(R.string.msc_tab_playlists)
    "Favorites" -> stringResource(R.string.msc_tab_favorites)
    else -> currentTab
  }

  val tabsList = listOf("Songs", "Folders", "Playlists", "Favorites")
  val selectedTabIndex = tabsList.indexOf(currentTab).coerceAtLeast(0)

  Box(
      modifier = Modifier
          .fillMaxSize()
          .background(colors.background)
          .nestedScroll(nestedScrollConnection)) {
    // Full-bleed scrolling list captured by musicBackdrop
    Box(
        modifier = Modifier
            .fillMaxSize()
            .glassBackdropSource(musicBackdrop)) {
      LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(10.dp),
          contentPadding = PaddingValues(
              start = 16.dp,
              end = 16.dp,
              top = topContentInset + 6.dp,
              bottom = 160.dp)) {

        // HEADER TEXT COUNTS (scroll cleanly behind transparent top bar)
        item(key = "music_count") {
          val countText = when {
            (currentTab != "Playlists" || activePlaylist != null) &&
                (currentTab != "Albums" || activeAlbumName != null) &&
                (currentTab != "Folders" || activeFolderName != null) ->
              pluralStringResource(R.plurals.msc_songs_count, displayedList.size, displayedList.size)
            currentTab == "Albums" && activeAlbumName == null ->
              pluralStringResource(R.plurals.msc_albums_count, albumsMap.size, albumsMap.size)
            currentTab == "Folders" && activeFolderName == null ->
              pluralStringResource(R.plurals.msc_folders_count, foldersMap.size, foldersMap.size)
            else -> null
          }
          if (countText != null) {
            Text(
                text = countText,
                color = colors.onSurfaceVariant.copy(alpha = 0.78f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
            )
          }
        }
        
        if (currentTab == "Albums" && activeAlbumName == null) {
          if (albumsMap.isEmpty()) {
            item {
              Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.msc_empty_albums), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), fontSize = 16.sp)
              }
            }
          } else {
            itemsIndexed(albumsMap.keys.toList()) { _, albumName ->
              val albumSongs = albumsMap[albumName] ?: emptyList()
              val firstSongPath = albumSongs.firstOrNull()?.path ?: ""

              Row(
                  modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(14.dp))
                      .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                      .clickable { activeAlbumName = albumName }
                      .padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically) {
                AlbumThumbnail(path = firstSongPath)
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(albumName, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(pluralStringResource(R.plurals.msc_songs_count, albumSongs.size, albumSongs.size), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
              }
            }
          }
        } else if (currentTab == "Folders" && activeFolderName == null) {
          if (foldersMap.isEmpty()) {
            item {
              Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.msc_empty_folders), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), fontSize = 16.sp)
              }
            }
          } else {
            itemsIndexed(foldersMap.keys.toList()) { _, folderName ->
              val folderSongs = foldersMap[folderName] ?: emptyList()

              Row(
                  modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(14.dp))
                      .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                      .clickable { activeFolderName = folderName }
                      .padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center) {
                  Icon(painterResource(id = R.drawable.ic_tabler_folder), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(folderName, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(pluralStringResource(R.plurals.msc_songs_count, folderSongs.size, folderSongs.size), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }
              }
            }
          }
        } else if (currentTab == "Playlists" && activePlaylist == null) {
          if (userPlaylists.isEmpty()) {
            item {
              Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.msc_empty_playlists), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f), fontSize = 16.sp)
              }
            }
          } else {
            itemsIndexed(userPlaylists) { _, playlist ->
              Row(
                  modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(14.dp))
                      .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                      .clickable { activePlaylist = playlist }
                      .padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically) {
                PlaylistStackedThumbnail(paths = playlist.paths)

                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(playlist.name, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(pluralStringResource(R.plurals.msc_songs_count, playlist.paths.size, playlist.paths.size), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                }

                IconButton(onClick = { playlistToDelete = playlist }) {
                  Icon(ImageVector.vectorResource(R.drawable.ic_tabler_trash), contentDescription = "Delete Playlist", tint = MaterialTheme.colorScheme.error)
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
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                    fontSize = 16.sp
                )
              }
            }
          } else {
            itemsIndexed(items = displayedList, key = { _, item -> item.id }) { index, audio ->
              val isSelected = selectedAudioIds.contains(audio.id)
              val isPlayingNow = currentlyPlayingPath == audio.path

              AudioCard(
                  audio = audio,
                  duration = viewModel.formatDuration(audio.duration),
                  isSelected = isSelected,
                  isPlayingNow = isPlayingNow,
                  isAudioPlayingState = isAudioPlaying,
                  onClick = {
                    if (inSelectionMode) {
                      selectedAudioIds = if (isSelected) selectedAudioIds - audio.id else selectedAudioIds + audio.id
                    } else {
                      onAudioClick(displayedList, index)
                    }
                  },
                  onLongClick = {
                    selectedAudioIds = if (isSelected) selectedAudioIds - audio.id else selectedAudioIds + audio.id
                  }
              )
            }
          }
        }
      }

      // FLOATING ACTION BUTTON
      val fabScale by animateFloatAsState(
          targetValue = if (currentTab == "Playlists" && activePlaylist == null) 1f else 0f,
          animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
          label = "fabScale"
      )

      if (fabScale > 0.01f) {
        FloatingActionButton(
            onClick = { showCreatePlaylistDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 120.dp)
                .scale(fabScale)) {
          Icon(ImageVector.vectorResource(R.drawable.ic_tabler_plus), contentDescription = "New Playlist", modifier = Modifier.size(28.dp))
        }
      }
    }

    // FLOATING TRANSPARENT GLASS HEADER
    Box(
        modifier = Modifier
            .align(Alignment.TopCenter)
            .fillMaxWidth()
            .zIndex(2f)) {
      GlassTopScrim(
          modifier = Modifier.matchParentSize(),
          backgroundColor = colors.background)
      Column(
          modifier = Modifier
              .fillMaxWidth()
              .onSizeChanged { if (isTabBarVisible || inSelectionMode) headerHeightPx = it.height }
              .statusBarsPadding()
              .padding(horizontal = 16.dp)) {
        if (inSelectionMode) {
          Row(
              modifier = Modifier
                  .fillMaxWidth()
                  .padding(top = 6.dp, bottom = 6.dp)
                  .clip(RoundedCornerShape(22.dp))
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
              IconButton(onClick = { showAddToPlaylistDialog = true }) {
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
                      displayedList.find { it.id == id }?.path?.let { getAudioUriFromPathForMulti(context, it) }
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
              IconButton(onClick = { showDeleteConfirmDialog = true }) {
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
                  (currentTab == "Folders" && activeFolderName != null)
              if (hasBack) {
                GlassCircleButton(
                    backdrop = musicBackdrop,
                    onClick = {
                      when (currentTab) {
                        "Playlists" -> activePlaylist = null
                        "Albums" -> activeAlbumName = null
                        "Folders" -> activeFolderName = null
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
                currentTab == "Folders" && activeFolderName != null -> activeFolderName!!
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
        }

        AnimatedVisibility(
            visible = isTabBarVisible,
            enter = expandVertically(animationSpec = tween(250)) + fadeIn(animationSpec = tween(250)),
            exit = shrinkVertically(animationSpec = tween(250)) + fadeOut(animationSpec = tween(250))
        ) {
          Row(
              modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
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
                        backdrop = musicBackdrop,
                        isDark = isDark,
                        fallbackColor = colors.surfaceContainer,
                        blurRadius = 22.dp,
                        stroke = if (isDark) GlassEdgeStrokes.CapsuleDark else GlassEdgeStrokes.CapsuleLight)
                    .padding(3.5.dp)
            ) {
              val tabWidth = maxWidth / tabsList.size
              val indicatorOffset by animateDpAsState(
                  targetValue = tabWidth * selectedTabIndex,
                  animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
                  label = "indicatorOffset"
              )

              Box(
                  modifier = Modifier
                      .offset(x = indicatorOffset)
                      .width(tabWidth)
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
                          isDark = isDark)
              )

              Row(
                  modifier = Modifier.fillMaxSize(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically) {
                TabItem(
                    title = stringResource(R.string.msc_tab_songs),
                    isSelected = currentTab == "Songs",
                    onClick = {
                      currentTab = "Songs"
                      activePlaylist = null
                      activeAlbumName = null
                      activeFolderName = null
                    }) { tint, scale ->
                  Icon(painterResource(id = R.drawable.ic_tabler_music), contentDescription = null, tint = tint, modifier = Modifier.size(16.dp).scale(scale))
                }

                TabItem(
                    title = stringResource(R.string.msc_tab_folders),
                    isSelected = currentTab == "Folders",
                    onClick = {
                      currentTab = "Folders"
                      activePlaylist = null
                      activeAlbumName = null
                      activeFolderName = null
                    }) { tint, scale ->
                  Icon(painterResource(id = R.drawable.ic_tabler_folder), contentDescription = null, tint = tint, modifier = Modifier.size(16.dp).scale(scale))
                }

                TabItem(
                    title = stringResource(R.string.msc_tab_playlists),
                    isSelected = currentTab == "Playlists",
                    onClick = {
                      currentTab = "Playlists"
                      activePlaylist = null
                      activeAlbumName = null
                      activeFolderName = null
                    }) { tint, scale ->
                  Icon(painterResource(id = R.drawable.ic_tabler_playlist), contentDescription = null, tint = tint, modifier = Modifier.size(16.dp).scale(scale))
                }

                TabItem(
                    title = stringResource(R.string.msc_tab_favorites),
                    isSelected = currentTab == "Favorites",
                    onClick = {
                      currentTab = "Favorites"
                      activePlaylist = null
                      activeAlbumName = null
                      activeFolderName = null
                    }) { tint, scale ->
                  Icon(ImageVector.vectorResource(R.drawable.ic_tabler_heart), contentDescription = null, tint = tint, modifier = Modifier.size(16.dp).scale(scale))
                }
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
fun AlbumThumbnail(path: String) {
  val context = LocalContext.current
  var artByteArray by remember(path) { mutableStateOf<ByteArray?>(EmbeddedArtCache.get(path)) }
  var isArtLoaded by remember(path) { mutableStateOf(artByteArray != null) }

  LaunchedEffect(path) {
    if (artByteArray == null && path.isNotEmpty()) {
      withContext(Dispatchers.IO) {
        artByteArray = EmbeddedArtCache.getOrFetch(context, path)
        isArtLoaded = true
      }
    }
  }

  Box(
      modifier = Modifier
          .size(64.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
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
      Icon(painterResource(id = R.drawable.ic_tabler_music), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
    }
  }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun PlaylistStackedThumbnail(paths: List<String>) {
  val context = LocalContext.current
  val displayPaths = remember(paths) { paths.take(3) }
  var byteArrays by remember(displayPaths) { mutableStateOf<List<ByteArray?>>(displayPaths.map { EmbeddedArtCache.get(it) }) }
  var isLoaded by remember(displayPaths) { mutableStateOf(byteArrays.any { it != null } || displayPaths.isEmpty()) }

  LaunchedEffect(displayPaths) {
    if (!isLoaded && displayPaths.isNotEmpty()) {
      withContext(Dispatchers.IO) {
        byteArrays = displayPaths.map { EmbeddedArtCache.getOrFetch(context, it) }
        isLoaded = true
      }
    }
  }

  Box(modifier = Modifier.size(64.dp), contentAlignment = Alignment.Center) {
    if (displayPaths.isEmpty()) {
      Box(
          modifier = Modifier
              .fillMaxSize()
              .clip(RoundedCornerShape(10.dp))
              .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
          contentAlignment = Alignment.Center) {
        Icon(painterResource(id = R.drawable.ic_tabler_playlist), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
      }
    } else if (isLoaded) {
      if (byteArrays.none { it != null }) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center) {
          Icon(painterResource(id = R.drawable.ic_tabler_playlist), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
        }
      } else {
        if (byteArrays.size >= 3 && byteArrays[2] != null) {
          GlideImage(
              model = byteArrays[2],
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier
                  .size(48.dp)
                  .offset(x = 8.dp, y = (-6).dp)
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
                  .size(52.dp)
                  .offset(x = (-6).dp, y = 2.dp)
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
                  .size(56.dp)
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
    onClick: () -> Unit,
    onLongClick: () -> Unit = {}
) {
  val context = LocalContext.current
  val unknownName = stringResource(R.string.msc_unknown)
  val folderName = remember(audio.path, unknownName) { File(audio.path).parentFile?.name ?: unknownName }

  var artByteArray by remember(audio.path) { mutableStateOf<ByteArray?>(EmbeddedArtCache.get(audio.path)) }
  var isArtLoaded by remember(audio.path) { mutableStateOf(artByteArray != null) }

  LaunchedEffect(audio.path) {
    if (artByteArray == null) {
      withContext(Dispatchers.IO) {
        artByteArray = EmbeddedArtCache.getOrFetch(context, audio.path)
        isArtLoaded = true
      }
    }
  }

  val backgroundColor by animateColorAsState(
      targetValue = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f) else Color.Transparent,
      label = "audioCardBg")
  val borderColor by animateColorAsState(
      targetValue = if (isSelected || isPlayingNow) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else Color.Transparent,
      label = "audioCardBorder")

  Row(
      modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(14.dp))
          .background(backgroundColor)
          .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(14.dp))
          .combinedClickable(onClick = onClick, onLongClick = onLongClick)
          .padding(8.dp),
      verticalAlignment = Alignment.CenterVertically) {
    Box(
        modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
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
        Icon(painter = painterResource(id = R.drawable.ic_tabler_music), contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
      }

      if (isPlayingNow && isAudioPlayingState) {
        Box(
            modifier = Modifier.fillMaxSize().padding(bottom = 6.dp),
            contentAlignment = Alignment.BottomCenter) {
          PlayingEqualizerAnim()
        }
      }
    }

    Spacer(modifier = Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f)) {
      Text(
          text = audio.title,
          color = if (isPlayingNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
      )

      Spacer(modifier = Modifier.height(6.dp))

      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .background(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), shape = RoundedCornerShape(5.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp)) {
          Text(text = duration, color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = "${audio.artist}  •  $folderName",
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
      }
    }

    if (isSelected) {
      Icon(imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check), contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 4.dp).size(24.dp))
    } else if (isPlayingNow) {
      Box(
          modifier = Modifier
              .padding(end = 4.dp)
              .size(32.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
          contentAlignment = Alignment.Center) {
        Icon(
            painter = painterResource(id = if (isAudioPlayingState) R.drawable.ic_pause else R.drawable.ic_play),
            contentDescription = "Playing State",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp)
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
          animation = keyframes { durationMillis = 450; 26f at 120 with EaseInOutSine; 14f at 280; 4f at 450 },
          repeatMode = RepeatMode.Restart),
      label = "bar1"
  )

  val bar2 by transition.animateFloat(
      initialValue = 6f,
      targetValue = 6f,
      animationSpec = infiniteRepeatable(
          animation = keyframes { durationMillis = 350; 20f at 90 with EaseInOutSine; 8f at 220; 6f at 350 },
          repeatMode = RepeatMode.Restart),
      label = "bar2"
  )

  val bar3 by transition.animateFloat(
      initialValue = 5f,
      targetValue = 5f,
      animationSpec = infiniteRepeatable(
          animation = keyframes { durationMillis = 500; 28f at 150 with EaseInOutSine; 16f at 320; 5f at 500 },
          repeatMode = RepeatMode.Restart),
      label = "bar3"
  )

  val bar4 by transition.animateFloat(
      initialValue = 4f,
      targetValue = 4f,
      animationSpec = infiniteRepeatable(
          animation = keyframes { durationMillis = 400; 18f at 100 with EaseInOutSine; 10f at 240; 4f at 400 },
          repeatMode = RepeatMode.Restart),
      label = "bar4"
  )

  Row(
      modifier = Modifier.size(24.dp),
      horizontalArrangement = Arrangement.spacedBy(3.dp),
      verticalAlignment = Alignment.Bottom) {
    Box(modifier = Modifier.width(3.dp).height(bar1.dp).background(Color.White, RoundedCornerShape(2.dp)))
    Box(modifier = Modifier.width(3.dp).height(bar2.dp).background(Color.White, RoundedCornerShape(2.dp)))
    Box(modifier = Modifier.width(3.dp).height(bar3.dp).background(Color.White, RoundedCornerShape(2.dp)))
    Box(modifier = Modifier.width(3.dp).height(bar4.dp).background(Color.White, RoundedCornerShape(2.dp)))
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
