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
import com.vidmax.player.tools.uniqueDestinationFile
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
    onPlayVideo: (List<VideoItem>, Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allVideos by viewModel.allVideos.collectAsState()

    var selectedVideo by remember { mutableStateOf<VideoItem?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    var range by remember { mutableStateOf(0f..1f) }
    var thumbnails by remember { mutableStateOf<List<Bitmap>>(emptyList()) }

    var isProcessing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var outputFile by remember { mutableStateOf<File?>(null) }
    val cancelFlag = remember { AtomicBoolean(false) }

    LaunchedEffect(selectedVideo?.path) {
        val v = selectedVideo ?: return@LaunchedEffect
        range = 0f..1f
        outputFile = null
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
                    Button(
                        onClick = { showPicker = true },
                        enabled = !isProcessing,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_movie),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(selectedVideo?.title ?: stringResource(R.string.tools_pick_video), maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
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
                                    val dest = uniqueDestinationFile(
                                        VideoTrimmerEngine.getEditedVideosDir(context),
                                        "${srcFile.nameWithoutExtension}_trim.mp4"
                                    )
                                    isProcessing = true
                                    progress = 0f
                                    errorMsg = null
                                    outputFile = null
                                    cancelFlag.set(false)
                                    scope.launch {
                                        val res = VideoTrimmerEngine.trimVideo(
                                            context = context,
                                            inputPath = video.path,
                                            startMs = startMs,
                                            endMs = endMs,
                                            outputFile = dest,
                                            onProgress = { progress = it },
                                            isCancelled = { cancelFlag.get() }
                                        )
                                        isProcessing = false
                                        when (res) {
                                            is VideoTrimmerEngine.ProcessResult.Success -> {
                                                outputFile = res.outputFile
                                                viewModel.refreshVideos()
                                            }
                                            is VideoTrimmerEngine.ProcessResult.Error -> errorMsg = res.message
                                            VideoTrimmerEngine.ProcessResult.Cancelled -> Unit
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_crop),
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

            outputFile?.let { file ->
                item {
                    SavedVideoCard(file = file, onPlayVideo = onPlayVideo)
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
    var outputFile by remember { mutableStateOf<File?>(null) }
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
                    Button(
                        onClick = { showPicker = true },
                        enabled = !isProcessing,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_movie),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(selectedVideo?.title ?: stringResource(R.string.tools_pick_video), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    selectedVideo?.let { video ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "${formatDurationMs(video.duration)} · ${formatToolFileSize(video.size)} · ${video.folderName}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        if (isProcessing) {
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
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
                                    val src = File(video.path)
                                    val dest = uniqueDestinationFile(
                                        VideoTrimmerEngine.getEditedVideosDir(context),
                                        "${src.nameWithoutExtension}_muted.mp4"
                                    )
                                    isProcessing = true
                                    progress = 0f
                                    errorMsg = null
                                    outputFile = null
                                    cancelFlag.set(false)
                                    scope.launch {
                                        val res = VideoTrimmerEngine.muteVideo(
                                            context = context,
                                            inputPath = video.path,
                                            outputFile = dest,
                                            onProgress = { progress = it },
                                            isCancelled = { cancelFlag.get() }
                                        )
                                        isProcessing = false
                                        when (res) {
                                            is VideoTrimmerEngine.ProcessResult.Success -> {
                                                outputFile = res.outputFile
                                                viewModel.refreshVideos()
                                            }
                                            is VideoTrimmerEngine.ProcessResult.Error -> errorMsg = res.message
                                            VideoTrimmerEngine.ProcessResult.Cancelled -> Unit
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_volume),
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

            outputFile?.let { file ->
                item { SavedVideoCard(file = file, onPlayVideo = onPlayVideo) }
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
                outputFile = null
                errorMsg = null
                showPicker = false
            }
        )
    }
}

@Composable
private fun SavedVideoCard(file: File, onPlayVideo: (List<VideoItem>, Int) -> Unit) {
    ToolCard {
        Text(
            text = stringResource(R.string.tools_video_saved),
            color = MaterialTheme.colorScheme.primary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(file.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        Text(
            text = "${formatToolFileSize(file.length())} · Movies/VidMax",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = {
                onPlayVideo(
                    listOf(
                        VideoItem(
                            id = System.currentTimeMillis(),
                            title = file.nameWithoutExtension,
                            path = file.absolutePath,
                            duration = 0L,
                            size = file.length(),
                            width = 0,
                            height = 0,
                            dateAdded = System.currentTimeMillis() / 1000L,
                            folderPath = file.parent.orEmpty(),
                            folderName = "VidMax"
                        )
                    ),
                    0
                )
            },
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
    var report by remember { mutableStateOf<MediaInspectionReport?>(null) }

    fun runInspect(path: String?, uri: Uri?) {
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
                        Button(onClick = { showPicker = true }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.tools_pick_video), maxLines = 1)
                        }
                        OutlinedButton(onClick = { filePicker.launch(arrayOf("video/*", "audio/*")) }, modifier = Modifier.weight(1f)) {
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
                        Text(r.fileName, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(10.dp))
                        InspectorRow("Size", formatToolFileSize(r.sizeBytes))
                        InspectorRow("Duration", formatDurationMs(r.durationMs))
                        InspectorRow("Bitrate", r.containerBitrate)
                        InspectorRow("Modified", r.modifiedDate)
                        InspectorRow("SHA-256", r.sha256)
                        InspectorRow("Path", r.pathOrUri)
                    }
                }

                items(r.tracks, key = { it.index }) { track ->
                    ToolCard {
                        Text(
                            text = "Track #${track.index} · ${track.type}",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = track.summary,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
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
                LinearProgressIndicator(progress = { scanProgress }, modifier = Modifier.fillMaxWidth())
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val dupCount = result?.duplicates?.size ?: 0
                        val largeCount = result?.largeFiles?.size ?: 0
                        listOf(
                            "${stringResource(R.string.tools_cleaner_tab_dups)} ($dupCount)",
                            "${stringResource(R.string.tools_cleaner_tab_large)} ($largeCount)"
                        ).forEachIndexed { idx, label ->
                            val active = idx == selectedTab
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent)
                                    .clickable { selectedTab = idx }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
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
                                modifier = Modifier.fillMaxWidth()
                            ) {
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
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                                    }
                                    CleanerFileRow(
                                        file = file,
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
                            viewModel.refreshVideos()
                            viewModel.refreshAudio()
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
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = file.name,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${formatToolFileSize(file.sizeBytes)} · ${file.path.substringBeforeLast('/')}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
