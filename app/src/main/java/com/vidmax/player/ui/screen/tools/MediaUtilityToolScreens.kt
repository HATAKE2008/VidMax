package com.vidmax.player.ui.screen.tools

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidmax.player.R
import com.vidmax.player.data.model.VideoItem
import com.vidmax.player.tools.DuplicateAndLargeScanner
import com.vidmax.player.tools.MediaInspectionReport
import com.vidmax.player.tools.MediaInspector
import com.vidmax.player.tools.ScannedMediaFile
import com.vidmax.player.tools.StorageScanResult
import com.vidmax.player.tools.VideoTrimmerEngine
import com.vidmax.player.tools.formatDurationMs
import com.vidmax.player.tools.formatToolFileSize
import com.vidmax.player.viewmodel.LibraryViewModel
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

// ─────────────────────────────────────────────────────────────────────────────
// Lossless Video Trimmer
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun VideoTrimmerToolScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onPlayVideo: (List<VideoItem>, Int) -> Unit,
    initialVideoPath: String? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allVideos by viewModel.allVideos.collectAsState()

    var selectedVideo by remember { mutableStateOf<VideoItem?>(null) }
    var initialConsumed by remember(initialVideoPath) { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var range by remember { mutableStateOf(0f..1f) }
    var thumbnails by remember { mutableStateOf<List<Bitmap>>(emptyList()) }

    var isProcessing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var outputResult by remember { mutableStateOf<VideoTrimmerEngine.ProcessResult.Success?>(null) }
    val cancelFlag = remember { AtomicBoolean(false) }

    LaunchedEffect(initialVideoPath, allVideos) {
        if (!initialConsumed && !initialVideoPath.isNullOrBlank()) {
            val match = allVideos.firstOrNull { it.path == initialVideoPath }
            if (match != null) {
                selectedVideo = match
                initialConsumed = true
            }
        }
    }

    LaunchedEffect(selectedVideo?.path) {
        val v = selectedVideo ?: return@LaunchedEffect
        range = 0f..1f
        outputResult = null
        errorMsg = null
        thumbnails = VideoTrimmerEngine.extractPreviewThumbnails(v.path, v.duration, count = 6)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ToolSubHeader(
            title = stringResource(R.string.tools_trim_title),
            subtitle = stringResource(R.string.tools_trim_sub),
            badge = "Lossless",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ToolCard {
                    val v = selectedVideo
                    if (v == null) {
                        Button(
                            onClick = { showPicker = true },
                            enabled = !isProcessing,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_movie),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.tools_pick_video), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        SelectedVideoPreviewCard(
                            title = v.title,
                            subtitle = "${formatDurationMs(v.duration)} · ${formatToolFileSize(v.size)} · ${v.folderName}",
                            path = v.path,
                            durationMs = v.duration,
                            isVideo = true,
                            onChange = if (!isProcessing) ({ showPicker = true }) else null
                        )
                    }
                }
            }

            selectedVideo?.let { video ->
                val dur = video.duration.coerceAtLeast(1000L)
                val startMs = (range.start * dur).toLong()
                val endMs = (range.endInclusive * dur).toLong()
                item {
                    ToolCard {
                        if (thumbnails.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                horizontalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                thumbnails.forEach { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.weight(1f).fillMaxSize()
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        RangeSlider(
                            value = range,
                            onValueChange = { if (!isProcessing) range = it },
                            valueRange = 0f..1f
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Start: ${formatDurationMs(startMs)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                            Text(
                                text = "Clip: ${formatDurationMs((endMs - startMs).coerceAtLeast(0L))}",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "End: ${formatDurationMs(endMs)}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        if (isProcessing) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(50))
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${(progress * 100).toInt()}%", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(onClick = { cancelFlag.set(true) }) {
                                    Text(stringResource(R.string.tools_cancel))
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    if (endMs <= startMs + 500L) {
                                        Toast.makeText(context, "Select at least 0.5s clip", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    val srcFile = File(video.path)
                                    isProcessing = true
                                    progress = 0f
                                    errorMsg = null
                                    outputResult = null
                                    cancelFlag.set(false)
                                    scope.launch {
                                        val res = VideoTrimmerEngine.trimVideo(
                                            context = context,
                                            inputPath = video.path,
                                            startMs = startMs,
                                            endMs = endMs,
                                            outputBaseName = "${srcFile.nameWithoutExtension}_trim",
                                            onProgress = { progress = it },
                                            isCancelled = { cancelFlag.get() }
                                        )
                                        isProcessing = false
                                        when (res) {
                                            is VideoTrimmerEngine.ProcessResult.Success -> {
                                                outputResult = res
                                                viewModel.reloadLibrarySilently()
                                            }
                                            is VideoTrimmerEngine.ProcessResult.Error -> errorMsg = res.message
                                            VideoTrimmerEngine.ProcessResult.Cancelled -> Unit
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_scissors),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.tools_trim_action))
                            }
                        }
                    }
                }
            }

            errorMsg?.let { err ->
                item { ToolCard { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) } }
            }

            outputResult?.let { res ->
                item {
                    SavedVideoCard(result = res, onPlayVideo = onPlayVideo)
                }
            }
        }
    }

    if (showPicker) {
        LibraryVideoPickerDialog(
            videos = allVideos,
            multiSelect = false,
            title = stringResource(R.string.tools_pick_video),
            onDismiss = { showPicker = false },
            onSingleSelected = {
                selectedVideo = it
                showPicker = false
            }
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Lossless Mute Video Tool
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun VideoMuteToolScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onPlayVideo: (List<VideoItem>, Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allVideos by viewModel.allVideos.collectAsState()

    var selectedVideo by remember { mutableStateOf<VideoItem?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var outputResult by remember { mutableStateOf<VideoTrimmerEngine.ProcessResult.Success?>(null) }
    val cancelFlag = remember { AtomicBoolean(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ToolSubHeader(
            title = stringResource(R.string.tools_mute_title),
            subtitle = stringResource(R.string.tools_mute_sub),
            badge = "Lossless",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ToolCard {
                    val v = selectedVideo
                    if (v == null) {
                        Button(
                            onClick = { showPicker = true },
                            enabled = !isProcessing,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_movie),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.tools_pick_video), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        SelectedVideoPreviewCard(
                            title = v.title,
                            subtitle = "${formatDurationMs(v.duration)} · ${formatToolFileSize(v.size)} · ${v.folderName}",
                            path = v.path,
                            durationMs = v.duration,
                            isVideo = true,
                            onChange = if (!isProcessing) ({ showPicker = true }) else null
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        if (isProcessing) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(50))
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${(progress * 100).toInt()}%", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(onClick = { cancelFlag.set(true) }) {
                                    Text(stringResource(R.string.tools_cancel))
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    val src = File(v.path)
                                    isProcessing = true
                                    progress = 0f
                                    errorMsg = null
                                    outputResult = null
                                    cancelFlag.set(false)
                                    scope.launch {
                                        val res = VideoTrimmerEngine.muteVideo(
                                            context = context,
                                            inputPath = v.path,
                                            outputBaseName = "${src.nameWithoutExtension}_muted",
                                            onProgress = { progress = it },
                                            isCancelled = { cancelFlag.get() }
                                        )
                                        isProcessing = false
                                        when (res) {
                                            is VideoTrimmerEngine.ProcessResult.Success -> {
                                                outputResult = res
                                                viewModel.reloadLibrarySilently()
                                            }
                                            is VideoTrimmerEngine.ProcessResult.Error -> errorMsg = res.message
                                            VideoTrimmerEngine.ProcessResult.Cancelled -> Unit
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_volume_off),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.tools_mute_action))
                            }
                        }
                    }
                }
            }

            errorMsg?.let { err ->
                item { ToolCard { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) } }
            }

            outputResult?.let { res ->
                item { SavedVideoCard(result = res, onPlayVideo = onPlayVideo) }
            }
        }
    }

    if (showPicker) {
        LibraryVideoPickerDialog(
            videos = allVideos,
            multiSelect = false,
            title = stringResource(R.string.tools_pick_video),
            onDismiss = { showPicker = false },
            onSingleSelected = {
                selectedVideo = it
                outputResult = null
                errorMsg = null
                showPicker = false
            }
        )
    }
}

@Composable
private fun SavedVideoCard(
    result: VideoTrimmerEngine.ProcessResult.Success,
    onPlayVideo: (List<VideoItem>, Int) -> Unit
) {
    ToolCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ToolMediaThumbnail(
                path = result.outputFile?.absolutePath,
                uri = result.outputUri,
                isVideo = true,
                cornerRadius = 10.dp,
                modifier = Modifier.size(width = 84.dp, height = 52.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.tools_video_saved),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = result.displayName,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatToolFileSize(result.sizeBytes)} · ${result.displayPath}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = {
                val playPath = result.outputFile?.absolutePath ?: result.outputUri?.toString().orEmpty()
                if (playPath.isNotBlank()) {
                    onPlayVideo(
                        listOf(
                            VideoItem(
                                id = System.currentTimeMillis(),
                                title = result.displayName.substringBeforeLast('.'),
                                path = playPath,
                                duration = 0L,
                                size = result.sizeBytes,
                                width = 0,
                                height = 0,
                                dateAdded = System.currentTimeMillis() / 1000L,
                                folderPath = result.outputFile?.parent.orEmpty(),
                                folderName = "VidMax"
                            )
                        ),
                        0
                    )
                }
            },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_player_play),
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.tools_play))
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Media Inspector (Codec, HDR, Streams, SHA-256)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun MediaInspectorToolScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allVideos by viewModel.allVideos.collectAsState()

    var showPicker by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var inspectedPath by remember { mutableStateOf<String?>(null) }
    var inspectedUri by remember { mutableStateOf<Uri?>(null) }
    var report by remember { mutableStateOf<MediaInspectionReport?>(null) }

    fun runInspect(path: String?, uri: Uri?) {
        inspectedPath = path
        inspectedUri = uri
        isLoading = true
        report = null
        scope.launch {
            report = MediaInspector.inspect(context, path = path, uri = uri)
            isLoading = false
            if (report == null) {
                Toast.makeText(context, "Could not inspect file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) runInspect(path = null, uri = uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ToolSubHeader(
            title = stringResource(R.string.tools_inspector_title),
            subtitle = stringResource(R.string.tools_inspector_sub),
            onBack = onBack,
            trailing = report?.let { r ->
                {
                    IconButton(onClick = {
                        copyTextToClipboard(context, "Media Report", MediaInspector.formatAsText(r))
                    }) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_copy),
                            contentDescription = stringResource(R.string.tools_copy_report),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ToolCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { showPicker = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_movie),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.tools_pick_video), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { filePicker.launch(arrayOf("video/*", "audio/*")) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_folder_open),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.tools_browse_file), maxLines = 1)
                        }
                    }
                }
            }

            if (isLoading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            }

            report?.let { r ->
                item {
                    ToolCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ToolMediaThumbnail(
                                path = inspectedPath,
                                uri = inspectedUri,
                                durationMs = r.durationMs,
                                isVideo = r.tracks.any { it.type == "Video" },
                                cornerRadius = 10.dp,
                                modifier = Modifier.size(width = 84.dp, height = 54.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = r.fileName,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatToolFileSize(r.sizeBytes)} · ${formatDurationMs(r.durationMs)}",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                        Spacer(modifier = Modifier.height(8.dp))
                        InspectorRow("Bitrate", r.containerBitrate)
                        InspectorRow("Modified", r.modifiedDate)
                        InspectorRow("SHA-256", r.sha256)
                        InspectorRow("Path", r.pathOrUri)
                    }
                }

                items(r.tracks, key = { it.index }) { track ->
                    ToolCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = ImageVector.vectorResource(
                                    when (track.type) {
                                        "Video" -> R.drawable.ic_tabler_movie
                                        "Audio" -> R.drawable.ic_tabler_music
                                        else -> R.drawable.ic_tabler_file_analytics
                                    }
                                ),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Track #${track.index} · ${track.type}",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = track.summary,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
                        )
                        track.details.forEach { (k, v) ->
                            InspectorRow(k, v)
                        }
                    }
                }
            }
        }
    }

    if (showPicker) {
        LibraryVideoPickerDialog(
            videos = allVideos,
            multiSelect = false,
            title = stringResource(R.string.tools_pick_video),
            onDismiss = { showPicker = false },
            onSingleSelected = {
                showPicker = false
                runInspect(path = it.path, uri = null)
            }
        )
    }
}

@Composable
private fun InspectorRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.width(86.dp)
        )
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Duplicate & Large File Cleaner
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun StorageCleanerToolScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allVideos by viewModel.allVideos.collectAsState()
    val allAudio by viewModel.allAudio.collectAsState()
    val videoDurations = remember(allVideos) { allVideos.associate { it.path to it.duration } }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Duplicates, 1 = Large
    var isScanning by remember { mutableStateOf(false) }
    var scanProgress by remember { mutableFloatStateOf(0f) }
    var result by remember { mutableStateOf<StorageScanResult?>(null) }
    val selectedPaths = remember { mutableStateListOf<String>() }
    var showConfirmDelete by remember { mutableStateOf(false) }

    fun startScan() {
        isScanning = true
        scanProgress = 0f
        selectedPaths.clear()
        scope.launch {
            result = DuplicateAndLargeScanner.scanMedia(
                videos = allVideos,
                audios = allAudio,
                onProgress = { scanProgress = it }
            )
            isScanning = false
        }
    }

    LaunchedEffect(Unit) {
        startScan()
    }

    val allCandidateMap = remember(result) {
        val map = mutableMapOf<String, ScannedMediaFile>()
        result?.duplicates?.forEach { g -> g.files.forEach { map[it.path] = it } }
        result?.largeFiles?.forEach { map[it.path] = it }
        map
    }
    val selectedBytes = remember(selectedPaths.toList(), allCandidateMap) {
        selectedPaths.sumOf { allCandidateMap[it]?.sizeBytes ?: 0L }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ToolSubHeader(
            title = stringResource(R.string.tools_cleaner_title),
            subtitle = stringResource(R.string.tools_cleaner_sub),
            onBack = onBack,
            trailing = {
                IconButton(onClick = { startScan() }, enabled = !isScanning) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_refresh),
                        contentDescription = stringResource(R.string.tools_refresh),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        )

        if (isScanning) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LinearProgressIndicator(
                    progress = { scanProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(50))
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.tools_cleaner_scanning, (scanProgress * 100).toInt()),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 150.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    val dupCount = result?.duplicates?.size ?: 0
                    val largeCount = result?.largeFiles?.size ?: 0
                    ModePillToggle(
                        firstLabel = "${stringResource(R.string.tools_cleaner_tab_dups)} ($dupCount)",
                        secondLabel = "${stringResource(R.string.tools_cleaner_tab_large)} ($largeCount)",
                        selectedIndex = selectedTab,
                        onSelect = { selectedTab = it }
                    )
                }

                if (selectedPaths.isNotEmpty()) {
                    item {
                        ToolCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${selectedPaths.size} selected · ${formatToolFileSize(selectedBytes)}",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Button(
                                    onClick = { showConfirmDelete = true },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Text(stringResource(R.string.tools_delete))
                                }
                            }
                        }
                    }
                }

                if (selectedTab == 0) {
                    val groups = result?.duplicates.orEmpty()
                    if (groups.isEmpty()) {
                        item {
                            ToolCard {
                                Text(
                                    text = stringResource(R.string.tools_cleaner_no_dups),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    } else {
                        item {
                            OutlinedButton(
                                onClick = {
                                    groups.forEach { g ->
                                        g.files.drop(1).forEach { f ->
                                            if (!selectedPaths.contains(f.path)) selectedPaths.add(f.path)
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_sparkles),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.tools_cleaner_keep_one))
                            }
                        }
                        items(groups, key = { it.sha256 }) { group ->
                            ToolCard {
                                Text(
                                    text = "${group.files.size} exact copies · ${formatToolFileSize(group.sizeBytes)} each · #${group.sha256.take(8)}",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                group.files.forEachIndexed { idx, file ->
                                    if (idx > 0) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                    }
                                    CleanerFileRow(
                                        file = file,
                                        durationMs = videoDurations[file.path] ?: 0L,
                                        checked = selectedPaths.contains(file.path),
                                        onToggle = {
                                            if (selectedPaths.contains(file.path)) selectedPaths.remove(file.path)
                                            else selectedPaths.add(file.path)
                                        }
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val large = result?.largeFiles.orEmpty()
                    if (large.isEmpty()) {
                        item {
                            ToolCard {
                                Text(
                                    text = stringResource(R.string.tools_cleaner_no_large),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    } else {
                        items(large, key = { it.path }) { file ->
                            ToolCard {
                                CleanerFileRow(
                                    file = file,
                                    durationMs = videoDurations[file.path] ?: 0L,
                                    checked = selectedPaths.contains(file.path),
                                    onToggle = {
                                        if (selectedPaths.contains(file.path)) selectedPaths.remove(file.path)
                                        else selectedPaths.add(file.path)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            title = { Text(stringResource(R.string.tools_cleaner_confirm_title, selectedPaths.size)) },
            text = { Text(stringResource(R.string.tools_cleaner_confirm_desc, formatToolFileSize(selectedBytes))) },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDelete = false
                        val targets = selectedPaths.mapNotNull { allCandidateMap[it] }
                        scope.launch {
                            val deleted = DuplicateAndLargeScanner.deleteMediaFiles(context, targets)
                            viewModel.reloadLibrarySilently()
                            Toast.makeText(context, context.getString(R.string.tools_cleaner_deleted_toast, deleted), Toast.LENGTH_SHORT).show()
                            startScan()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.tools_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text(stringResource(R.string.tools_cancel))
                }
            }
        )
    }
}

@Composable
private fun CleanerFileRow(
    file: ScannedMediaFile,
    durationMs: Long,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Spacer(modifier = Modifier.width(4.dp))
        if (file.isVideo) {
            ToolMediaThumbnail(
                path = file.path,
                durationMs = durationMs,
                isVideo = true,
                isSelected = checked,
                cornerRadius = 8.dp,
                modifier = Modifier.size(width = 68.dp, height = 44.dp)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF06B6D4).copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_music),
                    contentDescription = null,
                    tint = Color(0xFF06B6D4),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${formatToolFileSize(file.sizeBytes)} · ${file.path.substringBeforeLast('/')}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}
