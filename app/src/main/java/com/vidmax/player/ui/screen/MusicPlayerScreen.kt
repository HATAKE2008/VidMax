@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)
package com.vidmax.player.ui.screen

import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.audiofx.AudioEffect
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bumptech.glide.integration.compose.ExperimentalGlideComposeApi
import com.bumptech.glide.integration.compose.GlideImage
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.signature.ObjectKey
import com.vidmax.player.R
import com.vidmax.player.data.model.AudioItem
import com.vidmax.player.ui.components.ArtworkVisualTheme
import com.vidmax.player.ui.components.GlassBackdropState
import com.vidmax.player.ui.components.GlassCircleButton
import com.vidmax.player.ui.components.GlassEdgeStrokes
import com.vidmax.player.ui.components.GlassMorphHeroButton
import com.vidmax.player.ui.components.GlassPillChip
import com.vidmax.player.ui.components.GlassSquircleDockButton
import com.vidmax.player.ui.components.PrismalLiquidSegmentedBar
import com.vidmax.player.ui.components.glassBackdropSource
import com.vidmax.player.ui.components.glassSurfaceBackdrop
import com.vidmax.player.ui.components.rememberGlassBackdrop
import com.vidmax.player.ui.components.rememberOfflineArtworkVisualTheme
import com.vidmax.player.ui.theme.VidMaxMotion
import com.vidmax.player.utils.OfflineArtworkManager
import com.vidmax.player.viewmodel.AudioEqState
import com.vidmax.player.viewmodel.LibraryViewModel
import com.vidmax.player.viewmodel.LoopMode
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Legacy helper retained for compatibility with other screens and callers.
 */
object AlbumArtRetriever {
  suspend fun getArtwork(context: Context, path: String): ByteArray? {
    return OfflineArtworkManager.getArtwork(context, path)
  }
}

enum class PlayerTheme {
  DEFAULT,
  MODERN,
  WAVY
}

private enum class OfflinePlayerStage {
  PLAYER,
  LYRICS,
  QUEUE,
}

private data class AudioQualityInfo(
  val formatLabel: String,
  val bitrateKbps: Int?,
  val sampleRateHz: Int?,
) {
  fun badgeText(): String {
    val upper = formatLabel.uppercase(Locale.US)
    return when {
      upper == "FLAC" || upper == "WAV" || upper == "ALAC" -> {
        if (sampleRateHz != null && sampleRateHz > 0) {
          "$upper · ${sampleRateHz / 1000} kHz"
        } else {
          "$upper · Lossless"
        }
      }
      bitrateKbps != null && bitrateKbps > 0 -> "$upper · ${bitrateKbps} kbps"
      else -> upper
    }
  }
}

private data class OfflineLyricLine(
  val timeMs: Long?,
  val text: String,
)

private data class OfflineLyricsData(
  val lines: List<OfflineLyricLine>,
  val isSynced: Boolean,
  val sourceLabel: String,
)

private val LRC_TAG_REGEX = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")

private fun sha1Hex(value: String): String {
  val digest = MessageDigest.getInstance("SHA-1").digest(value.toByteArray(Charsets.UTF_8))
  return digest.joinToString("") { "%02x".format(it) }
}

private fun offlineLyricFile(context: Context, audioPath: String): File {
  val dir = File(context.applicationContext.filesDir, "offline_lyrics")
  if (!dir.exists()) dir.mkdirs()
  return File(dir, "${sha1Hex(audioPath)}.lrc")
}

private fun parseLyricsText(raw: String, sourceLabel: String): OfflineLyricsData? {
  val trimmed = raw.trim()
  if (trimmed.isEmpty()) return null
  val syncedLines = mutableListOf<OfflineLyricLine>()
  val plainLines = mutableListOf<OfflineLyricLine>()
  trimmed.lineSequence().forEach { line ->
    val l = line.trim()
    if (l.isEmpty()) return@forEach
    val matches = LRC_TAG_REGEX.findAll(l).toList()
    if (matches.isNotEmpty()) {
      val content = l.replace(LRC_TAG_REGEX, "").trim()
      if (content.isNotEmpty()) {
        matches.forEach { m ->
          val mins = m.groupValues[1].toLongOrNull() ?: 0L
          val secs = m.groupValues[2].toLongOrNull() ?: 0L
          val fracRaw = m.groupValues[3]
          val fracMs = when (fracRaw.length) {
            0 -> 0L
            1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
            2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
            else -> fracRaw.take(3).toLongOrNull() ?: 0L
          }
          syncedLines.add(OfflineLyricLine(mins * 60_000L + secs * 1_000L + fracMs, content))
        }
      }
    } else if (!l.startsWith("[ti:") && !l.startsWith("[ar:") && !l.startsWith("[al:") && !l.startsWith("[by:") && !l.startsWith("[offset:")) {
      plainLines.add(OfflineLyricLine(null, l))
    }
  }
  return when {
    syncedLines.isNotEmpty() -> OfflineLyricsData(
        lines = syncedLines.sortedBy { it.timeMs ?: 0L },
        isSynced = true,
        sourceLabel = sourceLabel,
    )
    plainLines.isNotEmpty() -> OfflineLyricsData(
        lines = plainLines,
        isSynced = false,
        sourceLabel = sourceLabel,
    )
    else -> null
  }
}

private suspend fun loadOfflineLyrics(context: Context, audioPath: String): OfflineLyricsData? =
    withContext(Dispatchers.IO) {
      if (audioPath.isBlank()) return@withContext null

      // 1. User-imported lyrics stored in app private dir
      runCatching {
        val imported = offlineLyricFile(context, audioPath)
        if (imported.isFile && imported.length() > 0L) {
          val text = imported.readText(Charsets.UTF_8)
          parseLyricsText(text, "Imported LRC")?.let { return@withContext it }
        }
      }

      // 2. Sidecar .lrc or .txt next to the audio file
      if (audioPath.startsWith("/")) {
        runCatching {
          val audioFile = File(audioPath)
          val parent = audioFile.parentFile
          val baseName = audioFile.nameWithoutExtension
          if (parent != null && parent.isDirectory) {
            for (ext in listOf("lrc", "LRC", "txt")) {
              val candidate = File(parent, "$baseName.$ext")
              if (candidate.isFile && candidate.length() in 1L..512_000L) {
                val parsed = parseLyricsText(
                    candidate.readText(Charsets.UTF_8),
                    if (ext.equals("txt", true)) "Local TXT" else "Local LRC"
                )
                if (parsed != null) return@withContext parsed
              }
            }
          }
        }
      }

      // 3. Embedded lyric tags (quick scan for small/normal files)
      runCatching {
        if (audioPath.startsWith("/") && File(audioPath).exists()) {
          val file = File(audioPath)
          val ext = file.extension.lowercase(Locale.US)
          if (ext == "mp3" && file.length() <= 30L * 1024L * 1024L) {
            extractId3Uslt(file)?.let { parseLyricsText(it, "Embedded ID3") }?.let {
              return@withContext it
            }
          }
        }
      }

      null
    }

private fun extractId3Uslt(file: File): String? = runCatching {
  file.inputStream().use { stream ->
    val header = ByteArray(10)
    if (stream.read(header) != 10) return@runCatching null
    if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
      return@runCatching null
    }
    val major = header[3].toInt() and 0xFF
    if (major < 3) return@runCatching null
    val tagSize = ((header[6].toInt() and 0x7F) shl 21) or
        ((header[7].toInt() and 0x7F) shl 14) or
        ((header[8].toInt() and 0x7F) shl 7) or
        (header[9].toInt() and 0x7F)
    val capped = tagSize.coerceAtMost(512 * 1024)
    val data = ByteArray(capped)
    var readTotal = 0
    while (readTotal < capped) {
      val r = stream.read(data, readTotal, capped - readTotal)
      if (r <= 0) break
      readTotal += r
    }
    var offset = 0
    while (offset + 10 <= readTotal) {
      val id = String(data, offset, 4, Charsets.ISO_8859_1)
      if (id.all { it == '\u0000' }) break
      val frameSize = if (major == 4) {
        ((data[offset + 4].toInt() and 0x7F) shl 21) or
            ((data[offset + 5].toInt() and 0x7F) shl 14) or
            ((data[offset + 6].toInt() and 0x7F) shl 7) or
            (data[offset + 7].toInt() and 0x7F)
      } else {
        ((data[offset + 4].toInt() and 0xFF) shl 24) or
            ((data[offset + 5].toInt() and 0xFF) shl 16) or
            ((data[offset + 6].toInt() and 0xFF) shl 8) or
            (data[offset + 7].toInt() and 0xFF)
      }
      if (frameSize <= 0 || offset + 10 + frameSize > readTotal) break
      if (id == "USLT" && frameSize > 5) {
        val encoding = data[offset + 10].toInt() and 0xFF
        val payloadStart = offset + 14 // skip encoding (1) + language (3)
        val payloadEnd = offset + 10 + frameSize
        val charset = when (encoding) {
          1 -> Charsets.UTF_16
          2 -> Charsets.UTF_16BE
          3 -> Charsets.UTF_8
          else -> Charsets.ISO_8859_1
        }
        // Skip null-terminated content descriptor
        var textStart = payloadStart
        if (encoding == 1 || encoding == 2) {
          while (textStart + 1 < payloadEnd) {
            if (data[textStart] == 0.toByte() && data[textStart + 1] == 0.toByte()) {
              textStart += 2
              break
            }
            textStart += 2
          }
        } else {
          while (textStart < payloadEnd && data[textStart] != 0.toByte()) {
            textStart++
          }
          if (textStart < payloadEnd) textStart++
        }
        if (textStart < payloadEnd) {
          return@runCatching String(data, textStart, payloadEnd - textStart, charset).trim()
        }
      }
      offset += 10 + frameSize
    }
    null
  }
}.getOrNull()

private suspend fun extractAudioQuality(context: Context, path: String): AudioQualityInfo? =
    withContext(Dispatchers.IO) {
      if (path.isBlank()) return@withContext null
      runCatching {
        val ext = File(path).extension.ifBlank { "AUDIO" }
        val mmr = MediaMetadataRetriever()
        try {
          val uri = if (path.startsWith("/")) Uri.fromFile(File(path)) else Uri.parse(path)
          mmr.setDataSource(context, uri)
          val bitrateBps = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull()
          val sampleRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull()
          } else null
          AudioQualityInfo(
              formatLabel = ext.uppercase(Locale.US),
              bitrateKbps = bitrateBps?.let { it / 1000 },
              sampleRateHz = sampleRate,
          )
        } finally {
          runCatching { mmr.release() }
        }
      }.getOrNull()
    }

private fun formatCountdown(seconds: Int): String {
  val safe = seconds.coerceAtLeast(0)
  val mins = safe / 60
  val secs = safe % 60
  return String.format(Locale.US, "%d:%02d", mins, secs)
}

private fun formatSpeedBadge(speed: Float): String {
  val formatted = String.format(Locale.US, "%.2f", speed).trimEnd('0').trimEnd('.')
  return "${formatted}x"
}

private fun formatFreqLabel(hz: Int): String {
  return if (hz >= 1000) {
    val khz = hz / 1000f
    if (khz % 1f == 0f) "${khz.toInt()} kHz" else String.format(Locale.US, "%.1f kHz", khz)
  } else {
    "$hz Hz"
  }
}

private data class OfflinePlayerPalette(
  val isDark: Boolean,
  val background: Color,
  val auroraPrimary: Color,
  val auroraSecondary: Color,
  val accent: Color,
  val onAccent: Color,
  val accentContainer: Color,
  val onAccentContainer: Color,
  val surfaceContainer: Color,
  val surfaceContainerHigh: Color,
  val onSurface: Color,
  val onSurfaceVariant: Color,
  val outlineSubtle: Color,
  val favoriteColor: Color,
  val blurredAlpha: Float,
)

@Composable
private fun rememberOfflinePlayerPalette(artTheme: ArtworkVisualTheme): OfflinePlayerPalette {
  val colors = MaterialTheme.colorScheme
  val isDark = colors.background.luminance() < 0.5f

  val auroraPrimary = if (isDark) {
    if (artTheme.isLoaded) lerp(artTheme.primaryColor, colors.primaryContainer, 0.30f)
    else colors.primaryContainer
  } else {
    if (artTheme.isLoaded) lerp(artTheme.pastelAccentColor, colors.primaryContainer, 0.45f)
    else colors.primaryContainer
  }
  val auroraSecondary = if (isDark) {
    if (artTheme.isLoaded) lerp(artTheme.secondaryColor, colors.secondaryContainer, 0.32f)
    else colors.secondaryContainer
  } else {
    if (artTheme.isLoaded) lerp(artTheme.secondaryColor, colors.tertiaryContainer, 0.68f)
    else colors.secondaryContainer
  }
  val accent = if (isDark) {
    if (artTheme.isLoaded) lerp(artTheme.pastelAccentColor, colors.primary, 0.38f)
    else colors.primary
  } else {
    if (artTheme.isLoaded) lerp(artTheme.buttonAccentColor, colors.primary, 0.45f)
    else colors.primary
  }
  val onAccent = if (accent.luminance() > 0.44f) Color(0xFF101318) else Color.White
  val accentContainer = if (isDark) {
    if (artTheme.isLoaded) lerp(artTheme.actionContainerColor, colors.primaryContainer, 0.35f)
    else colors.primaryContainer
  } else {
    if (artTheme.isLoaded) lerp(artTheme.pastelAccentColor.copy(alpha = 0.5f), colors.primaryContainer, 0.58f)
    else colors.primaryContainer
  }
  val onAccentContainer = if (isDark) {
    lerp(colors.onPrimaryContainer, Color.White, 0.2f)
  } else {
    colors.onPrimaryContainer
  }
  val surfaceContainer = if (isDark) {
    lerp(colors.surfaceContainer, auroraPrimary, 0.10f)
  } else {
    colors.surfaceContainer
  }
  val surfaceContainerHigh = if (isDark) {
    lerp(colors.surfaceContainerHigh, auroraPrimary, 0.14f)
  } else {
    colors.surfaceContainerHigh
  }

  return OfflinePlayerPalette(
      isDark = isDark,
      background = colors.background,
      auroraPrimary = auroraPrimary,
      auroraSecondary = auroraSecondary,
      accent = accent,
      onAccent = onAccent,
      accentContainer = accentContainer,
      onAccentContainer = onAccentContainer,
      surfaceContainer = surfaceContainer,
      surfaceContainerHigh = surfaceContainerHigh,
      onSurface = colors.onSurface,
      onSurfaceVariant = colors.onSurfaceVariant,
      outlineSubtle = colors.outlineVariant.copy(alpha = if (isDark) 0.34f else 0.48f),
      favoriteColor = if (isDark) Color(0xFFFF5C8A) else Color(0xFFE11D58),
      blurredAlpha = if (isDark) 0.26f else 0.14f,
  )
}

@Composable
fun MusicPlayerScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit
) {
  val context = LocalContext.current

  val sharedPreferences = remember {
    context.getSharedPreferences("PlayerThemePrefs", Context.MODE_PRIVATE)
  }

  var currentTheme by remember {
    val savedTheme = sharedPreferences.getString("SAVED_THEME", PlayerTheme.DEFAULT.name)
    val initialTheme =
        try {
          PlayerTheme.valueOf(savedTheme ?: PlayerTheme.DEFAULT.name)
        } catch (e: Exception) {
          PlayerTheme.DEFAULT
        }
    mutableStateOf(initialTheme)
  }

  val changeAndSaveTheme = { newTheme: PlayerTheme ->
    currentTheme = newTheme
    sharedPreferences.edit().putString("SAVED_THEME", newTheme.name).apply()
  }

  Crossfade(targetState = currentTheme, label = "ThemeSwitcher", animationSpec = tween(420)) { theme ->
    when (theme) {
      PlayerTheme.DEFAULT -> {
        DefaultPlayerUI(
            viewModel = viewModel,
            onBack = onBack,
            onThemeChange = changeAndSaveTheme,
            activeTheme = theme,
        )
      }
      PlayerTheme.MODERN -> {
        ModernPlayerScreen(
            viewModel = viewModel, onBack = onBack, onThemeChange = changeAndSaveTheme)
      }
      PlayerTheme.WAVY -> {
        WavyPlayerScreen(
            viewModel = viewModel, onBack = onBack, onThemeChange = changeAndSaveTheme)
      }
    }
  }
}

@OptIn(
    ExperimentalFoundationApi::class,
    ExperimentalGlideComposeApi::class,
    ExperimentalLayoutApi::class,
)
@Composable
fun DefaultPlayerUI(
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onThemeChange: (PlayerTheme) -> Unit,
    activeTheme: PlayerTheme = PlayerTheme.DEFAULT,
) {
  val context = LocalContext.current
  val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
  val coroutineScope = rememberCoroutineScope()

  // Playback StateFlows
  val title by viewModel.recentlyPlayedTitle.collectAsState()
  val artist by viewModel.currentAudioArtist.collectAsState()
  val currentPath by viewModel.recentlyPlayedPath.collectAsState()
  val isPlaying by viewModel.isAudioPlaying.collectAsState()
  val currentPosition by viewModel.audioPosition.collectAsState()
  val duration by viewModel.audioDuration.collectAsState()
  val isShuffleEnabled by viewModel.isShuffleEnabled.collectAsState()
  val repeatMode by viewModel.audioRepeatMode.collectAsState()
  val favoritePaths by viewModel.favoriteAudioPaths.collectAsState()
  val offlineQueueList by viewModel.currentQueue.collectAsState()
  val currentQueueIndex by viewModel.currentQueueIndex.collectAsState()
  val timerRemainingSeconds by viewModel.sleepTimerRemainingSeconds.collectAsState()
  val sleepAtEndOfTrack by viewModel.sleepAtEndOfTrack.collectAsState()
  val isAudioBoosted by viewModel.musicBoostEnabled.collectAsState()
  val skipSilence by viewModel.skipSilence.collectAsState()
  val playbackSpeed by viewModel.audioPlaybackSpeed.collectAsState()
  val playbackPitch by viewModel.audioPlaybackPitch.collectAsState()
  val abLoopStartMs by viewModel.abLoopStartMs.collectAsState()
  val abLoopEndMs by viewModel.abLoopEndMs.collectAsState()
  val eqState by viewModel.audioEqState.collectAsState()

  val isFavorite = favoritePaths.contains(currentPath)
  val folderName = remember(currentPath) {
    if (currentPath.startsWith("/")) File(currentPath).parentFile?.name.orEmpty() else ""
  }

  // Stage & modal sheet state
  var activeStage by rememberSaveable { mutableStateOf(OfflinePlayerStage.PLAYER) }
  var showOptionsSheet by remember { mutableStateOf(false) }
  var showEqSheet by remember { mutableStateOf(false) }
  var showSpeedSheet by remember { mutableStateOf(false) }
  var showTimerSheet by remember { mutableStateOf(false) }
  var showPlaylistSheet by remember { mutableStateOf(false) }
  var showCreatePlaylistDialog by remember { mutableStateOf(false) }
  var showPropertiesDialog by remember { mutableStateOf(false) }
  var showDeleteConfirmDialog by remember { mutableStateOf(false) }
  var newPlaylistName by remember { mutableStateOf("") }
  var userPlaylists by remember { mutableStateOf(loadPlaylists(context)) }

  // Artwork & quality info
  var artByteArray by remember(currentPath) {
    mutableStateOf<ByteArray?>(OfflineArtworkManager.peekMemory(currentPath))
  }
  var isArtLoaded by remember(currentPath) { mutableStateOf(artByteArray != null) }
  var qualityInfo by remember(currentPath) { mutableStateOf<AudioQualityInfo?>(null) }
  var lyricsData by remember(currentPath) { mutableStateOf<OfflineLyricsData?>(null) }
  var isLoadingLyrics by remember(currentPath) { mutableStateOf(false) }
  var lyricsReloadTick by remember { mutableIntStateOf(0) }

  LaunchedEffect(currentPath, title) {
    if (currentPath.isNotEmpty()) {
      artByteArray = OfflineArtworkManager.getArtwork(context, currentPath, title = title)
      qualityInfo = extractAudioQuality(context, currentPath)
    } else {
      artByteArray = null
      qualityInfo = null
    }
    isArtLoaded = true
  }

  LaunchedEffect(currentPath, lyricsReloadTick) {
    if (currentPath.isNotEmpty()) {
      isLoadingLyrics = true
      lyricsData = loadOfflineLyrics(context, currentPath)
      isLoadingLyrics = false
    } else {
      lyricsData = null
      isLoadingLyrics = false
    }
  }

  val lrcPickerLauncher = rememberLauncherForActivityResult(
      contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri != null && currentPath.isNotEmpty()) {
      coroutineScope.launch {
        val ok = withContext(Dispatchers.IO) {
          runCatching {
            val content = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
              ?: return@runCatching false
            if (content.isBlank()) return@runCatching false
            offlineLyricFile(context, currentPath).writeText(content, Charsets.UTF_8)
            true
          }.getOrDefault(false)
        }
        if (ok) {
          lyricsReloadTick++
          Toast.makeText(context, context.getString(R.string.mps_lyrics_imported), Toast.LENGTH_SHORT).show()
        } else {
          Toast.makeText(context, context.getString(R.string.mps_lyrics_import_failed), Toast.LENGTH_SHORT).show()
        }
      }
    }
  }

  val artTheme = rememberOfflineArtworkVisualTheme(currentPath, artByteArray)
  val palette = rememberOfflinePlayerPalette(artTheme)
  val backdrop = rememberGlassBackdrop(palette.background)
  val animBgPrimary by animateColorAsState(palette.auroraPrimary, tween(500), label = "mpsBgPrimary")
  val animBgSecondary by animateColorAsState(palette.auroraSecondary, tween(500), label = "mpsBgSecondary")
  val animAccent by animateColorAsState(palette.accent, tween(400), label = "mpsAccent")

  BackHandler(enabled = activeStage != OfflinePlayerStage.PLAYER) {
    activeStage = OfflinePlayerStage.PLAYER
  }

  // Delete launcher
  val deleteLauncher = rememberLauncherForActivityResult(
      contract = ActivityResultContracts.StartIntentSenderForResult()
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      Toast.makeText(context, context.getString(R.string.mps_toast_deleted_success), Toast.LENGTH_SHORT).show()
      viewModel.pauseAudio()
      viewModel.refreshAudio()
      onBack()
    }
  }

  // Share helper
  val shareCurrentTrack: () -> Unit = {
    val uri = getAudioUriFromPath(context, currentPath)
    if (uri != null) {
      val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "audio/*"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, context.getString(R.string.mps_share_listening, title))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
      runCatching {
        context.startActivity(
            Intent.createChooser(shareIntent, context.getString(R.string.mps_share_audio_title))
        )
      }
    } else {
      Toast.makeText(context, context.getString(R.string.mps_toast_share_failed), Toast.LENGTH_SHORT).show()
    }
  }

  val openSystemEqualizer: () -> Unit = {
    runCatching {
      val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
        putExtra(AudioEffect.EXTRA_AUDIO_SESSION, viewModel.getAudioSessionId())
        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
      }
      context.startActivity(intent)
    }.onFailure {
      Toast.makeText(context, context.getString(R.string.mps_eq_system_unavailable), Toast.LENGTH_SHORT).show()
    }
  }

  // Keep software volume synced when boost toggles
  LaunchedEffect(isAudioBoosted) {
    if (isAudioBoosted) {
      audioManager.setStreamVolume(
          AudioManager.STREAM_MUSIC,
          audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
          0
      )
      viewModel.setCustomVolume(200)
    } else {
      viewModel.setCustomVolume(100)
    }
  }

  val soundFxActive = isAudioBoosted || eqState.enabled || eqState.bassBoostStrength > 0 || skipSilence
  val speedActive = abs(playbackSpeed - 1.0f) > 0.01f || abs(playbackPitch - 1.0f) > 0.01f
  val timerActive = timerRemainingSeconds > 0 || sleepAtEndOfTrack
  val abActive = abLoopStartMs != null

  // ── ROOT CONTAINER WITH ADAPTIVE AMBIENT BACKDROP (GLASS SOURCE + FOREGROUND) ─
  Box(
      modifier = Modifier
          .fillMaxSize()
          .background(palette.background)
  ) {
    // Sibling Layer 1: Recorded adaptive blurred artwork + aurora backdrop for Prismal Liquid Glass
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .clipToBounds()
            .glassBackdropSource(backdrop)
    ) {
      val blurredBmp = artTheme.blurredBitmap
      if (blurredBmp != null) {
        Image(
            bitmap = blurredBmp,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            filterQuality = FilterQuality.High,
            modifier = Modifier
                .fillMaxSize()
                .scale(1.28f)
                .alpha(if (backdrop.glassEnabled) (palette.blurredAlpha + 0.08f) else palette.blurredAlpha)
        )
      }
      Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    animBgPrimary.copy(alpha = if (palette.isDark) 0.44f else 0.34f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.25f, h * 0.24f),
                radius = w * 0.85f,
            ),
            radius = w * 0.85f,
            center = Offset(w * 0.25f, h * 0.24f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    animBgSecondary.copy(alpha = if (palette.isDark) 0.36f else 0.24f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.78f, h * 0.68f),
                radius = w * 0.80f,
            ),
            radius = w * 0.80f,
            center = Offset(w * 0.78f, h * 0.68f),
        )
      }
      val veil78 = if (backdrop.glassEnabled) 0.72f else if (palette.isDark) 0.90f else 0.94f
      val veil100 = if (backdrop.glassEnabled) 0.84f else 1.0f
      Box(
          modifier = Modifier
              .fillMaxSize()
              .background(
                  Brush.verticalGradient(
                      0.0f to animBgPrimary.copy(alpha = if (palette.isDark) 0.36f else 0.30f),
                      0.42f to animBgSecondary.copy(alpha = if (palette.isDark) 0.22f else 0.14f),
                      0.78f to palette.background.copy(alpha = veil78),
                      1.0f to palette.background.copy(alpha = veil100),
                  )
              )
      )
    }

    // Sibling Layer 2: Foreground Player Shell (refracts Layer 1 in Liquid Glass mode)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
      Spacer(modifier = Modifier.height(6.dp))

      // ── TOP BAR ─────────────────────────────────────────────────────────────
      Row(
          modifier = Modifier
              .widthIn(max = 560.dp)
              .fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
      ) {
        GlassCircleButton(
            backdrop = backdrop,
            onClick = onBack,
            contentDescription = stringResource(R.string.sett_cd_back),
            size = 44.dp,
        ) {
          Icon(
              imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_chevron_down),
              contentDescription = null,
              tint = palette.onSurface,
              modifier = Modifier.size(24.dp)
          )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Text(
              text = stringResource(R.string.mps_now_playing).uppercase(Locale.US),
              style = MaterialTheme.typography.labelSmall,
              letterSpacing = 1.2.sp,
              fontWeight = FontWeight.Bold,
              color = animAccent
          )
          Text(
              text = if (folderName.isNotBlank()) folderName else artist.ifEmpty { "VidMax" },
              style = MaterialTheme.typography.labelMedium,
              color = palette.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis
          )
        }

        GlassCircleButton(
            backdrop = backdrop,
            onClick = { showOptionsSheet = true },
            contentDescription = stringResource(R.string.mps_options_title),
            size = 44.dp,
        ) {
          Icon(
              imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_dots_vertical),
              contentDescription = null,
              tint = palette.onSurface,
              modifier = Modifier.size(22.dp)
          )
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // ── 3-STAGE SEGMENTED SWITCHER (Player | Lyrics | Queue) ────────────────
      OfflineStageSwitcher(
          activeStage = activeStage,
          backdrop = backdrop,
          palette = palette,
          accentColor = animAccent,
          onSelect = { activeStage = it },
          modifier = Modifier
              .widthIn(max = 380.dp)
              .fillMaxWidth()
      )

      Spacer(modifier = Modifier.height(12.dp))

      // ── STAGE CONTENT ───────────────────────────────────────────────────────
      AnimatedContent(
          targetState = activeStage,
          transitionSpec = {
            VidMaxMotion.tabGlide(forward = targetState.ordinal >= initialState.ordinal)
          },
          modifier = Modifier
              .weight(1f)
              .widthIn(max = 560.dp)
              .fillMaxWidth(),
          label = "offlineStageContent"
      ) { stage ->
        when (stage) {
          OfflinePlayerStage.PLAYER -> {
            OfflinePlayerStageView(
                title = title,
                artist = artist,
                folderName = folderName,
                currentPath = currentPath,
                isPlaying = isPlaying,
                currentPosition = currentPosition,
                duration = duration,
                isShuffleEnabled = isShuffleEnabled,
                repeatMode = repeatMode,
                isFavorite = isFavorite,
                artByteArray = artByteArray,
                isArtLoaded = isArtLoaded,
                qualityInfo = qualityInfo,
                backdrop = backdrop,
                palette = palette,
                accentColor = animAccent,
                abLoopStartMs = abLoopStartMs,
                abLoopEndMs = abLoopEndMs,
                soundFxActive = soundFxActive,
                speedActive = speedActive,
                playbackSpeed = playbackSpeed,
                timerActive = timerActive,
                timerRemainingSeconds = timerRemainingSeconds,
                sleepAtEndOfTrack = sleepAtEndOfTrack,
                abActive = abActive,
                formatDurationFn = { ms -> viewModel.formatDuration(ms) },
                onTogglePlayPause = { viewModel.toggleAudio() },
                onPrevious = { viewModel.playPreviousAudio() },
                onNext = { viewModel.playNextAudio() },
                onSeekTo = { pos -> viewModel.seekAudio(pos) },
                onSeekBy = { delta -> viewModel.seekAudioBy(delta) },
                onToggleShuffle = { viewModel.toggleShuffle() },
                onToggleRepeat = { viewModel.toggleRepeat() },
                onToggleFavorite = { viewModel.toggleFavorite(currentPath) },
                onShare = shareCurrentTrack,
                onAddToPlaylist = {
                  userPlaylists = loadPlaylists(context)
                  showPlaylistSheet = true
                },
                onOpenSoundEq = { showEqSheet = true },
                onOpenSpeed = { showSpeedSheet = true },
                onOpenTimer = { showTimerSheet = true },
                onTapAbLoop = { viewModel.markAbLoopPoint() },
                onClearAbLoop = { viewModel.clearAbLoop() },
            )
          }
          OfflinePlayerStage.LYRICS -> {
            OfflineLyricsStageView(
                lyricsData = lyricsData,
                isLoading = isLoadingLyrics,
                currentPositionMs = currentPosition,
                backdrop = backdrop,
                palette = palette,
                accentColor = animAccent,
                onSeekTo = { pos -> viewModel.seekAudio(pos) },
                onImportLyrics = {
                  lrcPickerLauncher.launch(arrayOf("text/plain", "application/octet-stream", "*/*"))
                },
                onClearImported = {
                  runCatching { offlineLyricFile(context, currentPath).delete() }
                  lyricsReloadTick++
                },
                hasImportedFile = remember(currentPath, lyricsReloadTick) {
                  currentPath.isNotEmpty() && offlineLyricFile(context, currentPath).isFile
                },
            )
          }
          OfflinePlayerStage.QUEUE -> {
            OfflineQueueStageView(
                queueList = offlineQueueList,
                currentQueueIndex = currentQueueIndex,
                backdrop = backdrop,
                palette = palette,
                accentColor = animAccent,
                formatDurationFn = { ms -> viewModel.formatDuration(ms) },
                onPlayIndex = { idx -> viewModel.playAudioFromList(offlineQueueList, idx) },
                onMoveUp = { idx -> viewModel.moveQueueItem(idx, idx - 1) },
                onMoveDown = { idx -> viewModel.moveQueueItem(idx, idx + 1) },
                onRemove = { idx -> viewModel.removeQueueItemAt(idx) },
                onShuffleUpcoming = { viewModel.shuffleUpcomingQueue() },
            )
          }
        }
      }
    }
  }

  // ── PLAYER OPTIONS BOTTOM SHEET ─────────────────────────────────────────────
  if (showOptionsSheet) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { showOptionsSheet = false },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
      Column(
          modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 20.dp)
              .padding(bottom = 20.dp)
              .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        Text(
            text = stringResource(R.string.mps_options_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 4.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp)),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
          PlayerSheetActionRow(
              iconRes = R.drawable.ic_tabler_playlist_add,
              title = stringResource(R.string.mps_add_to_playlist),
              onClick = {
                showOptionsSheet = false
                userPlaylists = loadPlaylists(context)
                showPlaylistSheet = true
              }
          )
          PlayerSheetActionRow(
              iconRes = R.drawable.ic_tabler_adjustments,
              title = stringResource(R.string.mps_eq_title),
              onClick = {
                showOptionsSheet = false
                showEqSheet = true
              }
          )
          PlayerSheetActionRow(
              iconRes = R.drawable.ic_tabler_info_circle,
              title = stringResource(R.string.mps_menu_properties),
              onClick = {
                showOptionsSheet = false
                showPropertiesDialog = true
              }
          )
          PlayerSheetActionRow(
              iconRes = R.drawable.ic_tabler_share,
              title = stringResource(R.string.mps_share_audio_title),
              onClick = {
                showOptionsSheet = false
                shareCurrentTrack()
              }
          )
          PlayerSheetActionRow(
              iconRes = R.drawable.ic_tabler_trash,
              title = stringResource(R.string.mps_menu_delete),
              tint = MaterialTheme.colorScheme.error,
              onClick = {
                showOptionsSheet = false
                showDeleteConfirmDialog = true
              }
          )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.mps_visual_style_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp)
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          val styles = listOf(
              PlayerTheme.DEFAULT to stringResource(R.string.mps_theme_default),
              PlayerTheme.MODERN to stringResource(R.string.mps_theme_modern),
              PlayerTheme.WAVY to stringResource(R.string.mps_theme_wavy),
          )
          styles.forEach { (theme, label) ->
            FilterChip(
                selected = activeTheme == theme,
                onClick = {
                  showOptionsSheet = false
                  onThemeChange(theme)
                },
                label = { Text(label) },
                leadingIcon = if (activeTheme == theme) {
                  {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                  }
                } else null
            )
          }
        }
      }
    }
  }

  // ── SOUND & EQUALIZER BOTTOM SHEET ──────────────────────────────────────────
  if (showEqSheet) {
    SoundEqualizerBottomSheet(
        eqState = eqState,
        isAudioBoosted = isAudioBoosted,
        skipSilence = skipSilence,
        onDismiss = { showEqSheet = false },
        onToggleEq = { viewModel.setEqualizerEnabled(it) },
        onSelectPreset = { viewModel.setEqualizerPreset(it) },
        onBandChange = { band, level -> viewModel.setEqualizerBandLevel(band, level) },
        onBassBoostChange = { viewModel.setBassBoostStrength(it) },
        onToggleLoudnessBoost = {
          viewModel.toggleMusicBoost()
        },
        onToggleSkipSilence = { viewModel.setSkipSilence(it) },
        onOpenSystemEq = openSystemEqualizer,
    )
  }

  // ── SPEED & PITCH BOTTOM SHEET ──────────────────────────────────────────────
  if (showSpeedSheet) {
    SpeedPitchBottomSheet(
        speed = playbackSpeed,
        pitch = playbackPitch,
        onDismiss = { showSpeedSheet = false },
        onSpeedChange = { viewModel.setAudioPlaybackSpeed(it) },
        onPitchChange = { viewModel.setAudioPlaybackPitch(it) },
        onReset = { viewModel.resetAudioSpeedAndPitch() },
    )
  }

  // ── SLEEP TIMER BOTTOM SHEET ────────────────────────────────────────────────
  if (showTimerSheet) {
    SleepTimerBottomSheet(
        remainingSeconds = timerRemainingSeconds,
        sleepAtEndOfTrack = sleepAtEndOfTrack,
        onDismiss = { showTimerSheet = false },
        onSelectMinutes = { viewModel.setSleepTimer(it) },
        onToggleEndOfTrack = { viewModel.setSleepAtEndOfTrack(it) },
        onAddMinutes = { viewModel.addSleepTimerMinutes(it) },
    )
  }

  // ── ADD TO PLAYLIST BOTTOM SHEET ────────────────────────────────────────────
  if (showPlaylistSheet) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { showPlaylistSheet = false },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
      Column(
          modifier = Modifier
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(horizontal = 20.dp)
              .padding(bottom = 20.dp)
      ) {
        Text(
            text = stringResource(R.string.msc_dialog_add_to_playlist_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        FilledTonalButton(
            onClick = {
              showPlaylistSheet = false
              showCreatePlaylistDialog = true
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp)
        ) {
          Icon(
              imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_plus),
              contentDescription = null,
              modifier = Modifier.size(18.dp)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(stringResource(R.string.msc_create_new_playlist), fontWeight = FontWeight.SemiBold)
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (userPlaylists.isEmpty()) {
          Text(
              text = stringResource(R.string.msc_empty_playlists),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
              modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp)
          )
        } else {
          LazyColumn(
              modifier = Modifier.heightIn(max = 300.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp)
          ) {
            itemsIndexed(userPlaylists) { idx, playlist ->
              val alreadyIn = playlist.paths.contains(currentPath)
              Row(
                  modifier = Modifier
                      .fillMaxWidth()
                      .clip(RoundedCornerShape(14.dp))
                      .background(MaterialTheme.colorScheme.surfaceContainer)
                      .clickable {
                        if (currentPath.isNotEmpty() && !alreadyIn) {
                          val updated = userPlaylists.toMutableList()
                          updated[idx] = playlist.copy(paths = (playlist.paths + currentPath).distinct())
                          userPlaylists = updated
                          savePlaylists(context, updated)
                          Toast.makeText(
                              context,
                              context.getString(R.string.msc_toast_added_to_playlist, playlist.name),
                              Toast.LENGTH_SHORT
                          ).show()
                        }
                        showPlaylistSheet = false
                      }
                      .padding(horizontal = 14.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically
              ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_playlist),
                    contentDescription = null,
                    tint = if (alreadyIn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(playlist.name, fontWeight = FontWeight.SemiBold)
                  Text(
                      text = pluralStringResource(R.plurals.msc_songs_count, playlist.paths.size, playlist.paths.size),
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
                if (alreadyIn) {
                  Icon(
                      imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check),
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(18.dp)
                  )
                }
              }
            }
          }
        }
      }
    }
  }

  // ── CREATE PLAYLIST DIALOG ──────────────────────────────────────────────────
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
          )
        },
        confirmButton = {
          TextButton(onClick = {
            if (newPlaylistName.isNotBlank()) {
              val paths = if (currentPath.isNotEmpty()) listOf(currentPath) else emptyList()
              val updated = loadPlaylists(context).toMutableList().apply {
                add(VidMaxPlaylist(newPlaylistName.trim(), paths))
              }
              userPlaylists = updated
              savePlaylists(context, updated)
              val createdName = newPlaylistName.trim()
              newPlaylistName = ""
              showCreatePlaylistDialog = false
              Toast.makeText(
                  context,
                  context.getString(R.string.msc_toast_added_to_playlist, createdName),
                  Toast.LENGTH_SHORT
              ).show()
            }
          }) {
            Text(stringResource(R.string.msc_action_create), fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { showCreatePlaylistDialog = false }) {
            Text(stringResource(R.string.msc_action_cancel))
          }
        }
    )
  }

  // ── DELETE CONFIRM DIALOG ───────────────────────────────────────────────────
  if (showDeleteConfirmDialog) {
    AlertDialog(
        onDismissRequest = { showDeleteConfirmDialog = false },
        title = { Text(stringResource(R.string.mps_dialog_delete_title), fontWeight = FontWeight.Bold) },
        text = { Text(stringResource(R.string.mps_dialog_delete_msg, title)) },
        confirmButton = {
          TextButton(onClick = {
            showDeleteConfirmDialog = false
            try {
              val uri = getAudioUriFromPath(context, currentPath)
              val file = File(currentPath)
              var deleted = false
              if (file.exists() && file.delete()) deleted = true
              else if (uri != null) deleted = context.contentResolver.delete(uri, null, null) > 0
              if (deleted) {
                Toast.makeText(context, context.getString(R.string.mps_toast_deleted), Toast.LENGTH_SHORT).show()
                viewModel.pauseAudio()
                viewModel.refreshAudio()
                onBack()
              } else {
                Toast.makeText(context, context.getString(R.string.mps_toast_delete_failed), Toast.LENGTH_SHORT).show()
              }
            } catch (e: SecurityException) {
              val uri = getAudioUriFromPath(context, currentPath)
              if (uri != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                  val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                  deleteLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                  val recoverable = e as? RecoverableSecurityException
                  recoverable?.userAction?.actionIntent?.let { intent ->
                    deleteLauncher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
                  }
                } else {
                  Toast.makeText(context, context.getString(R.string.mps_toast_permission_denied), Toast.LENGTH_LONG).show()
                }
              }
            } catch (e: Exception) {
              Toast.makeText(
                  context,
                  context.getString(R.string.mps_toast_error_generic, e.message.orEmpty()),
                  Toast.LENGTH_SHORT
              ).show()
            }
          }) {
            Text(stringResource(R.string.mps_action_delete), color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          TextButton(onClick = { showDeleteConfirmDialog = false }) {
            Text(stringResource(R.string.mps_action_cancel))
          }
        }
    )
  }

  // ── PROPERTIES DIALOG ───────────────────────────────────────────────────────
  if (showPropertiesDialog) {
    val file = File(currentPath)
    val unknownSize = stringResource(R.string.mps_unknown_size)
    val fileSizeMb = if (file.exists()) {
      String.format(Locale.US, "%.2f MB", file.length() / (1024.0 * 1024.0))
    } else unknownSize
    AlertDialog(
        onDismissRequest = { showPropertiesDialog = false },
        title = { Text(stringResource(R.string.mps_dialog_properties_title), fontWeight = FontWeight.Bold) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.mps_prop_title, title), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.mps_prop_artist, artist), style = MaterialTheme.typography.bodyMedium)
            qualityInfo?.let { q ->
              Text(
                  text = stringResource(R.string.mps_prop_quality, q.badgeText()),
                  style = MaterialTheme.typography.bodyMedium
              )
            }
            Text(stringResource(R.string.mps_prop_size, fileSizeMb), style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.mps_prop_path, currentPath),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        },
        confirmButton = {
          TextButton(onClick = { showPropertiesDialog = false }) {
            Text(stringResource(R.string.mps_action_close), fontWeight = FontWeight.Bold)
          }
        }
    )
  }
}

@Composable
private fun OfflineStageSwitcher(
    activeStage: OfflinePlayerStage,
    backdrop: GlassBackdropState,
    palette: OfflinePlayerPalette,
    accentColor: Color,
    onSelect: (OfflinePlayerStage) -> Unit,
    modifier: Modifier = Modifier,
) {
  val items = listOf(
      OfflinePlayerStage.PLAYER to stringResource(R.string.omp_tab_player),
      OfflinePlayerStage.LYRICS to stringResource(R.string.omp_tab_lyrics),
      OfflinePlayerStage.QUEUE to stringResource(R.string.mps_queue),
  )
  val selectedIndex = items.indexOfFirst { it.first == activeStage }.coerceAtLeast(0)

  PrismalLiquidSegmentedBar(
      backdrop = backdrop,
      segmentCount = items.size,
      selectedIndex = selectedIndex,
      onSelected = { idx ->
        onSelect(items.getOrElse(idx) { items.first() }.first)
      },
      height = 42.dp,
      modifier = modifier,
  ) { index, isSelected ->
    val label = items[index].second
    val tint by animateColorAsState(
        targetValue = when {
          isSelected && backdrop.glassEnabled -> palette.onSurface
          isSelected -> accentColor
          else -> palette.onSurfaceVariant
        },
        animationSpec = tween(180),
        label = "stageTint"
    )
    Text(
        text = label,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
        color = tint,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 6.dp),
    )
  }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalGlideComposeApi::class)
@Composable
private fun OfflinePlayerStageView(
    title: String,
    artist: String,
    folderName: String,
    currentPath: String,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long,
    isShuffleEnabled: Boolean,
    repeatMode: LoopMode,
    isFavorite: Boolean,
    artByteArray: ByteArray?,
    isArtLoaded: Boolean,
    qualityInfo: AudioQualityInfo?,
    backdrop: GlassBackdropState,
    palette: OfflinePlayerPalette,
    accentColor: Color,
    abLoopStartMs: Long?,
    abLoopEndMs: Long?,
    soundFxActive: Boolean,
    speedActive: Boolean,
    playbackSpeed: Float,
    timerActive: Boolean,
    timerRemainingSeconds: Int,
    sleepAtEndOfTrack: Boolean,
    abActive: Boolean,
    formatDurationFn: (Long) -> String,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShare: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenSoundEq: () -> Unit,
    onOpenSpeed: () -> Unit,
    onOpenTimer: () -> Unit,
    onTapAbLoop: () -> Unit,
    onClearAbLoop: () -> Unit,
) {
  val coroutineScope = rememberCoroutineScope()
  var doubleTapHint by remember { mutableStateOf<String?>(null) }
  var swipeAccum by remember { mutableFloatStateOf(0f) }
  val artOverlayBackdrop = rememberGlassBackdrop(palette.surfaceContainerHigh)

  val baseScale by animateFloatAsState(
      targetValue = if (isPlaying) 1.0f else 0.90f,
      animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessLow),
      label = "albumBaseScale"
  )
  val infiniteTransition = rememberInfiniteTransition(label = "artBreath")
  val breathScale by infiniteTransition.animateFloat(
      initialValue = 1.0f,
      targetValue = if (isPlaying) 1.015f else 1.0f,
      animationSpec = infiniteRepeatable(
          animation = tween(2600, easing = EaseInOutSine),
          repeatMode = RepeatMode.Reverse
      ),
      label = "artBreathScale"
  )

  Column(
      modifier = Modifier.fillMaxSize(),
      horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Spacer(modifier = Modifier.weight(0.6f))

    // ── Expressive Artwork Card (swipe prev/next, double-tap ±10s) ──────────
    Box(
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .aspectRatio(1f)
            .scale(if (isPlaying) baseScale * breathScale else baseScale)
            .shadow(
                elevation = if (isPlaying) 24.dp else 10.dp,
                shape = RoundedCornerShape(32.dp),
                ambientColor = accentColor.copy(alpha = 0.45f),
                spotColor = accentColor.copy(alpha = 0.55f),
            )
            .clip(RoundedCornerShape(32.dp))
            .background(palette.surfaceContainerHigh)
            .pointerInput(currentPath) {
              detectHorizontalDragGestures(
                  onDragStart = { swipeAccum = 0f },
                  onDragEnd = {
                    if (swipeAccum > 140f) onPrevious()
                    else if (swipeAccum < -140f) onNext()
                    swipeAccum = 0f
                  },
                  onDragCancel = { swipeAccum = 0f },
                  onHorizontalDrag = { _, dragAmount -> swipeAccum += dragAmount }
              )
            }
            .pointerInput(currentPath) {
              detectTapGestures(
                  onDoubleTap = { offset ->
                    val isLeft = offset.x < size.width / 2f
                    onSeekBy(if (isLeft) -10_000L else 10_000L)
                    doubleTapHint = if (isLeft) "-10s" else "+10s"
                    coroutineScope.launch {
                      delay(700)
                      doubleTapHint = null
                    }
                  }
              )
            },
        contentAlignment = Alignment.Center
    ) {
      // Sibling 1 inside artwork card: captured for overlay pills to refract real artwork
      Box(
          modifier = Modifier
              .fillMaxSize()
              .glassBackdropSource(artOverlayBackdrop)
      ) {
        Crossfade(targetState = currentPath, label = "offlineArtCrossfade") { pathKey ->
          if (isArtLoaded && artByteArray != null) {
            GlideImage(
                model = artByteArray,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            ) { req ->
              req.diskCacheStrategy(DiskCacheStrategy.ALL)
                  .signature(ObjectKey(pathKey))
                  .override(600)
            }
          } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.linearGradient(
                            listOf(
                                palette.surfaceContainerHigh,
                                palette.accentContainer.copy(alpha = 0.65f)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
              Icon(
                  imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_music),
                  contentDescription = null,
                  tint = accentColor.copy(alpha = 0.65f),
                  modifier = Modifier.size(92.dp)
              )
            }
          }
        }
      }

      // Luminous glass inner rim on artwork frame
      Box(
          modifier = Modifier
              .matchParentSize()
              .border(
                  width = 1.dp,
                  brush = Brush.linearGradient(
                      colors = listOf(
                          Color.White.copy(alpha = if (palette.isDark) 0.28f else 0.56f),
                          Color.White.copy(alpha = 0.05f),
                          accentColor.copy(alpha = 0.22f),
                      )
                  ),
                  shape = RoundedCornerShape(32.dp),
              )
      )

      // Audio Quality Badge Pill (Liquid Glass over artwork / dark pill in Normal mode)
      qualityInfo?.let { info ->
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp)
                .glassSurfaceBackdrop(
                    backdrop = artOverlayBackdrop,
                    isDark = true,
                    fallbackColor = Color.Black.copy(alpha = 0.56f),
                    cornerRadius = Dp.Unspecified,
                    blurRadius = 12.dp,
                    stroke = GlassEdgeStrokes.CapsuleDark,
                    glossAlpha = 0.90f,
                )
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
          Text(
              text = info.badgeText(),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.SemiBold,
              color = Color.White,
          )
        }
      }

      // Double-tap ±10s overlay pill
      androidx.compose.animation.AnimatedVisibility(
          visible = doubleTapHint != null,
          enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.85f),
          exit = fadeOut(tween(220)) + scaleOut(targetScale = 0.9f),
      ) {
        Box(
            modifier = Modifier
                .glassSurfaceBackdrop(
                    backdrop = artOverlayBackdrop,
                    isDark = true,
                    fallbackColor = Color.Black.copy(alpha = 0.68f),
                    cornerRadius = Dp.Unspecified,
                    blurRadius = 14.dp,
                    stroke = GlassEdgeStrokes.CapsuleDark,
                    glossAlpha = 0.95f,
                )
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
          Text(
              text = doubleTapHint.orEmpty(),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = Color.White,
          )
        }
      }
    }

    Spacer(modifier = Modifier.weight(0.7f))

    // ── Song Title, Artist & Liquid Glass Action Buttons ────────────────────
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
      Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
        Text(
            text = title.ifEmpty { stringResource(R.string.mps_unknown_song) },
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = palette.onSurface,
            maxLines = 1,
            modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = buildString {
              append(artist.ifEmpty { stringResource(R.string.main_default_artist) })
              if (folderName.isNotBlank()) append(" · $folderName")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = palette.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        GlassCircleButton(
            backdrop = backdrop,
            onClick = onAddToPlaylist,
            contentDescription = stringResource(R.string.mps_add_to_playlist),
            size = 40.dp,
        ) {
          Icon(
              imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_playlist_add),
              contentDescription = null,
              tint = palette.onSurface,
              modifier = Modifier.size(20.dp)
          )
        }
        GlassCircleButton(
            backdrop = backdrop,
            onClick = onShare,
            contentDescription = stringResource(R.string.mps_share_audio_title),
            size = 40.dp,
        ) {
          Icon(
              imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_share),
              contentDescription = null,
              tint = palette.onSurface,
              modifier = Modifier.size(19.dp)
          )
        }
        val favScale by animateFloatAsState(
            targetValue = if (isFavorite) 1.12f else 1f,
            animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
            label = "favScale"
        )
        GlassSquircleDockButton(
            backdrop = backdrop,
            onClick = onToggleFavorite,
            active = isFavorite,
            activeTint = palette.favoriteColor,
            normalActiveBg = palette.favoriteColor.copy(alpha = 0.16f),
            normalInactiveBg = palette.surfaceContainerHigh,
            contentDescription = "Favorite",
            modifier = Modifier.size(40.dp).scale(favScale),
            height = 40.dp,
            cornerRadius = 20.dp,
        ) {
          Icon(
              imageVector = ImageVector.vectorResource(
                  if (isFavorite) R.drawable.ic_tabler_heart_filled else R.drawable.ic_tabler_heart
              ),
              contentDescription = null,
              tint = if (isFavorite) palette.favoriteColor else palette.onSurface,
              modifier = Modifier.size(20.dp)
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(18.dp))

    // ── Material 3 Expressive Wavy Seekbar with A–B Markers ─────────────────
    ExpressiveWavySeekbar(
        currentPosition = currentPosition,
        duration = duration,
        isPlaying = isPlaying,
        accentColor = accentColor,
        trackInactiveColor = palette.onSurface.copy(alpha = 0.16f),
        textColor = palette.onSurfaceVariant,
        abLoopStartMs = abLoopStartMs,
        abLoopEndMs = abLoopEndMs,
        formatDurationFn = formatDurationFn,
        onSeekTo = onSeekTo,
    )

    Spacer(modifier = Modifier.height(18.dp))

    // ── Expressive Morphing Liquid Glass Transport Controls ─────────────────
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
      // Shuffle
      GlassSquircleDockButton(
          backdrop = backdrop,
          onClick = onToggleShuffle,
          active = isShuffleEnabled,
          activeTint = accentColor,
          normalActiveBg = accentColor.copy(alpha = 0.22f),
          normalInactiveBg = palette.surfaceContainer.copy(alpha = 0.65f),
          contentDescription = "Shuffle",
          modifier = Modifier.size(46.dp),
          height = 46.dp,
          cornerRadius = 23.dp,
      ) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_arrows_shuffle),
            contentDescription = null,
            tint = if (isShuffleEnabled) accentColor else palette.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
      }

      // Previous
      GlassCircleButton(
          backdrop = backdrop,
          onClick = onPrevious,
          contentDescription = "Previous",
          size = 54.dp,
      ) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_player_skip_back),
            contentDescription = null,
            tint = palette.onSurface,
            modifier = Modifier.size(26.dp)
        )
      }

      // Morphing Hero Play / Pause button (circle when paused -> squircle when playing) + Liquid Glass
      val heroRadius by animateDpAsState(
          targetValue = if (isPlaying) 22.dp else 36.dp,
          animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
          label = "playCornerMorph"
      )
      val heroScale by animateFloatAsState(
          targetValue = if (isPlaying) 1.0f else 0.96f,
          animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow),
          label = "playScaleMorph"
      )
      GlassMorphHeroButton(
          backdrop = backdrop,
          onClick = onTogglePlayPause,
          cornerRadius = heroRadius,
          accentColor = accentColor,
          contentDescription = "Play/Pause",
          modifier = Modifier
              .width(72.dp)
              .scale(heroScale),
          height = 72.dp,
      ) {
        Crossfade(targetState = isPlaying, animationSpec = tween(180, easing = VidMaxMotion.GlideEasing), label = "playIcon") { playing ->
          Icon(
              painter = painterResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play),
              contentDescription = null,
              tint = palette.onAccent,
              modifier = Modifier.size(32.dp)
          )
        }
      }

      // Next
      GlassCircleButton(
          backdrop = backdrop,
          onClick = onNext,
          contentDescription = "Next",
          size = 54.dp,
      ) {
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_player_skip_forward),
            contentDescription = null,
            tint = palette.onSurface,
            modifier = Modifier.size(26.dp)
        )
      }

      // Repeat
      val repeatActive = repeatMode != LoopMode.NONE
      GlassSquircleDockButton(
          backdrop = backdrop,
          onClick = onToggleRepeat,
          active = repeatActive,
          activeTint = accentColor,
          normalActiveBg = accentColor.copy(alpha = 0.22f),
          normalInactiveBg = palette.surfaceContainer.copy(alpha = 0.65f),
          contentDescription = "Repeat",
          modifier = Modifier.size(46.dp),
          height = 46.dp,
          cornerRadius = 23.dp,
      ) {
        Icon(
            imageVector = ImageVector.vectorResource(
                if (repeatMode == LoopMode.ONE) R.drawable.ic_tabler_repeat_once else R.drawable.ic_tabler_repeat
            ),
            contentDescription = null,
            tint = if (repeatActive) accentColor else palette.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
      }
    }

    Spacer(modifier = Modifier.height(22.dp))

    // ── Liquid Glass Feature Chips Dock ─────────────────────────────────────
    val timerLabel = when {
      sleepAtEndOfTrack -> stringResource(R.string.mps_timer_end_short)
      timerRemainingSeconds > 0 -> formatCountdown(timerRemainingSeconds)
      else -> stringResource(R.string.mps_chip_timer)
    }
    val abLabel = when {
      abLoopStartMs != null && abLoopEndMs != null -> stringResource(R.string.mps_ab_active)
      abLoopStartMs != null -> stringResource(R.string.mps_ab_set_b)
      else -> stringResource(R.string.mps_ab_loop)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
      PlayerFeatureChip(
          iconRes = R.drawable.ic_tabler_adjustments,
          label = stringResource(R.string.mps_chip_eq),
          active = soundFxActive,
          backdrop = backdrop,
          palette = palette,
          accentColor = accentColor,
          onClick = onOpenSoundEq,
      )
      PlayerFeatureChip(
          iconRes = R.drawable.ic_tabler_gauge,
          label = if (speedActive) formatSpeedBadge(playbackSpeed) else stringResource(R.string.mps_chip_speed),
          active = speedActive,
          backdrop = backdrop,
          palette = palette,
          accentColor = accentColor,
          onClick = onOpenSpeed,
      )
      PlayerFeatureChip(
          iconRes = R.drawable.ic_tabler_clock,
          label = timerLabel,
          active = timerActive,
          backdrop = backdrop,
          palette = palette,
          accentColor = accentColor,
          onClick = onOpenTimer,
      )
      PlayerFeatureChip(
          iconRes = R.drawable.ic_tabler_repeat,
          label = abLabel,
          active = abActive,
          backdrop = backdrop,
          palette = palette,
          accentColor = accentColor,
          onClick = onTapAbLoop,
      )
      if (abActive) {
        GlassCircleButton(
            backdrop = backdrop,
            onClick = onClearAbLoop,
            contentDescription = stringResource(R.string.mps_ab_clear),
            size = 36.dp,
        ) {
          Icon(
              imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_x),
              contentDescription = null,
              tint = palette.onSurfaceVariant,
              modifier = Modifier.size(16.dp)
          )
        }
      }
    }
  }
}

@Composable
private fun ExpressiveWavySeekbar(
    currentPosition: Long,
    duration: Long,
    isPlaying: Boolean,
    accentColor: Color,
    trackInactiveColor: Color,
    textColor: Color,
    abLoopStartMs: Long?,
    abLoopEndMs: Long?,
    formatDurationFn: (Long) -> String,
    onSeekTo: (Long) -> Unit,
) {
  var isDragging by remember { mutableStateOf(false) }
  var dragFraction by remember { mutableFloatStateOf(0f) }
  val safeDuration = duration.coerceAtLeast(1L)
  val rawProgress = (currentPosition.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
  val coroutineScope = rememberCoroutineScope()

  val animatedProgress by animateFloatAsState(
      targetValue = rawProgress,
      animationSpec = if (isDragging) snap() else tween(260, easing = LinearEasing),
      label = "wavySeekProgress"
  )
  val displayProgress = if (isDragging) dragFraction else animatedProgress
  val displayPos = if (isDragging) (dragFraction * safeDuration).toLong() else currentPosition

  val waveAmp by animateFloatAsState(
      targetValue = if (isPlaying && !isDragging) 1f else 0f,
      animationSpec = tween(320),
      label = "waveAmp"
  )
  val infinite = rememberInfiniteTransition(label = "wavePhase")
  val phase by infinite.animateFloat(
      initialValue = 0f,
      targetValue = (2.0 * PI).toFloat(),
      animationSpec = infiniteRepeatable(
          animation = tween(1700, easing = LinearEasing),
          repeatMode = RepeatMode.Restart
      ),
      label = "wavePhaseVal"
  )

  Column(modifier = Modifier.fillMaxWidth()) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(safeDuration) {
              detectTapGestures(
                  onPress = { offset ->
                    isDragging = true
                    dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                    onSeekTo((dragFraction * safeDuration).toLong())
                    tryAwaitRelease()
                    coroutineScope.launch {
                      delay(150)
                      isDragging = false
                    }
                  }
              )
            }
            .pointerInput(safeDuration) {
              detectDragGestures(
                  onDragStart = { offset ->
                    isDragging = true
                    dragFraction = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                  },
                  onDragEnd = {
                    onSeekTo((dragFraction * safeDuration).toLong())
                    coroutineScope.launch {
                      delay(150)
                      isDragging = false
                    }
                  },
                  onDragCancel = { isDragging = false },
                  onDrag = { change, _ ->
                    change.consume()
                    dragFraction = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                  }
              )
            }
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val centerY = size.height / 2f
        val thumbX = (size.width * displayProgress).coerceIn(0f, size.width)
        val strokePx = 4.dp.toPx()

        // Inactive track
        drawLine(
            color = trackInactiveColor,
            start = Offset(thumbX, centerY),
            end = Offset(size.width, centerY),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )

        // A–B loop highlight segment
        if (duration > 0L && abLoopStartMs != null) {
          val aX = ((abLoopStartMs.toFloat() / safeDuration) * size.width).coerceIn(0f, size.width)
          if (abLoopEndMs != null && abLoopEndMs > abLoopStartMs) {
            val bX = ((abLoopEndMs.toFloat() / safeDuration) * size.width).coerceIn(0f, size.width)
            drawLine(
                color = accentColor.copy(alpha = 0.35f),
                start = Offset(aX, centerY),
                end = Offset(bX, centerY),
                strokeWidth = strokePx * 2.4f,
                cap = StrokeCap.Round
            )
            drawCircle(color = accentColor, radius = 4.dp.toPx(), center = Offset(bX, centerY))
          }
          drawCircle(color = accentColor, radius = 4.dp.toPx(), center = Offset(aX, centerY))
        }

        // Active wavy track
        if (thumbX > 2f) {
          val ampPx = 3.2.dp.toPx() * waveAmp
          val wavelengthPx = 28.dp.toPx()
          val path = Path()
          var x = 0f
          val step = 3f
          while (x <= thumbX) {
            val y = centerY + sin(((x / wavelengthPx) * 2.0 * PI) - phase).toFloat() * ampPx
            if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
            x += step
          }
          drawPath(
              path = path,
              color = accentColor,
              style = Stroke(width = strokePx, cap = StrokeCap.Round)
          )
        }

        // Pill vertical thumb (M3 expressive)
        val thumbH = (if (isDragging) 24.dp else 18.dp).toPx()
        drawLine(
            color = accentColor,
            start = Offset(thumbX, centerY - thumbH / 2f),
            end = Offset(thumbX, centerY + thumbH / 2f),
            strokeWidth = 4.5.dp.toPx(),
            cap = StrokeCap.Round
        )
      }
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Text(
          text = formatDurationFn(displayPos),
          style = MaterialTheme.typography.labelMedium,
          color = if (isDragging) accentColor else textColor,
          fontWeight = if (isDragging) FontWeight.Bold else FontWeight.Medium
      )
      Text(
          text = formatDurationFn(duration),
          style = MaterialTheme.typography.labelMedium,
          color = textColor,
          fontWeight = FontWeight.Medium
      )
    }
  }
}

@Composable
private fun PlayerFeatureChip(
    iconRes: Int,
    label: String,
    active: Boolean,
    backdrop: GlassBackdropState,
    palette: OfflinePlayerPalette,
    accentColor: Color,
    onClick: () -> Unit,
) {
  val fg by animateColorAsState(
      targetValue = if (active) accentColor else palette.onSurface,
      animationSpec = tween(200),
      label = "featChipFg"
  )
  GlassSquircleDockButton(
      backdrop = backdrop,
      onClick = onClick,
      active = active,
      activeTint = accentColor,
      normalActiveBg = accentColor.copy(alpha = 0.22f),
      normalInactiveBg = palette.surfaceContainerHigh,
      contentDescription = label,
      height = 36.dp,
      cornerRadius = 18.dp,
  ) {
    Row(
        modifier = Modifier.padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Icon(
          imageVector = ImageVector.vectorResource(iconRes),
          contentDescription = null,
          tint = fg,
          modifier = Modifier.size(16.dp)
      )
      Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
          color = fg,
          maxLines = 1
      )
    }
  }
}

@Composable
private fun OfflineLyricsStageView(
    lyricsData: OfflineLyricsData?,
    isLoading: Boolean,
    currentPositionMs: Long,
    backdrop: GlassBackdropState,
    palette: OfflinePlayerPalette,
    accentColor: Color,
    onSeekTo: (Long) -> Unit,
    onImportLyrics: () -> Unit,
    onClearImported: () -> Unit,
    hasImportedFile: Boolean,
) {
  val listState = rememberLazyListState()
  val activeIndex = remember(lyricsData, currentPositionMs) {
    if (lyricsData == null || !lyricsData.isSynced) -1
    else lyricsData.lines.indexOfLast { (it.timeMs ?: Long.MAX_VALUE) <= currentPositionMs }
  }

  LaunchedEffect(activeIndex) {
    if (activeIndex >= 0) {
      runCatching { listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0)) }
    }
  }

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
          text = lyricsData?.sourceLabel ?: stringResource(R.string.omp_lyrics_title),
          style = MaterialTheme.typography.labelLarge,
          color = palette.onSurfaceVariant
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (hasImportedFile) {
          TextButton(onClick = onClearImported) {
            Text(stringResource(R.string.action_remove))
          }
        }
        GlassPillChip(
            backdrop = backdrop,
            onClick = onImportLyrics,
            height = 34.dp,
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
              imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_plus),
              contentDescription = null,
              tint = palette.onSurface,
              modifier = Modifier.size(16.dp)
          )
          Text(
              text = stringResource(R.string.mps_lyrics_import),
              style = MaterialTheme.typography.labelMedium,
              color = palette.onSurface,
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(6.dp))

    when {
      isLoading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Text(
              text = stringResource(R.string.omp_lyrics_loading),
              style = MaterialTheme.typography.bodyMedium,
              color = palette.onSurfaceVariant
          )
        }
      }
      lyricsData == null || lyricsData.lines.isEmpty() -> {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
          Box(
              modifier = Modifier
                  .size(64.dp)
                  .glassSurfaceBackdrop(
                      backdrop = backdrop,
                      isDark = palette.isDark,
                      fallbackColor = palette.surfaceContainerHigh,
                      cornerRadius = 20.dp,
                      blurRadius = 14.dp,
                      stroke = if (palette.isDark) GlassEdgeStrokes.ControlDark else GlassEdgeStrokes.ControlLight,
                      glossAlpha = 0.90f,
                  ),
              contentAlignment = Alignment.Center
          ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_file_music),
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(30.dp)
            )
          }
          Spacer(modifier = Modifier.height(14.dp))
          Text(
              text = stringResource(R.string.mps_lyrics_empty_title),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              color = palette.onSurface,
              textAlign = TextAlign.Center
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
              text = stringResource(R.string.mps_lyrics_empty_desc),
              style = MaterialTheme.typography.bodySmall,
              color = palette.onSurfaceVariant,
              textAlign = TextAlign.Center,
              lineHeight = 18.sp
          )
          Spacer(modifier = Modifier.height(18.dp))
          GlassPillChip(
              backdrop = backdrop,
              onClick = onImportLyrics,
              selected = true,
              height = 40.dp,
              contentPadding = PaddingValues(horizontal = 20.dp),
          ) {
            Text(
                text = stringResource(R.string.mps_lyrics_import),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (palette.isDark) Color(0xFF101218) else MaterialTheme.colorScheme.surface,
            )
          }
        }
      }
      else -> {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          itemsIndexed(lyricsData.lines) { idx, line ->
            val isActive = lyricsData.isSynced && idx == activeIndex
            val color by animateColorAsState(
                targetValue = when {
                  isActive -> accentColor
                  !lyricsData.isSynced -> palette.onSurface
                  else -> palette.onSurface.copy(alpha = 0.45f)
                },
                animationSpec = tween(220),
                label = "lyricColor"
            )
            Text(
                text = line.text,
                style = if (isActive) {
                  MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
                } else {
                  MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
                },
                color = color,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = line.timeMs != null) {
                      line.timeMs?.let { onSeekTo(it) }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
          }
        }
      }
    }
  }
}

@Composable
private fun OfflineQueueStageView(
    queueList: List<AudioItem>,
    currentQueueIndex: Int,
    backdrop: GlassBackdropState,
    palette: OfflinePlayerPalette,
    accentColor: Color,
    formatDurationFn: (Long) -> String,
    onPlayIndex: (Int) -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onShuffleUpcoming: () -> Unit,
) {
  val listState = rememberLazyListState()

  Column(modifier = Modifier.fillMaxSize()) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
      Column {
        Text(
            text = stringResource(R.string.mps_up_next),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = palette.onSurface
        )
        Text(
            text = pluralStringResource(R.plurals.msc_songs_count, queueList.size, queueList.size),
            style = MaterialTheme.typography.bodySmall,
            color = palette.onSurfaceVariant
        )
      }
      if (queueList.size > 2 && currentQueueIndex < queueList.lastIndex) {
        GlassPillChip(
            backdrop = backdrop,
            onClick = onShuffleUpcoming,
            height = 34.dp,
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Icon(
              imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_arrows_shuffle),
              contentDescription = null,
              tint = palette.onSurface,
              modifier = Modifier.size(16.dp)
          )
          Text(
              text = stringResource(R.string.mps_queue_shuffle_upcoming),
              style = MaterialTheme.typography.labelMedium,
              color = palette.onSurface,
          )
        }
      }
    }

    Spacer(modifier = Modifier.height(6.dp))

    if (queueList.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.mps_queue_empty),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.onSurfaceVariant
        )
      }
    } else {
      LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(6.dp),
          contentPadding = PaddingValues(bottom = 16.dp)
      ) {
        itemsIndexed(queueList, key = { idx, item -> "${item.id}_$idx" }) { index, audioItem ->
          val isCurrent = index == currentQueueIndex
          val rowModifier = if (isCurrent) {
            Modifier
                .fillMaxWidth()
                .glassSurfaceBackdrop(
                    backdrop = backdrop,
                    isDark = palette.isDark,
                    fallbackColor = lerp(
                        palette.surfaceContainerHigh,
                        accentColor,
                        if (palette.isDark) 0.22f else 0.18f,
                    ),
                    cornerRadius = 16.dp,
                    blurRadius = 12.dp,
                    stroke = if (palette.isDark) GlassEdgeStrokes.ControlDark else GlassEdgeStrokes.ControlLight,
                    glossAlpha = 0.85f,
                )
          } else {
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(
                    palette.surfaceContainer.copy(
                        alpha = if (backdrop.glassEnabled) {
                          if (palette.isDark) 0.34f else 0.44f
                        } else {
                          0.72f
                        }
                    )
                )
                .border(
                    width = 0.5.dp,
                    color = palette.outlineSubtle.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(16.dp),
                )
          }
          Row(
              modifier = rowModifier
                  .clickable { onPlayIndex(index) }
                  .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
              verticalAlignment = Alignment.CenterVertically
          ) {
            QueueItemThumbnail(path = audioItem.path, isCurrentlyPlaying = isCurrent)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                  text = audioItem.title,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                  color = if (isCurrent) accentColor else palette.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
              )
              Text(
                  text = "${audioItem.artist} · ${formatDurationFn(audioItem.duration)}",
                  style = MaterialTheme.typography.bodySmall,
                  color = palette.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis
              )
            }
            if (index > 0) {
              IconButton(onClick = { onMoveUp(index) }, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_arrow_up),
                    contentDescription = "Move up",
                    tint = palette.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
              }
            }
            if (index < queueList.lastIndex) {
              IconButton(onClick = { onMoveDown(index) }, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_arrow_down),
                    contentDescription = "Move down",
                    tint = palette.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
              }
            }
            IconButton(onClick = { onRemove(index) }, modifier = Modifier.size(34.dp)) {
              Icon(
                  imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_x),
                  contentDescription = "Remove from queue",
                  tint = palette.onSurfaceVariant,
                  modifier = Modifier.size(18.dp)
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundEqualizerBottomSheet(
    eqState: AudioEqState,
    isAudioBoosted: Boolean,
    skipSilence: Boolean,
    onDismiss: () -> Unit,
    onToggleEq: (Boolean) -> Unit,
    onSelectPreset: (Int) -> Unit,
    onBandChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onToggleLoudnessBoost: () -> Unit,
    onToggleSkipSilence: (Boolean) -> Unit,
    onOpenSystemEq: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = MaterialTheme.colorScheme
  ModalBottomSheet(
      onDismissRequest = onDismiss,
      sheetState = sheetState,
      containerColor = colors.surfaceContainerLow,
  ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
            text = stringResource(R.string.mps_eq_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Switch(
            checked = eqState.enabled,
            enabled = eqState.available || eqState.bassBoostAvailable,
            onCheckedChange = onToggleEq,
            thumbContent = if (eqState.enabled) {
              {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check),
                    contentDescription = null,
                    modifier = Modifier.size(SwitchDefaults.IconSize)
                )
              }
            } else null
        )
      }

      if (eqState.available && eqState.presetNames.isNotEmpty()) {
        Text(
            text = stringResource(R.string.mps_eq_presets),
            style = MaterialTheme.typography.labelLarge,
            color = colors.primary
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
          eqState.presetNames.forEachIndexed { idx, name ->
            FilterChip(
                selected = eqState.selectedPresetIndex == idx && eqState.enabled,
                onClick = { onSelectPreset(idx) },
                label = { Text(name) }
            )
          }
        }
      }

      if (eqState.available && eqState.bandFreqsHz.isNotEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surfaceContainer)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          val min = eqState.minLevelMb.toFloat()
          val max = eqState.maxLevelMb.toFloat()
          eqState.bandFreqsHz.forEachIndexed { idx, freqHz ->
            val currentMb = eqState.bandLevelsMb.getOrElse(idx) { 0 }
            val db = currentMb / 100f
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                  text = formatFreqLabel(freqHz),
                  style = MaterialTheme.typography.labelMedium,
                  color = colors.onSurfaceVariant,
                  modifier = Modifier.width(62.dp)
              )
              Slider(
                  value = currentMb.toFloat(),
                  onValueChange = { onBandChange(idx, it.roundToInt()) },
                  valueRange = min..max,
                  enabled = eqState.enabled,
                  modifier = Modifier.weight(1f)
              )
              Text(
                  text = String.format(Locale.US, "%+.0f dB", db),
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.SemiBold,
                  color = colors.onSurface,
                  textAlign = TextAlign.End,
                  modifier = Modifier.width(46.dp)
              )
            }
          }
        }
      } else {
        Text(
            text = stringResource(R.string.mps_eq_unavailable),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
      }

      // Bass Boost
      if (eqState.bassBoostAvailable) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.surfaceContainer)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
          Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Text(
                text = stringResource(R.string.mps_bass_boost),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${eqState.bassBoostStrength / 10}%",
                style = MaterialTheme.typography.labelLarge,
                color = colors.primary
            )
          }
          Slider(
              value = eqState.bassBoostStrength.toFloat(),
              onValueChange = { onBassBoostChange(it.roundToInt()) },
              valueRange = 0f..1000f,
          )
        }
      }

      // Boost + Skip Silence toggles
      Column(
          modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(20.dp)),
          verticalArrangement = Arrangement.spacedBy(2.dp)
      ) {
        PlayerSheetToggleRow(
            iconRes = R.drawable.ic_tabler_volume,
            title = stringResource(R.string.omp_audio_boost),
            checked = isAudioBoosted,
            onCheckedChange = { onToggleLoudnessBoost() }
        )
        PlayerSheetToggleRow(
            iconRes = R.drawable.ic_tabler_music,
            title = stringResource(R.string.sett_skipsilence_title),
            checked = skipSilence,
            onCheckedChange = onToggleSkipSilence
        )
      }

      OutlinedButton(
          onClick = onOpenSystemEq,
          modifier = Modifier.fillMaxWidth(),
          shape = CircleShape
      ) {
        Text(stringResource(R.string.mps_eq_open_system))
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SpeedPitchBottomSheet(
    speed: Float,
    pitch: Float,
    onDismiss: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    onPitchChange: (Float) -> Unit,
    onReset: () -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = MaterialTheme.colorScheme
  val presets = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

  ModalBottomSheet(
      onDismissRequest = onDismiss,
      sheetState = sheetState,
      containerColor = colors.surfaceContainerLow,
  ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
      ) {
        Text(
            text = stringResource(R.string.mps_speed_pitch_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        TextButton(onClick = onReset) {
          Text(stringResource(R.string.mps_action_reset))
        }
      }

      FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        presets.forEach { preset ->
          FilterChip(
              selected = abs(speed - preset) < 0.02f,
              onClick = { onSpeedChange(preset) },
              label = { Text(formatSpeedBadge(preset)) }
          )
        }
      }

      Column(
          modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(20.dp))
              .background(colors.surfaceContainer)
              .padding(horizontal = 16.dp, vertical = 12.dp)
      ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(stringResource(R.string.omp_speed_title), fontWeight = FontWeight.SemiBold)
          Text(formatSpeedBadge(speed), color = colors.primary, fontWeight = FontWeight.Bold)
        }
        Slider(value = speed, onValueChange = onSpeedChange, valueRange = 0.25f..2.5f)
      }

      Column(
          modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(20.dp))
              .background(colors.surfaceContainer)
              .padding(horizontal = 16.dp, vertical = 12.dp)
      ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text(stringResource(R.string.mps_pitch_title), fontWeight = FontWeight.SemiBold)
          Text(formatSpeedBadge(pitch), color = colors.primary, fontWeight = FontWeight.Bold)
        }
        Slider(value = pitch, onValueChange = onPitchChange, valueRange = 0.5f..2.0f)
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepTimerBottomSheet(
    remainingSeconds: Int,
    sleepAtEndOfTrack: Boolean,
    onDismiss: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onToggleEndOfTrack: (Boolean) -> Unit,
    onAddMinutes: (Int) -> Unit,
) {
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = MaterialTheme.colorScheme
  val presets = listOf(10, 15, 30, 45, 60, 90)

  ModalBottomSheet(
      onDismissRequest = onDismiss,
      sheetState = sheetState,
      containerColor = colors.surfaceContainerLow,
  ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
      Text(
          text = stringResource(R.string.mps_dialog_sleep_timer_title),
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold
      )

      if (remainingSeconds > 0 || sleepAtEndOfTrack) {
        Surface(
            color = colors.primaryContainer,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
          Row(
              modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
          ) {
            Text(
                text = if (sleepAtEndOfTrack) {
                  stringResource(R.string.omp_sleep_end_of_track)
                } else {
                  formatCountdown(remainingSeconds)
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = colors.onPrimaryContainer
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              if (remainingSeconds > 0) {
                FilledTonalButton(
                    onClick = { onAddMinutes(5) },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                ) {
                  Text("+5m")
                }
              }
              TextButton(onClick = { onSelectMinutes(0) }) {
                Text(stringResource(R.string.mps_timer_off))
              }
            }
          }
        }
      }

      FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp)
      ) {
        presets.forEach { mins ->
          FilterChip(
              selected = false,
              onClick = {
                onSelectMinutes(mins)
                onDismiss()
              },
              label = { Text(stringResource(R.string.mps_timer_minutes, mins)) }
          )
        }
      }

      PlayerSheetToggleRow(
          iconRes = R.drawable.ic_tabler_music,
          title = stringResource(R.string.omp_sleep_end_of_track),
          checked = sleepAtEndOfTrack,
          onCheckedChange = {
            onToggleEndOfTrack(it)
            if (it) onDismiss()
          }
      )
    }
  }
}

@Composable
private fun PlayerSheetActionRow(
    iconRes: Int,
    title: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
) {
  Row(
      modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(6.dp))
          .background(MaterialTheme.colorScheme.surfaceContainer)
          .clickable(onClick = onClick)
          .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
        imageVector = ImageVector.vectorResource(iconRes),
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(22.dp)
    )
    Spacer(modifier = Modifier.width(14.dp))
    Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        color = tint
    )
  }
}

@Composable
private fun PlayerSheetToggleRow(
    iconRes: Int,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
  Row(
      modifier = Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(6.dp))
          .background(MaterialTheme.colorScheme.surfaceContainer)
          .clickable { onCheckedChange(!checked) }
          .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(
        imageVector = ImageVector.vectorResource(iconRes),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(22.dp)
    )
    Spacer(modifier = Modifier.width(14.dp))
    Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.weight(1f)
    )
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        thumbContent = if (checked) {
          {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check),
                contentDescription = null,
                modifier = Modifier.size(SwitchDefaults.IconSize)
            )
          }
        } else null
    )
  }
}

@OptIn(ExperimentalGlideComposeApi::class)
@Composable
fun QueueItemThumbnail(path: String, isCurrentlyPlaying: Boolean) {
  val context = LocalContext.current
  var artByteArray by remember(path) {
    mutableStateOf<ByteArray?>(OfflineArtworkManager.peekMemory(path))
  }
  var isArtLoaded by remember(path) { mutableStateOf(artByteArray != null) }

  LaunchedEffect(path) {
    if (artByteArray == null && path.isNotEmpty()) {
      artByteArray = OfflineArtworkManager.getArtwork(context, path)
    }
    isArtLoaded = true
  }

  Box(
      modifier = Modifier
          .size(48.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(MaterialTheme.colorScheme.surfaceVariant),
      contentAlignment = Alignment.Center
  ) {
    if (isArtLoaded && artByteArray != null) {
      GlideImage(
          model = artByteArray,
          contentDescription = "Album Art",
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize()
      ) { requestBuilder ->
        requestBuilder
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .signature(ObjectKey(path))
            .override(120)
      }
    } else if (isArtLoaded) {
      Icon(
          painter = painterResource(
              id = if (isCurrentlyPlaying) R.drawable.ic_pause else R.drawable.ic_tabler_music
          ),
          contentDescription = null,
          tint = if (isCurrentlyPlaying) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
          modifier = Modifier.size(22.dp)
      )
    }

    if (isCurrentlyPlaying && artByteArray != null) {
      Box(
          modifier = Modifier
              .fillMaxSize()
              .background(Color.Black.copy(alpha = 0.45f)),
          contentAlignment = Alignment.Center
      ) {
        Icon(
            painterResource(id = R.drawable.ic_pause),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(20.dp)
        )
      }
    }
  }
}

fun getAudioUriFromPath(context: Context, path: String): Uri? {
  val cursor =
      context.contentResolver.query(
          MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
          arrayOf(MediaStore.Audio.Media._ID),
          MediaStore.Audio.Media.DATA + "=?",
          arrayOf(path),
          null
      )
  return cursor?.use {
    if (it.moveToFirst()) {
      val id = it.getLong(it.getColumnIndexOrThrow(MediaStore.Audio.Media._ID))
      ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
    } else null
  }
}
