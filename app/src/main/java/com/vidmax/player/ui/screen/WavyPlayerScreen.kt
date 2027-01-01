package com.vidmax.player.ui.screen

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidmax.player.R
import com.vidmax.player.ui.components.GlassActionGroupPill
import com.vidmax.player.ui.components.GlassCircleButton
import com.vidmax.player.ui.components.GlassEdgeStrokes
import com.vidmax.player.ui.components.GlassMorphHeroButton
import com.vidmax.player.ui.components.GlassSquircleDockButton
import com.vidmax.player.ui.components.glassBackdropSource
import com.vidmax.player.ui.components.glassSurfaceBackdrop
import com.vidmax.player.ui.components.rememberGlassBackdrop
import com.vidmax.player.viewmodel.LibraryViewModel
import com.vidmax.player.viewmodel.LoopMode
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun WavyPlayerScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onThemeChange: (PlayerTheme) -> Unit
) {
  val context = LocalContext.current
  val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

  // States from ViewModel
  val title by viewModel.recentlyPlayedTitle.collectAsState()
  val artist by viewModel.currentAudioArtist.collectAsState()
  val currentPath by viewModel.recentlyPlayedPath.collectAsState()
  val isPlaying by viewModel.isAudioPlaying.collectAsState()
  val currentPosition by viewModel.audioPosition.collectAsState()
  val duration by viewModel.audioDuration.collectAsState()
  val isShuffleEnabled by viewModel.isShuffleEnabled.collectAsState()
  val repeatMode by viewModel.audioRepeatMode.collectAsState()
  val favoritePaths by viewModel.favoriteAudioPaths.collectAsState()
  val isFavorite = favoritePaths.contains(currentPath)

  // Dialogs & Menus
  var showMoreMenu by remember { mutableStateOf(false) }
  var showPropertiesDialog by remember { mutableStateOf(false) }
  var showDeleteConfirmDialog by remember { mutableStateOf(false) }

  // Timer States
  var showTimerDialog by remember { mutableStateOf(false) }
  val currentTimerMinutes by viewModel.sleepTimerMinutes.collectAsState()
  val isAudioBoosted by viewModel.musicBoostEnabled.collectAsState()

  // QUEUE States
  var showQueueSheet by remember { mutableStateOf(false) }
  val queueList by viewModel.currentQueue.collectAsState()
  val currentQueueIndex by viewModel.currentQueueIndex.collectAsState()

  // Volume Controller
  var showVolumeIndicator by remember { mutableStateOf(false) }
  var internalVolumeLevel by remember {
    mutableFloatStateOf(
        audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
            audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC))
  }

  LaunchedEffect(isAudioBoosted) {
    if (isAudioBoosted && internalVolumeLevel < 2.0f) {
      internalVolumeLevel = 2.0f
      audioManager.setStreamVolume(
          AudioManager.STREAM_MUSIC, audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC), 0)
      viewModel.setCustomVolume(200)
    } else if (!isAudioBoosted && internalVolumeLevel > 1.0f) {
      internalVolumeLevel = 1.0f
      viewModel.setCustomVolume(100)
    }
  }

  var albumArtBitmap by remember { mutableStateOf<Bitmap?>(null) }
  var isScreenReady by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    delay(350)
    isScreenReady = true
  }

  LaunchedEffect(currentPath, isScreenReady) {
    if (isScreenReady && currentPath.isNotEmpty()) {
      val art = com.vidmax.player.utils.OfflineArtworkManager.getArtwork(context, currentPath)
      albumArtBitmap = withContext(Dispatchers.Default) {
        art?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
      }
    }
  }

  // --- DIALOGS (Delete, Properties, Timer) ---
  if (showDeleteConfirmDialog) {
    AlertDialog(
        onDismissRequest = { showDeleteConfirmDialog = false },
        title = { Text(stringResource(R.string.player_delete_audio), fontWeight = FontWeight.Bold) },
        text = { Text(stringResource(R.string.player_delete_audio_confirm, title)) },
        confirmButton = {
          TextButton(
              onClick = {
                showDeleteConfirmDialog = false
                try {
                  val file = File(currentPath)
                  if (file.exists() && file.delete()) {
                    Toast.makeText(context, context.getString(R.string.player_audio_deleted), Toast.LENGTH_SHORT).show()
                    viewModel.pauseAudio()
                    viewModel.refreshAudio()
                    onBack()
                  }
                } catch (e: Exception) {
                  Toast.makeText(context, context.getString(R.string.player_delete_failed), Toast.LENGTH_SHORT).show()
                }
              }) {
                Text(stringResource(R.string.player_delete), color = MaterialTheme.colorScheme.error)
              }
        },
        dismissButton = {
          TextButton(onClick = { showDeleteConfirmDialog = false }) { Text(stringResource(R.string.player_cancel)) }
        })
  }

  if (showPropertiesDialog) {
    val file = File(currentPath)
    val fileSizeMb =
        if (file.exists()) String.format(java.util.Locale.US, "%.2f MB", file.length() / (1024.0 * 1024.0))
        else context.getString(R.string.player_unknown_size)
    AlertDialog(
        onDismissRequest = { showPropertiesDialog = false },
        title = { Text(stringResource(R.string.player_audio_props), fontWeight = FontWeight.Bold) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.player_prop_title, title), fontSize = 14.sp)
            Text(stringResource(R.string.player_prop_artist, artist), fontSize = 14.sp)
            Text(
                stringResource(R.string.player_prop_path, currentPath),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.player_prop_size, fileSizeMb), fontSize = 14.sp)
          }
        },
        confirmButton = {
          TextButton(onClick = { showPropertiesDialog = false }) { Text(stringResource(R.string.player_close)) }
        })
  }

  if (showTimerDialog) {
    AlertDialog(
        onDismissRequest = { showTimerDialog = false },
        title = { Text(stringResource(R.string.player_sleep_timer), fontWeight = FontWeight.Bold) },
        text = {
          Column {
            listOf(0, 15, 30, 60, 120).forEach { mins ->
              val text = if (mins == 0) stringResource(R.string.player_off) else pluralStringResource(R.plurals.player_sleep_minutes, mins, mins)
              Row(
                  modifier =
                      Modifier.fillMaxWidth()
                          .clickable {
                            viewModel.setSleepTimer(mins)
                            showTimerDialog = false
                          }
                          .padding(vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check),
                        contentDescription = null,
                        tint =
                            if (currentTimerMinutes == mins) MaterialTheme.colorScheme.primary
                            else Color.Transparent)
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(text, fontSize = 16.sp)
                  }
            }
          }
        },
        confirmButton = { TextButton(onClick = { showTimerDialog = false }) { Text(stringResource(R.string.player_close)) } })
  }

  val backdrop = rememberGlassBackdrop(MaterialTheme.colorScheme.surface)

  // Main Layout Box (Handles Gestures)
  Box(
      modifier =
          Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).pointerInput(Unit) {
            detectDragGestures(
                onDragStart = { showVolumeIndicator = true },
                onDragEnd = { showVolumeIndicator = false },
                onDragCancel = { showVolumeIndicator = false },
                onDrag = { change, dragAmount ->
                  change.consume()
                  val sensitivity = 1.2f
                  val delta = (-dragAmount.y / size.height) * sensitivity
                  val maxLimit = if (isAudioBoosted) 2.0f else 1.0f

                  internalVolumeLevel = (internalVolumeLevel + delta).coerceIn(0f, maxLimit)
                  val maxHardwareVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)

                  if (internalVolumeLevel <= 1.0f) {
                    val targetHardwareVol = (internalVolumeLevel * maxHardwareVol).roundToInt()
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetHardwareVol, 0)
                    viewModel.setCustomVolume(100)
                  } else {
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, maxHardwareVol, 0)
                    val targetSoftwareVol = (internalVolumeLevel * 100).roundToInt()
                    viewModel.setCustomVolume(targetSoftwareVol)
                  }
                })
          }) {
        // Sibling Layer 1: Recorded blurred artwork backdrop for Prismal Liquid Glass
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .glassBackdropSource(backdrop)) {
          Crossfade(targetState = albumArtBitmap, animationSpec = tween(600), label = "bgFade") { bmp ->
            if (bmp != null) {
              Image(
                  bitmap = bmp.asImageBitmap(),
                  contentDescription = null,
                  contentScale = ContentScale.Crop,
                  modifier =
                      Modifier.fillMaxSize()
                          .blur(radius = 80.dp)
                          .graphicsLayer { alpha = if (backdrop.glassEnabled) 0.24f else 0.12f })
            } else {
              Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
            }
          }
        }

        // Sibling Layer 2: FOREGROUND CONTENT
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
              // --- TOP BAR ---
              Row(
                  modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically) {
                    GlassCircleButton(
                        backdrop = backdrop,
                        onClick = onBack,
                        contentDescription = "Back",
                        size = 44.dp) {
                          Icon(
                              ImageVector.vectorResource(R.drawable.ic_tabler_chevron_down),
                              null,
                              tint = MaterialTheme.colorScheme.onSurface,
                              modifier = Modifier.size(26.dp))
                        }

                    // Grouping Boost, Share and 3-dot Menu together in a Liquid Glass pill
                    GlassActionGroupPill(backdrop = backdrop, height = 44.dp) {
                      // 🚀 Sound Boost
                      IconButton(
                          onClick = {
                            viewModel.toggleMusicBoost()
                            val msg =
                                if (!isAudioBoosted) {
                                  context.getString(R.string.player_boost_on)
                                } else {
                                  context.getString(R.string.player_boost_off)
                                }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                          },
                          modifier = Modifier.size(38.dp)) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_tabler_volume),
                                contentDescription = "Boost",
                                tint =
                                    if (isAudioBoosted) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp))
                          }

                      // 🎵 Share Button
                      IconButton(
                          onClick = {
                            val uri = getAudioUriFromPath(context, currentPath)
                            if (uri != null) {
                              val shareIntent =
                                  Intent(Intent.ACTION_SEND).apply {
                                    type = "audio/*"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_TEXT, context.getString(R.string.player_share_listening, title))
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                  }
                              context.startActivity(
                                  Intent.createChooser(shareIntent, context.getString(R.string.player_share_audio_title)))
                            } else {
                              Toast.makeText(
                                      context, context.getString(R.string.player_share_failed), Toast.LENGTH_SHORT)
                                  .show()
                            }
                          },
                          modifier = Modifier.size(38.dp)) {
                            Icon(
                                ImageVector.vectorResource(R.drawable.ic_tabler_share),
                                contentDescription = "Share",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp))
                          }

                      // 3-dot Dropdown Menu
                      Box {
                        IconButton(onClick = { showMoreMenu = true }, modifier = Modifier.size(38.dp)) {
                          Icon(
                              ImageVector.vectorResource(R.drawable.ic_tabler_dots_vertical),
                              "Menu",
                              tint = MaterialTheme.colorScheme.onSurface,
                              modifier = Modifier.size(22.dp))
                        }
                        DropdownMenu(
                            expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                              DropdownMenuItem(
                                  text = {
                                    Text(stringResource(R.string.player_menu_properties), color = MaterialTheme.colorScheme.onSurface)
                                  },
                                  leadingIcon = {
                                    Icon(
                                        ImageVector.vectorResource(R.drawable.ic_tabler_info_circle),
                                        null,
                                        tint = MaterialTheme.colorScheme.primary)
                                  },
                                  onClick = {
                                    showMoreMenu = false
                                    showPropertiesDialog = true
                                  })
                              DropdownMenuItem(
                                  text = {
                                    Text(stringResource(R.string.player_sleep_timer), color = MaterialTheme.colorScheme.onSurface)
                                  },
                                  leadingIcon = {
                                    Icon(
                                        painterResource(id = R.drawable.ic_tabler_clock),
                                        null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(24.dp))
                                  },
                                  onClick = {
                                    showMoreMenu = false
                                    showTimerDialog = true
                                  })
                              DropdownMenuItem(
                                  text = {
                                    Text(stringResource(R.string.player_delete), color = MaterialTheme.colorScheme.error)
                                  },
                                  leadingIcon = {
                                    Icon(
                                        ImageVector.vectorResource(R.drawable.ic_tabler_trash),
                                        null,
                                        tint = MaterialTheme.colorScheme.error)
                                  },
                                  onClick = {
                                    showMoreMenu = false
                                    showDeleteConfirmDialog = true
                                  })
                              Box(
                                  modifier =
                                      Modifier.fillMaxWidth()
                                          .padding(vertical = 4.dp)
                                          .height(1.dp)
                                          .background(
                                              MaterialTheme.colorScheme.onSurface.copy(
                                                  alpha = 0.12f)))
                              DropdownMenuItem(
                                  text = { Text("Default Theme") },
                                  onClick = {
                                    showMoreMenu = false
                                    onThemeChange(PlayerTheme.DEFAULT)
                                  })
                              DropdownMenuItem(
                                  text = { Text("Modern Circle") },
                                  onClick = {
                                    showMoreMenu = false
                                    onThemeChange(PlayerTheme.MODERN)
                                  })
                              DropdownMenuItem(
                                  text = { Text("Wavy Pastel (Active)") },
                                  onClick = { showMoreMenu = false })
                            }
                      }
                    }
                  }

              Spacer(modifier = Modifier.height(32.dp))

              // --- ALBUM ART (Premium Large 0.95f) ---
              Box(
                  modifier =
                      Modifier.fillMaxWidth(0.95f) // 👈 Large Thumbnail applied
                          .aspectRatio(1f)
                          .shadow(16.dp, RoundedCornerShape(36.dp))
                          .clip(RoundedCornerShape(36.dp))
                          .background(MaterialTheme.colorScheme.surfaceVariant),
                  contentAlignment = Alignment.Center) {
                    Crossfade(targetState = albumArtBitmap, label = "artFade") { bmp ->
                      if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Album Art",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize())
                      } else {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_tabler_music),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            modifier = Modifier.size(100.dp))
                      }
                    }
                  }

              Spacer(modifier = Modifier.height(40.dp))

              // --- TITLE & ARTIST ---
              Text(
                  text = title.ifEmpty { stringResource(R.string.player_unknown_song) },
                  color = MaterialTheme.colorScheme.onSurface,
                  fontSize = 26.sp,
                  fontWeight = FontWeight.Bold,
                  maxLines = 1,
                  modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE))
              Text(
                  text = artist,
                  color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                  fontSize = 16.sp,
                  modifier = Modifier.padding(top = 8.dp),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis)

              Spacer(modifier = Modifier.height(32.dp))

              // 🔥 WAVY SLIDER
              var isDraggingSlider by remember { mutableStateOf(false) }
              var sliderDragValue by remember { mutableFloatStateOf(0f) }
              val safeDuration = if (duration > 0) duration else 1L
              val targetProgress =
                  (currentPosition.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
              val coroutineScope = rememberCoroutineScope()

              val animatedProgress by
                  animateFloatAsState(
                      targetValue = targetProgress,
                      animationSpec =
                          if (isDraggingSlider) snap()
                          else tween(durationMillis = 500, easing = LinearEasing),
                      label = "wavyProgress")
              val displayProgress = if (isDraggingSlider) sliderDragValue else animatedProgress
              val sliderColor = MaterialTheme.colorScheme.primary

              BoxWithConstraints(
                  modifier =
                      Modifier.fillMaxWidth()
                          .height(40.dp)
                          .pointerInput(safeDuration) {
                            detectTapGestures(
                                onPress = { offset ->
                                  isDraggingSlider = true
                                  sliderDragValue =
                                      (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                  viewModel.seekAudio((sliderDragValue * safeDuration).toLong())
                                  tryAwaitRelease()
                                  coroutineScope.launch {
                                    delay(200)
                                    isDraggingSlider = false
                                  }
                                })
                          }
                          .pointerInput(safeDuration) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                  isDraggingSlider = true
                                  sliderDragValue =
                                      (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                },
                                onDragEnd = {
                                  viewModel.seekAudio((sliderDragValue * safeDuration).toLong())
                                  coroutineScope.launch {
                                    delay(200)
                                    isDraggingSlider = false
                                  }
                                },
                                onDragCancel = { isDraggingSlider = false },
                                onDrag = { change, _ ->
                                  change.consume()
                                  sliderDragValue =
                                      (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                  viewModel.seekAudio((sliderDragValue * safeDuration).toLong())
                                })
                          },
                  contentAlignment = Alignment.Center) {
                    val maxPx = constraints.maxWidth.toFloat()
                    val thumbX = maxPx * displayProgress

                    Canvas(modifier = Modifier.fillMaxSize()) {
                      val waveAmplitude = 10f
                      val waveFrequency = 0.08f
                      val strokeThickness = 12f

                      drawLine(
                          color = sliderColor.copy(alpha = 0.2f),
                          start = Offset(thumbX, center.y),
                          end = Offset(size.width, center.y),
                          strokeWidth = strokeThickness,
                          cap = StrokeCap.Round)

                      val path = Path()
                      path.moveTo(0f, center.y)
                      var currentX = 0f
                      while (currentX < thumbX) {
                        val y =
                            center.y +
                                java.lang.Math.sin((currentX * waveFrequency).toDouble())
                                    .toFloat() * waveAmplitude
                        path.lineTo(currentX, y)
                        currentX += 5f
                      }
                      drawPath(
                          path = path,
                          color = sliderColor,
                          style = Stroke(width = strokeThickness, cap = StrokeCap.Round))

                      val thumbY =
                          center.y +
                              java.lang.Math.sin((thumbX * waveFrequency).toDouble()).toFloat() *
                                  waveAmplitude
                      drawCircle(
                          color = sliderColor,
                          radius = 20f,
                          center = Offset(thumbX.coerceIn(20f, size.width - 20f), thumbY))
                    }
                  }

              Row(
                  modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                  horizontalArrangement = Arrangement.SpaceBetween) {
                    val displayPos =
                        if (isDraggingSlider) (sliderDragValue * safeDuration).toLong()
                        else currentPosition
                    Text(
                        text = viewModel.formatDuration(displayPos),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium)
                    Text(
                        text = viewModel.formatDuration(duration),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium)
                  }

              Spacer(modifier = Modifier.weight(1f))

              // --- CENTRAL PLAYBACK CONTROLS ---
              Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.Center,
                  verticalAlignment = Alignment.CenterVertically) {
                    GlassCircleButton(
                        backdrop = backdrop,
                        onClick = { viewModel.playPreviousAudio() },
                        contentDescription = "Previous",
                        size = 72.dp) {
                          Icon(
                              painterResource(id = R.drawable.ic_tabler_player_skip_back),
                              null,
                              tint = MaterialTheme.colorScheme.onSurface,
                              modifier = Modifier.size(28.dp))
                        }

                    Spacer(modifier = Modifier.width(16.dp))

                    GlassMorphHeroButton(
                        backdrop = backdrop,
                        onClick = { viewModel.toggleAudio() },
                        cornerRadius = 32.dp,
                        accentColor = MaterialTheme.colorScheme.primary,
                        contentDescription = "Play/Pause",
                        modifier = Modifier.width(84.dp),
                        height = 80.dp) {
                          Icon(
                              painterResource(
                                  id = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                              null,
                              tint = MaterialTheme.colorScheme.onPrimary,
                              modifier = Modifier.size(36.dp))
                        }

                    Spacer(modifier = Modifier.width(16.dp))

                    GlassCircleButton(
                        backdrop = backdrop,
                        onClick = { viewModel.playNextAudio() },
                        contentDescription = "Next",
                        size = 72.dp) {
                          Icon(
                              painterResource(id = R.drawable.ic_tabler_player_skip_forward),
                              null,
                              tint = MaterialTheme.colorScheme.onSurface,
                              modifier = Modifier.size(28.dp))
                        }
                  }

              Spacer(modifier = Modifier.height(40.dp))

              // 🔥 LARGE INDEPENDENT 64DP BOTTOM CIRCLES
              Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically) {
                    // Shuffle Circle
                    GlassSquircleDockButton(
                        backdrop = backdrop,
                        onClick = { viewModel.toggleShuffle() },
                        active = isShuffleEnabled,
                        activeTint = MaterialTheme.colorScheme.primary,
                        normalActiveBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        normalInactiveBg = MaterialTheme.colorScheme.surfaceVariant,
                        contentDescription = "Shuffle",
                        modifier = Modifier.size(64.dp),
                        height = 64.dp,
                        cornerRadius = 32.dp) {
                          Icon(
                              painterResource(id = R.drawable.ic_tabler_arrows_shuffle),
                              null,
                              tint =
                                  if (isShuffleEnabled) MaterialTheme.colorScheme.primary
                                  else MaterialTheme.colorScheme.onSurface,
                              modifier = Modifier.size(26.dp))
                        }

                    // Repeat Circle
                    val repeatActive = repeatMode != LoopMode.NONE
                    GlassSquircleDockButton(
                        backdrop = backdrop,
                        onClick = { viewModel.toggleRepeat() },
                        active = repeatActive,
                        activeTint = MaterialTheme.colorScheme.primary,
                        normalActiveBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        normalInactiveBg = MaterialTheme.colorScheme.surfaceVariant,
                        contentDescription = "Repeat",
                        modifier = Modifier.size(64.dp),
                        height = 64.dp,
                        cornerRadius = 32.dp) {
                          val iconRes =
                              when (repeatMode) {
                                LoopMode.ONE -> R.drawable.ic_tabler_repeat_once
                                else -> R.drawable.ic_tabler_repeat
                              }
                          val iconTint =
                              if (!repeatActive) MaterialTheme.colorScheme.onSurface
                              else MaterialTheme.colorScheme.primary
                          Icon(
                              painterResource(id = iconRes),
                              null,
                              tint = iconTint,
                              modifier = Modifier.size(26.dp))
                        }

                    // Queue Circle
                    GlassSquircleDockButton(
                        backdrop = backdrop,
                        onClick = { showQueueSheet = true },
                        active = false,
                        activeTint = MaterialTheme.colorScheme.primary,
                        normalActiveBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        normalInactiveBg = MaterialTheme.colorScheme.surfaceVariant,
                        contentDescription = "Queue",
                        modifier = Modifier.size(64.dp),
                        height = 64.dp,
                        cornerRadius = 32.dp) {
                          Icon(
                              ImageVector.vectorResource(R.drawable.ic_tabler_menu_2),
                              null,
                              tint = MaterialTheme.colorScheme.onSurface,
                              modifier = Modifier.size(26.dp))
                        }

                    // Favorite Circle
                    GlassSquircleDockButton(
                        backdrop = backdrop,
                        onClick = { viewModel.toggleFavorite(currentPath) },
                        active = isFavorite,
                        activeTint = Color.Red,
                        normalActiveBg = Color.Red.copy(alpha = 0.16f),
                        normalInactiveBg = MaterialTheme.colorScheme.surfaceVariant,
                        contentDescription = "Favorite",
                        modifier = Modifier.size(64.dp),
                        height = 64.dp,
                        cornerRadius = 32.dp) {
                          Crossfade(targetState = isFavorite, label = "fav") { fav ->
                            Icon(
                                imageVector =
                                    if (fav) ImageVector.vectorResource(R.drawable.ic_tabler_heart_filled)
                                    else ImageVector.vectorResource(R.drawable.ic_tabler_heart),
                                contentDescription = null,
                                tint = if (fav) Color.Red else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(26.dp))
                          }
                        }
                  }
              Spacer(modifier = Modifier.height(24.dp))
            }

        // 🔥 VOLUME INDICATOR OVERLAY
        AnimatedVisibility(
            visible = showVolumeIndicator,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 80.dp)) {
              val displayVolPercent = (internalVolumeLevel * 100).roundToInt()
              val maxProgress = if (isAudioBoosted) 2.0f else 1.0f
              Box(
                  modifier =
                      Modifier.glassSurfaceBackdrop(
                              backdrop = backdrop,
                              isDark = true,
                              fallbackColor = Color.Black.copy(alpha = 0.6f),
                              cornerRadius = 24.dp,
                              blurRadius = 16.dp,
                              stroke = GlassEdgeStrokes.ControlDark,
                              glossAlpha = 0.95f)
                          .padding(horizontal = 24.dp, vertical = 12.dp),
                  contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                      Text(
                          stringResource(R.string.player_volume_percent, displayVolPercent),
                          color = Color.White,
                          fontWeight = FontWeight.Bold)
                      Spacer(modifier = Modifier.height(8.dp))
                      LinearProgressIndicator(
                          progress = internalVolumeLevel / maxProgress,
                          color = MaterialTheme.colorScheme.primary,
                          trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                          modifier = Modifier.width(100.dp).height(4.dp))
                    }
                  }
            }

        // 🔥 QUEUE BOTTOM SHEET
        if (showQueueSheet) {
          ModalBottomSheet(
              onDismissRequest = { showQueueSheet = false },
              containerColor = MaterialTheme.colorScheme.surface,
              contentColor = MaterialTheme.colorScheme.onSurface) {
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 16.dp)
                            .fillMaxHeight(0.6f)) {
                      Text(
                          stringResource(R.string.player_up_next),
                          fontSize = 20.sp,
                          fontWeight = FontWeight.Bold,
                          color = MaterialTheme.colorScheme.onSurface)
                      Spacer(modifier = Modifier.height(16.dp))

                      if (queueList.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.Center) {
                              Text(
                                  stringResource(R.string.player_queue_empty),
                                  color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                  fontSize = 16.sp)
                            }
                      } else {
                        LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                          itemsIndexed(queueList) { index, audio ->
                            val isCurrentlyPlaying = index == currentQueueIndex
                            Row(
                                modifier =
                                    Modifier.fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isCurrentlyPlaying)
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                                            else Color.Transparent)
                                        .clickable { viewModel.playAudioFromList(queueList, index) }
                                        .padding(vertical = 12.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                  QueueItemThumbnail(
                                      path = audio.path, isCurrentlyPlaying = isCurrentlyPlaying)
                                  Spacer(modifier = Modifier.width(16.dp))
                                  Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = audio.title,
                                        color =
                                            if (isCurrentlyPlaying)
                                                MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurface,
                                        fontWeight =
                                            if (isCurrentlyPlaying) FontWeight.Bold
                                            else FontWeight.Medium,
                                        fontSize = 16.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = audio.artist,
                                        color =
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis)
                                  }
                                }
                          }
                        }
                      }
                    }
              }
        }
      }
}
