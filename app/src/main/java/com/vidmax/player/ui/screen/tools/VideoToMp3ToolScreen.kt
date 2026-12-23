package com.vidmax.player.ui.screen.tools

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidmax.player.R
import com.vidmax.player.data.model.AudioItem
import com.vidmax.player.tools.VideoToMp3Converter
import com.vidmax.player.tools.formatToolFileSize
import com.vidmax.player.viewmodel.LibraryViewModel
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun VideoToMp3ToolScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onPlayAudio: (List<AudioItem>, Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allVideos by viewModel.allVideos.collectAsState()

    var sourcePath by remember { mutableStateOf<String?>(null) }
    var sourceUri by remember { mutableStateOf<Uri?>(null) }
    var sourceName by remember { mutableStateOf("") }
    var outputName by remember { mutableStateOf("") }
    var selectedBitrate by remember { mutableIntStateOf(192) }
    var showVideoPicker by remember { mutableStateOf(false) }

    var isConverting by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var completedFile by remember { mutableStateOf<File?>(null) }
    var copiedDirectly by remember { mutableStateOf(false) }
    val cancelFlag = remember { AtomicBoolean(false) }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            sourcePath = null
            sourceUri = uri
            val name = queryDisplayName(context, uri) ?: "audio_extract"
            sourceName = name
            outputName = name.substringBeforeLast('.')
            completedFile = null
            errorMsg = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ToolSubHeader(
            title = stringResource(R.string.tools_mp3_title),
            subtitle = stringResource(R.string.tools_mp3_badge),
            badge = "LAME MP3",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ToolCard {
                    Text(
                        text = stringResource(R.string.tools_select_source),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { showVideoPicker = true },
                            enabled = !isConverting,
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
                            onClick = { docPicker.launch(arrayOf("video/*", "audio/*")) },
                            enabled = !isConverting,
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

                    if (sourceName.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_movie),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = sourceName,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (sourceName.isNotBlank()) {
                item {
                    ToolCard {
                        OutlinedTextField(
                            value = outputName,
                            onValueChange = { outputName = it },
                            label = { Text(stringResource(R.string.tools_mp3_output_name)) },
                            suffix = { Text(".mp3") },
                            singleLine = true,
                            enabled = !isConverting,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.tools_mp3_bitrate),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(128, 192, 256, 320).forEach { br ->
                                val selected = selectedBitrate == br
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceContainerHigh
                                        )
                                        .clickable(enabled = !isConverting) { selectedBitrate = br }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${br}k",
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        if (isConverting) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.tools_mp3_converting, (progress * 100).toInt()),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp
                                )
                                TextButton(onClick = { cancelFlag.set(true) }) {
                                    Text(stringResource(R.string.tools_cancel))
                                }
                            }
                        } else {
                            Button(
                                onClick = {
                                    isConverting = true
                                    progress = 0f
                                    errorMsg = null
                                    completedFile = null
                                    cancelFlag.set(false)
                                    scope.launch {
                                        val res = VideoToMp3Converter.convert(
                                            context = context,
                                            inputPath = sourcePath,
                                            inputUri = sourceUri,
                                            outputBaseName = outputName.ifBlank { sourceName.substringBeforeLast('.') },
                                            bitrateKbps = selectedBitrate,
                                            onProgress = { progress = it },
                                            isCancelled = { cancelFlag.get() }
                                        )
                                        isConverting = false
                                        when (res) {
                                            is VideoToMp3Converter.ConvertResult.Success -> {
                                                completedFile = res.outputFile
                                                copiedDirectly = res.copiedDirectly
                                                viewModel.refreshAudio()
                                            }
                                            is VideoToMp3Converter.ConvertResult.Error -> errorMsg = res.message
                                            VideoToMp3Converter.ConvertResult.Cancelled -> Unit
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_music),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.tools_mp3_convert_btn))
                            }
                        }
                    }
                }
            }

            errorMsg?.let { err ->
                item {
                    ToolCard {
                        Text(err, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }
                }
            }

            completedFile?.let { file ->
                item {
                    ToolCard {
                        Text(
                            text = stringResource(R.string.tools_mp3_done),
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = file.name,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${formatToolFileSize(file.length())} · Music/VidMax MP3" +
                                if (copiedDirectly) " (Direct copy)" else " (${selectedBitrate} kbps CBR)",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    onPlayAudio(
                                        listOf(
                                            AudioItem(
                                                id = System.currentTimeMillis(),
                                                title = file.nameWithoutExtension,
                                                artist = "VidMax MP3",
                                                path = file.absolutePath,
                                                duration = 0L,
                                                size = file.length(),
                                                dateAdded = System.currentTimeMillis() / 1000L
                                            )
                                        ),
                                        0
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_player_play),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.tools_play))
                            }
                            OutlinedButton(
                                onClick = { shareAudioViaMediaStore(context, file) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_share),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.tools_share))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showVideoPicker) {
        LibraryVideoPickerDialog(
            videos = allVideos,
            multiSelect = false,
            title = stringResource(R.string.tools_pick_video),
            onDismiss = { showVideoPicker = false },
            onSingleSelected = { video ->
                sourcePath = video.path
                sourceUri = null
                val name = File(video.path).name
                sourceName = name
                outputName = name.substringBeforeLast('.')
                completedFile = null
                errorMsg = null
                showVideoPicker = false
            }
        )
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && !c.isNull(idx)) return@runCatching c.getString(idx)
            }
            null
        }
    }.getOrNull()
}

private fun shareAudioViaMediaStore(context: Context, file: File) {
    val contentUri = runCatching {
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Media._ID),
            "${MediaStore.MediaColumns.DATA} = ?",
            arrayOf(file.absolutePath),
            null
        )?.use { c ->
            if (c.moveToFirst()) {
                ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(0))
            } else null
        }
    }.getOrNull()

    if (contentUri != null) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/mpeg"
            putExtra(Intent.EXTRA_STREAM, contentUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, file.name))
    } else {
        Toast.makeText(context, file.absolutePath, Toast.LENGTH_LONG).show()
    }
}
