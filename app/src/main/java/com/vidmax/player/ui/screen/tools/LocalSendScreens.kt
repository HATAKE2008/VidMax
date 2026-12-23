package com.vidmax.player.ui.screen.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidmax.player.R
import com.vidmax.player.data.model.AudioItem
import com.vidmax.player.data.model.VideoItem
import com.vidmax.player.tools.LocalSendDefaults
import com.vidmax.player.tools.LocalSendDevice
import com.vidmax.player.tools.LocalSendMode
import com.vidmax.player.tools.LocalSendNode
import com.vidmax.player.tools.ReceivedFileRecord
import com.vidmax.player.tools.SendFileItem
import com.vidmax.player.tools.TransferProgress
import com.vidmax.player.tools.TransferState
import com.vidmax.player.tools.formatDurationMs
import com.vidmax.player.tools.formatToolFileSize
import com.vidmax.player.tools.generateQrBitmap
import com.vidmax.player.tools.guessMimeType
import com.vidmax.player.tools.resolveSendFileFromUri
import com.vidmax.player.viewmodel.LibraryViewModel
import kotlinx.coroutines.launch
import java.io.File
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean

// Shared Tool UI primitives live in ToolUiComponents.kt

@Composable
private fun QrCard(url: String, caption: String) {
    val context = LocalContext.current
    val qrBitmap = remember(url) { generateQrBitmap(url, 480) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (qrBitmap != null) {
            Box(
                modifier = Modifier
                    .size(212.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White)
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    bitmap = qrBitmap.asImageBitmap(),
                    contentDescription = caption,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = url,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 2.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(onClick = { copyTextToClipboard(context, "LocalSend URL", url) }) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_copy),
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.tools_copy_link))
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// File Send Screen (LocalSend Protocol v2 + Browser Link / QR)
// ─────────────────────────────────────────────────────────────────────────────

private fun videoToSendFileItem(video: VideoItem): SendFileItem? {
    val f = File(video.path)
    val readable = runCatching { f.exists() && f.canRead() }.getOrDefault(false)
    val name = f.name.ifBlank { "${video.title}.mp4" }
    return when {
        readable -> SendFileItem(
            fileName = name,
            sizeBytes = f.length().takeIf { it > 0L } ?: video.size,
            mimeType = guessMimeType(name),
            file = f
        )
        video.id > 0L -> SendFileItem(
            fileName = name,
            sizeBytes = video.size,
            mimeType = guessMimeType(name),
            uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, video.id)
        )
        else -> null
    }
}

@Composable
fun FileSendToolScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    initialVideos: List<VideoItem> = emptyList()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allVideos by viewModel.allVideos.collectAsState()
    val node = remember { LocalSendNode(context) }

    var selectedTab by remember { mutableStateOf(0) } // 0 = Nearby (LocalSend), 1 = Link / QR
    val selectedFiles = remember(initialVideos) {
        mutableStateListOf<SendFileItem>().apply {
            initialVideos.mapNotNull(::videoToSendFileItem).forEach { item ->
                if (none { it.file?.absolutePath == item.file?.absolutePath && it.uri == item.uri && it.fileName == item.fileName }) {
                    add(item)
                }
            }
        }
    }
    var initialConsumed by remember(initialVideos) { mutableStateOf(initialVideos.isNotEmpty()) }

    LaunchedEffect(initialVideos) {
        if (!initialConsumed && initialVideos.isNotEmpty()) {
            initialVideos.mapNotNull(::videoToSendFileItem).forEach { item ->
                if (selectedFiles.none { it.file?.absolutePath == item.file?.absolutePath && it.uri == item.uri && it.fileName == item.fileName }) {
                    selectedFiles.add(item)
                }
            }
            initialConsumed = true
        }
    }
    var showVideoPicker by remember { mutableStateOf(false) }
    var showManualIpDialog by remember { mutableStateOf(false) }
    var manualIpText by remember { mutableStateOf("") }
    var manualPortText by remember { mutableStateOf(LocalSendDefaults.DEFAULT_PORT.toString()) }

    var pinEnabled by remember { mutableStateOf(false) }
    var sharePin by remember { mutableStateOf(generateFourDigitPin()) }

    var sendProgress by remember { mutableStateOf(TransferProgress()) }
    val cancelFlag = remember { AtomicBoolean(false) }
    var pinPromptPeer by remember { mutableStateOf<LocalSendDevice?>(null) }
    var pinPromptInput by remember { mutableStateOf("") }

    val devices by node.discoveredDevices.collectAsState()
    val localIp by node.localIp.collectAsState()
    val activePort by node.activePort.collectAsState()
    val isScanning by node.isScanning.collectAsState()
    val downloadCount by node.downloadCount.collectAsState()
    val serverError by node.serverError.collectAsState()

    val anyFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        uris.forEach { uri ->
            val item = resolveSendFileFromUri(context, uri)
            if (item != null && selectedFiles.none { it.fileName == item.fileName && it.sizeBytes == item.sizeBytes }) {
                selectedFiles.add(item)
            }
        }
    }

    LaunchedEffect(selectedTab) {
        node.start(if (selectedTab == 0) LocalSendMode.SEND_NEARBY else LocalSendMode.SEND_LINK)
    }
    LaunchedEffect(selectedFiles.toList()) {
        node.updateSharedFiles(selectedFiles.toList())
    }
    LaunchedEffect(pinEnabled, sharePin, selectedTab) {
        node.setPin(if (selectedTab == 1 && pinEnabled) sharePin else null)
    }
    DisposableEffect(node) {
        onDispose { node.stop() }
    }

    fun startSend(peer: LocalSendDevice, pin: String? = null) {
        if (selectedFiles.isEmpty()) {
            Toast.makeText(context, context.getString(R.string.tools_send_pick_first), Toast.LENGTH_SHORT).show()
            return
        }
        cancelFlag.set(false)
        scope.launch {
            val result = node.sendFilesToPeer(
                peer = peer,
                files = selectedFiles.toList(),
                pin = pin,
                onProgress = { sendProgress = it },
                isCancelled = { cancelFlag.get() }
            )
            if (result == TransferState.PIN_REQUIRED) {
                pinPromptPeer = peer
                pinPromptInput = ""
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ToolSubHeader(
            title = stringResource(R.string.tools_send_title),
            subtitle = if (localIp.isNotBlank()) "$localIp:$activePort" else stringResource(R.string.tools_wifi_needed),
            badge = "LocalSend v2",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // File selection card
            item {
                ToolCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                R.string.tools_send_selected_header,
                                selectedFiles.size,
                                formatToolFileSize(selectedFiles.sumOf { it.sizeBytes })
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (selectedFiles.isNotEmpty()) {
                            TextButton(onClick = { selectedFiles.clear() }) {
                                Text(stringResource(R.string.tools_clear))
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showVideoPicker = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_movie),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.tools_pick_videos), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { anyFilePicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_folder_open),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.tools_pick_files), maxLines = 1)
                        }
                    }
                    if (selectedFiles.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        selectedFiles.take(8).forEach { item ->
                            val isThumbable = item.mimeType.startsWith("video/") || item.mimeType.startsWith("image/")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isThumbable) {
                                    ToolMediaThumbnail(
                                        path = item.file?.absolutePath,
                                        uri = item.uri,
                                        isVideo = item.mimeType.startsWith("video/"),
                                        cornerRadius = 8.dp,
                                        modifier = Modifier.size(width = 52.dp, height = 38.dp)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 52.dp, height = 38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(
                                                if (item.mimeType.startsWith("audio/")) R.drawable.ic_tabler_music
                                                else R.drawable.ic_tabler_file_import
                                            ),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.fileName,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatToolFileSize(item.sizeBytes),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp
                                    )
                                }
                                IconButton(
                                    onClick = { selectedFiles.remove(item) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_x),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        if (selectedFiles.size > 8) {
                            Text(
                                text = "+${selectedFiles.size - 8} more",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // Progress card when sending
            if (sendProgress.state != TransferState.IDLE) {
                item {
                    TransferStatusCard(
                        progress = sendProgress,
                        onCancel = { cancelFlag.set(true) },
                        onDismiss = { sendProgress = TransferProgress() }
                    )
                }
            }

            // Mode toggle
            item {
                ModePillToggle(
                    firstLabel = stringResource(R.string.tools_send_mode_nearby),
                    secondLabel = stringResource(R.string.tools_send_mode_link),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it }
                )
            }

            if (selectedTab == 0) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { node.sendDiscoveryPulse() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_refresh),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.tools_refresh), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { node.scanSubnet() },
                            enabled = !isScanning,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isScanning) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_search),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.tools_scan_lan), maxLines = 1)
                        }
                        OutlinedButton(onClick = { showManualIpDialog = true }) {
                            Text("IP")
                        }
                    }
                }

                if (devices.isEmpty()) {
                    item {
                        ToolCard {
                            Text(
                                text = stringResource(R.string.tools_no_devices_title),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.tools_no_devices_desc),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                } else {
                    items(devices, key = { "${it.ip}:${it.port}" }) { device ->
                        ToolCard(
                            modifier = Modifier.clickable { startSend(device) }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(
                                            when (device.deviceType) {
                                                "desktop" -> R.drawable.ic_tabler_device_tv
                                                else -> R.drawable.ic_tabler_broadcast
                                            }
                                        ),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = device.alias,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${device.deviceModel} · ${device.ip}:${device.port} (${device.protocol.uppercase()})",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_send),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                item {
                    ToolCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.tools_require_pin),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                if (pinEnabled) {
                                    Text(
                                        text = "PIN: $sharePin",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Switch(
                                checked = pinEnabled,
                                onCheckedChange = {
                                    pinEnabled = it
                                    if (it && sharePin.isBlank()) sharePin = generateFourDigitPin()
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        if (!serverError.isNullOrBlank()) {
                            Text(
                                text = serverError!!,
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 13.sp
                            )
                        } else if (localIp.isBlank()) {
                            Text(
                                text = stringResource(R.string.tools_wifi_needed),
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 13.sp
                            )
                        } else {
                            QrCard(
                                url = "http://$localIp:$activePort",
                                caption = stringResource(R.string.tools_link_qr_caption, downloadCount)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showVideoPicker) {
        LibraryVideoPickerDialog(
            videos = allVideos,
            multiSelect = true,
            title = stringResource(R.string.tools_pick_videos),
            onDismiss = { showVideoPicker = false },
            onMultiSelected = { picked ->
                picked.forEach { v ->
                    val f = File(v.path)
                    if (f.exists() && selectedFiles.none { it.file?.absolutePath == f.absolutePath }) {
                        selectedFiles.add(
                            SendFileItem(
                                fileName = f.name,
                                sizeBytes = f.length(),
                                mimeType = guessMimeType(f.name),
                                file = f
                            )
                        )
                    }
                }
                showVideoPicker = false
            }
        )
    }

    if (showManualIpDialog) {
        AlertDialog(
            onDismissRequest = { showManualIpDialog = false },
            title = { Text(stringResource(R.string.tools_manual_ip_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = manualIpText,
                        onValueChange = { manualIpText = it },
                        label = { Text("IP Address (e.g. 192.168.1.25)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = manualPortText,
                        onValueChange = { manualPortText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Port") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val ip = manualIpText.trim()
                        val port = manualPortText.toIntOrNull() ?: LocalSendDefaults.DEFAULT_PORT
                        showManualIpDialog = false
                        scope.launch {
                            val peer = node.probePeer(ip, port)
                            if (peer == null) {
                                Toast.makeText(context, context.getString(R.string.tools_device_not_found), Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Found: ${peer.alias}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                ) {
                    Text(stringResource(R.string.tools_connect))
                }
            },
            dismissButton = {
                TextButton(onClick = { showManualIpDialog = false }) {
                    Text(stringResource(R.string.tools_cancel))
                }
            }
        )
    }

    pinPromptPeer?.let { targetPeer ->
        AlertDialog(
            onDismissRequest = { pinPromptPeer = null },
            title = { Text(stringResource(R.string.tools_enter_receiver_pin)) },
            text = {
                OutlinedTextField(
                    value = pinPromptInput,
                    onValueChange = { pinPromptInput = it },
                    label = { Text("PIN") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val pin = pinPromptInput
                    pinPromptPeer = null
                    startSend(targetPeer, pin)
                }) {
                    Text(stringResource(R.string.tools_send_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pinPromptPeer = null }) {
                    Text(stringResource(R.string.tools_cancel))
                }
            }
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// File Receive Screen (LocalSend Protocol v2 + Browser Upload QR)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun FileReceiveToolScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onPlayVideo: (List<VideoItem>, Int) -> Unit,
    onPlayAudio: (List<AudioItem>, Int) -> Unit
) {
    val context = LocalContext.current
    val node = remember { LocalSendNode(context) }

    var quickSave by remember { mutableStateOf(false) }
    var pinEnabled by remember { mutableStateOf(false) }
    var receivePin by remember { mutableStateOf(generateFourDigitPin()) }

    val localIp by node.localIp.collectAsState()
    val activePort by node.activePort.collectAsState()
    val serverRunning by node.serverRunning.collectAsState()
    val serverError by node.serverError.collectAsState()
    val incomingOffer by node.incomingOffer.collectAsState()
    val receiveProgress by node.receiveProgress.collectAsState()
    val receivedFiles by node.receivedFiles.collectAsState()

    LaunchedEffect(node) {
        node.onFileReceived = { record ->
            if (record.mimeType.startsWith("video/") || record.mimeType.startsWith("audio/")) {
                viewModel.reloadLibrarySilently()
            }
        }
        node.start(LocalSendMode.RECEIVE)
    }
    LaunchedEffect(quickSave) { node.setQuickSave(quickSave) }
    LaunchedEffect(pinEnabled, receivePin) {
        node.setPin(if (pinEnabled) receivePin else null)
    }
    DisposableEffect(node) {
        onDispose { node.stop() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ToolSubHeader(
            title = stringResource(R.string.tools_receive_title),
            subtitle = if (serverRunning) "${node.alias} · $localIp:$activePort" else stringResource(R.string.tools_starting_server),
            badge = "LocalSend v2",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 150.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!serverError.isNullOrBlank()) {
                item {
                    ToolCard {
                        Text(serverError!!, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                    }
                }
            }

            // Incoming transfer offer card
            incomingOffer?.let { offer ->
                item {
                    ToolCard(
                        modifier = Modifier.background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f), RoundedCornerShape(16.dp))
                    ) {
                        Text(
                            text = stringResource(R.string.tools_incoming_offer_title, offer.senderAlias),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${offer.senderModel} · ${offer.senderIp} · ${offer.files.size} file(s) · ${formatToolFileSize(offer.totalBytes)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        offer.files.take(5).forEach { f ->
                            Text(
                                text = "• ${f.fileName} (${formatToolFileSize(f.sizeBytes)})",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (offer.files.size > 5) {
                            Text("+${offer.files.size - 5} more", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { node.respondToOffer(false) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.tools_decline))
                            }
                            Button(
                                onClick = { node.respondToOffer(true) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.tools_accept))
                            }
                        }
                    }
                }
            }

            // Receive progress
            if (receiveProgress.state != TransferState.IDLE) {
                item {
                    TransferStatusCard(
                        progress = receiveProgress,
                        onCancel = {},
                        onDismiss = {}
                    )
                }
            }

            // Settings card
            item {
                ToolCard {
                    Text(
                        text = node.alias,
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.tools_receive_visible_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.tools_quick_save),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = stringResource(R.string.tools_quick_save_sub),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                        Switch(checked = quickSave, onCheckedChange = { quickSave = it })
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.tools_require_pin),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            if (pinEnabled) {
                                Text(
                                    text = "PIN: $receivePin",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Switch(
                            checked = pinEnabled,
                            onCheckedChange = {
                                pinEnabled = it
                                if (it && receivePin.isBlank()) receivePin = generateFourDigitPin()
                            }
                        )
                    }
                }
            }

            // Browser upload QR
            if (localIp.isNotBlank()) {
                item {
                    ToolCard {
                        Text(
                            text = stringResource(R.string.tools_receive_browser_title),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        QrCard(
                            url = "http://$localIp:$activePort",
                            caption = stringResource(R.string.tools_receive_browser_sub)
                        )
                    }
                }
            }

            // Received files list
            if (receivedFiles.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.tools_received_files_header, receivedFiles.size),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                    )
                }
                items(receivedFiles, key = { it.file.absolutePath + it.receivedAtMs }) { rec ->
                    ReceivedFileRow(
                        record = rec,
                        onPlay = {
                            if (rec.mimeType.startsWith("video/")) {
                                onPlayVideo(
                                    listOf(
                                        VideoItem(
                                            id = rec.receivedAtMs,
                                            title = rec.name,
                                            path = rec.file.absolutePath,
                                            duration = 0L,
                                            size = rec.sizeBytes,
                                            width = 0,
                                            height = 0,
                                            dateAdded = rec.receivedAtMs / 1000L,
                                            folderPath = rec.file.parent.orEmpty(),
                                            folderName = rec.file.parentFile?.name.orEmpty()
                                        )
                                    ),
                                    0
                                )
                            } else if (rec.mimeType.startsWith("audio/")) {
                                onPlayAudio(
                                    listOf(
                                        AudioItem(
                                            id = rec.receivedAtMs,
                                            title = rec.name.substringBeforeLast('.'),
                                            artist = "Received",
                                            path = rec.file.absolutePath,
                                            duration = 0L,
                                            size = rec.sizeBytes,
                                            dateAdded = rec.receivedAtMs / 1000L
                                        )
                                    ),
                                    0
                                )
                            } else {
                                Toast.makeText(context, rec.file.absolutePath, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ReceivedFileRow(record: ReceivedFileRecord, onPlay: () -> Unit) {
    val isPlayable = record.mimeType.startsWith("video/") || record.mimeType.startsWith("audio/")
    val isThumbable = record.mimeType.startsWith("video/") || record.mimeType.startsWith("image/")
    ToolCard(modifier = Modifier.clickable(enabled = isPlayable, onClick = onPlay)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isThumbable) {
                ToolMediaThumbnail(
                    path = record.file.absolutePath,
                    isVideo = record.mimeType.startsWith("video/"),
                    cornerRadius = 10.dp,
                    modifier = Modifier.size(width = 56.dp, height = 40.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 56.dp, height = 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(
                            if (record.mimeType.startsWith("audio/")) R.drawable.ic_tabler_music
                            else R.drawable.ic_tabler_file_import
                        ),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.name,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${formatToolFileSize(record.sizeBytes)} · Downloads/VidMax",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }
            if (isPlayable) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_player_play),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun TransferStatusCard(
    progress: TransferProgress,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    ToolCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = when (progress.state) {
                    TransferState.WAITING_ACCEPT -> stringResource(R.string.tools_waiting_accept)
                    TransferState.TRANSFERRING -> "${progress.currentFileName} (${progress.currentFileIndex}/${progress.totalFiles})"
                    TransferState.COMPLETED -> stringResource(R.string.tools_transfer_done)
                    TransferState.CANCELLED -> stringResource(R.string.tools_transfer_cancelled)
                    TransferState.PIN_REQUIRED -> stringResource(R.string.tools_enter_receiver_pin)
                    TransferState.FAILED -> progress.errorMessage ?: stringResource(R.string.tools_transfer_failed)
                    TransferState.IDLE -> ""
                },
                color = if (progress.state == TransferState.FAILED) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (progress.state == TransferState.TRANSFERRING || progress.state == TransferState.WAITING_ACCEPT) {
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.tools_cancel))
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("OK")
                }
            }
        }
        if (progress.state == TransferState.TRANSFERRING) {
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { progress.fraction },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${formatToolFileSize(progress.bytesTransferred)} / ${formatToolFileSize(progress.totalBytes)} · ${formatToolFileSize(progress.speedBytesPerSec)}/s",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
        }
    }
}

private fun generateFourDigitPin(): String {
    val n = SecureRandom().nextInt(9000) + 1000
    return n.toString()
}
