package com.vidmax.player.ui.screen.tools

import android.app.Activity
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.vidmax.player.R
import com.vidmax.player.tools.PrivateVaultManager
import com.vidmax.player.tools.VaultEntry
import com.vidmax.player.tools.VaultStreamProxy
import com.vidmax.player.tools.formatToolFileSize
import com.vidmax.player.ui.player.PlayerActivity
import com.vidmax.player.utils.StorageAccess
import com.vidmax.player.viewmodel.LibraryViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.crypto.SecretKey

@Composable
fun PrivateVaultToolScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allVideos by viewModel.allVideos.collectAsState()

    val hostActivity = remember(context) { context as? ComponentActivity }
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(hostActivity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        hostActivity?.lifecycle?.addObserver(observer)
        onDispose { hostActivity?.lifecycle?.removeObserver(observer) }
    }
    val hasFullAccess = remember(context, resumeTick) {
        StorageAccess.hasFullStorageAccess(context)
    }

    var pinIsSet by remember { mutableStateOf(PrivateVaultManager.isPinSet(context)) }
    var vaultKey by remember { mutableStateOf<SecretKey?>(null) }
    var entries by remember { mutableStateOf<List<VaultEntry>>(emptyList()) }
    var isBusy by remember { mutableStateOf(false) }

    var pinInput by remember { mutableStateOf("") }
    var firstSetupPin by remember { mutableStateOf<String?>(null) }
    var pinError by remember { mutableStateOf<String?>(null) }

    var showVideoPicker by remember { mutableStateOf(false) }
    var pendingDeleteEntry by remember { mutableStateOf<VaultEntry?>(null) }
    var showChangePinDialog by remember { mutableStateOf(false) }

    var pendingConsentHides by remember { mutableStateOf<List<PrivateVaultManager.StagedHide>>(emptyList()) }
    var pendingImmediateHiddenCount by remember { mutableIntStateOf(0) }
    var pendingFailureCount by remember { mutableIntStateOf(0) }
    var pendingFailureMessage by remember { mutableStateOf<String?>(null) }
    var accessPromptMessage by remember { mutableStateOf<String?>(null) }

    fun showHideSummary(hiddenCount: Int, failures: List<PrivateVaultManager.HideOutcome.Failed>) {
        when {
            hiddenCount > 0 && failures.isEmpty() -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.tools_vault_hidden_toast, hiddenCount),
                    Toast.LENGTH_SHORT
                ).show()
            }
            hiddenCount > 0 && failures.isNotEmpty() -> {
                Toast.makeText(
                    context,
                    context.getString(R.string.tools_vault_partial_hidden, hiddenCount, failures.size),
                    Toast.LENGTH_LONG
                ).show()
            }
            failures.isNotEmpty() -> {
                if (failures.any { it.needsFullAccess }) {
                    accessPromptMessage = context.getString(R.string.tools_vault_need_access_msg)
                } else {
                    Toast.makeText(
                        context,
                        context.getString(
                            R.string.tools_vault_hide_failed,
                            failures.size,
                            failures.first().message
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val deleteConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pending = pendingConsentHides
        val immediateCount = pendingImmediateHiddenCount
        val failCount = pendingFailureCount
        val failMessage = pendingFailureMessage
        pendingConsentHides = emptyList()
        pendingImmediateHiddenCount = 0
        pendingFailureCount = 0
        pendingFailureMessage = null

        val key = vaultKey
        scope.launch {
            if (result.resultCode == Activity.RESULT_OK && key != null) {
                val committed = PrivateVaultManager.commitStagedEntries(context, pending, key)
                if (committed.isNotEmpty()) {
                    viewModel.onFilesHiddenFromLibrary(committed.map { it.originalPath }.toSet())
                }
                entries = PrivateVaultManager.loadEntries(context, key)
                val totalHidden = immediateCount + committed.size
                val failedTotal = failCount + (pending.size - committed.size)
                when {
                    totalHidden > 0 && failedTotal == 0 -> {
                        Toast.makeText(
                            context,
                            context.getString(R.string.tools_vault_hidden_toast, totalHidden),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    totalHidden > 0 && failedTotal > 0 -> {
                        Toast.makeText(
                            context,
                            context.getString(R.string.tools_vault_partial_hidden, totalHidden, failedTotal),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    else -> {
                        Toast.makeText(
                            context,
                            context.getString(
                                R.string.tools_vault_hide_failed,
                                failedTotal.coerceAtLeast(1),
                                failMessage ?: "Could not remove original file"
                            ),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } else {
                PrivateVaultManager.rollbackStagedEntries(context, pending)
                if (immediateCount > 0) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.tools_vault_hidden_toast, immediateCount),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        context,
                        context.getString(R.string.tools_vault_hide_cancelled),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
            isBusy = false
        }
    }

    suspend fun handleHideOutcomes(outcomes: List<PrivateVaultManager.HideOutcome>, key: SecretKey) {
        val hiddenEntries = outcomes.filterIsInstance<PrivateVaultManager.HideOutcome.Hidden>().map { it.entry }
        val needsConsent = outcomes.filterIsInstance<PrivateVaultManager.HideOutcome.NeedsDeleteConsent>().map { it.staged }
        val failures = outcomes.filterIsInstance<PrivateVaultManager.HideOutcome.Failed>()

        if (hiddenEntries.isNotEmpty()) {
            viewModel.onFilesHiddenFromLibrary(hiddenEntries.map { it.originalPath }.toSet())
            entries = PrivateVaultManager.loadEntries(context, key)
        }

        if (needsConsent.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pendingConsentHides = needsConsent
            pendingImmediateHiddenCount = hiddenEntries.size
            pendingFailureCount = failures.size
            pendingFailureMessage = failures.firstOrNull()?.message
            val launchResult = runCatching {
                val pendingIntent = MediaStore.createDeleteRequest(
                    context.contentResolver,
                    needsConsent.map { it.deleteUri }
                )
                deleteConsentLauncher.launch(
                    IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                )
            }
            if (launchResult.isSuccess) {
                return
            } else {
                pendingConsentHides = emptyList()
                pendingImmediateHiddenCount = 0
                pendingFailureCount = 0
                pendingFailureMessage = null
                PrivateVaultManager.rollbackStagedEntries(context, needsConsent)
                isBusy = false
                accessPromptMessage = context.getString(R.string.tools_vault_need_access_msg)
                return
            }
        }

        if (needsConsent.isNotEmpty()) {
            PrivateVaultManager.rollbackStagedEntries(context, needsConsent)
        }
        isBusy = false
        if (hiddenEntries.isEmpty() && needsConsent.isNotEmpty() && failures.isEmpty()) {
            accessPromptMessage = context.getString(R.string.tools_vault_need_access_msg)
        } else {
            val allFailures = if (needsConsent.isNotEmpty() && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                failures + PrivateVaultManager.HideOutcome.Failed(
                    "All Files Access is required to remove the original file.",
                    needsFullAccess = true
                )
            } else {
                failures
            }
            showHideSummary(hiddenEntries.size, allFailures)
        }
    }

    val anyFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val key = vaultKey ?: return@rememberLauncherForActivityResult
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        isBusy = true
        scope.launch {
            val outcomes = uris.map { uri -> PrivateVaultManager.hideUri(context, uri, key) }
            handleHideOutcomes(outcomes, key)
        }
    }

    LaunchedEffect(vaultKey) {
        val key = vaultKey
        entries = if (key != null) PrivateVaultManager.loadEntries(context, key) else emptyList()
    }

    DisposableEffect(Unit) {
        onDispose {
            VaultStreamProxy.stopInstance()
            PrivateVaultManager.clearThumbnailCache()
            vaultKey = null
            val leftover = pendingConsentHides
            if (leftover.isNotEmpty()) {
                pendingConsentHides = emptyList()
                CoroutineScope(Dispatchers.IO).launch {
                    PrivateVaultManager.rollbackStagedEntries(context, leftover)
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ToolSubHeader(
            title = stringResource(R.string.tools_vault_title),
            subtitle = if (vaultKey != null) {
                stringResource(R.string.tools_vault_count_sub, entries.size)
            } else {
                stringResource(R.string.tools_vault_locked_sub)
            },
            badge = "AES-256",
            onBack = onBack,
            trailing = if (vaultKey != null) {
                {
                    Row {
                        IconButton(onClick = { showChangePinDialog = true }) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_pencil),
                                contentDescription = stringResource(R.string.tools_vault_change_pin),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = {
                            VaultStreamProxy.stopInstance()
                            PrivateVaultManager.clearThumbnailCache()
                            vaultKey = null
                            pinInput = ""
                        }) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_shield_lock),
                                contentDescription = stringResource(R.string.tools_vault_lock),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            } else null
        )

        if (!hasFullAccess) {
            ToolCard(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                Text(
                    text = stringResource(R.string.tools_vault_storage_notice),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { StorageAccess.openAllFilesAccessSettings(context) },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_lock_open),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.tools_vault_grant_access))
                }
            }
        }

        if (vaultKey == null) {
            VaultPinPad(
                title = when {
                    !pinIsSet && firstSetupPin == null -> stringResource(R.string.tools_vault_create_pin)
                    !pinIsSet && firstSetupPin != null -> stringResource(R.string.tools_vault_confirm_pin)
                    else -> stringResource(R.string.tools_vault_enter_pin)
                },
                pin = pinInput,
                errorText = pinError,
                isBusy = isBusy,
                canSubmit = pinInput.length in 4..6,
                onDigit = { d ->
                    if (pinInput.length < 6) {
                        pinInput += d
                        pinError = null
                    }
                },
                onBackspace = {
                    if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1)
                    pinError = null
                },
                onSubmit = {
                    if (pinInput.length !in 4..6) return@VaultPinPad
                    if (!pinIsSet) {
                        if (firstSetupPin == null) {
                            firstSetupPin = pinInput
                            pinInput = ""
                        } else if (firstSetupPin == pinInput) {
                            val chosen = pinInput
                            isBusy = true
                            scope.launch {
                                val key = PrivateVaultManager.setupPin(context, chosen)
                                pinIsSet = true
                                firstSetupPin = null
                                pinInput = ""
                                pinError = null
                                vaultKey = key
                                isBusy = false
                            }
                        } else {
                            pinError = context.getString(R.string.tools_vault_pin_mismatch)
                            firstSetupPin = null
                            pinInput = ""
                        }
                    } else {
                        val candidate = pinInput
                        isBusy = true
                        scope.launch {
                            val key = PrivateVaultManager.verifyPin(context, candidate)
                            isBusy = false
                            if (key != null) {
                                vaultKey = key
                                pinInput = ""
                                pinError = null
                            } else {
                                pinError = context.getString(R.string.tools_vault_wrong_pin)
                                pinInput = ""
                            }
                        }
                    }
                }
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 150.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { showVideoPicker = true },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_eye_off),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.tools_vault_hide_videos), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { anyFilePicker.launch(arrayOf("*/*")) },
                            enabled = !isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_shield_lock),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.tools_vault_hide_files), maxLines = 1)
                        }
                    }
                }

                if (isBusy) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }

                if (entries.isEmpty() && !isBusy) {
                    item {
                        ToolCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_shield_lock),
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.tools_vault_empty_title),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.tools_vault_empty_desc),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                } else {
                    items(entries, key = { it.id }) { entry ->
                        val isPlayable = entry.mimeType.startsWith("video/") || entry.mimeType.startsWith("audio/")
                        val isThumbable = entry.mimeType.startsWith("video/") || entry.mimeType.startsWith("image/")
                        var thumbBitmap by remember(entry.id) { mutableStateOf<Bitmap?>(null) }
                        val activeKey = vaultKey
                        LaunchedEffect(entry.id, activeKey) {
                            if (isThumbable && activeKey != null) {
                                thumbBitmap = PrivateVaultManager.loadVaultThumbnail(context, entry, activeKey)
                            }
                        }
                        ToolCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 76.dp, height = 50.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val bmp = thumbBitmap
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(
                                                when {
                                                    entry.mimeType.startsWith("video/") -> R.drawable.ic_tabler_movie
                                                    entry.mimeType.startsWith("audio/") -> R.drawable.ic_tabler_music
                                                    else -> R.drawable.ic_tabler_shield_lock
                                                }
                                            ),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.originalName,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${formatToolFileSize(entry.sizeBytes)} · ${entry.originalPath.substringBeforeLast('/')}",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isPlayable) {
                                    TextButton(
                                        onClick = {
                                            val key = vaultKey ?: return@TextButton
                                            val url = runCatching {
                                                VaultStreamProxy.getInstance().register(context, entry, key)
                                            }.getOrNull()
                                            if (url != null) {
                                                PlayerActivity.start(context, listOf(url), 0)
                                            } else {
                                                Toast.makeText(context, "Playback error", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_player_play),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(stringResource(R.string.tools_play))
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        val key = vaultKey ?: return@TextButton
                                        isBusy = true
                                        scope.launch {
                                            val res = PrivateVaultManager.unhideEntry(context, entry, key)
                                            entries = PrivateVaultManager.loadEntries(context, key)
                                            isBusy = false
                                            res.onSuccess {
                                                viewModel.reloadLibrarySilently()
                                                Toast.makeText(context, context.getString(R.string.tools_vault_restored_toast), Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: "Restore failed", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_lock_open),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.tools_vault_unhide))
                                }
                                TextButton(
                                    onClick = { pendingDeleteEntry = entry },
                                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Icon(
                                        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_trash),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.tools_delete))
                                }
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
            multiSelect = true,
            title = stringResource(R.string.tools_vault_hide_videos),
            onDismiss = { showVideoPicker = false },
            onMultiSelected = { picked ->
                val key = vaultKey ?: return@LibraryVideoPickerDialog
                showVideoPicker = false
                isBusy = true
                scope.launch {
                    val outcomes = picked.map { v ->
                        PrivateVaultManager.hideFile(context, v.path, key, knownVideoId = v.id)
                    }
                    handleHideOutcomes(outcomes, key)
                }
            }
        )
    }

    pendingDeleteEntry?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteEntry = null },
            title = { Text(stringResource(R.string.tools_vault_delete_title)) },
            text = { Text(target.originalName) },
            confirmButton = {
                Button(
                    onClick = {
                        val key = vaultKey
                        pendingDeleteEntry = null
                        if (key != null) {
                            scope.launch {
                                PrivateVaultManager.deleteEntryPermanently(context, target, key)
                                entries = PrivateVaultManager.loadEntries(context, key)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(stringResource(R.string.tools_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteEntry = null }) {
                    Text(stringResource(R.string.tools_cancel))
                }
            }
        )
    }

    if (showChangePinDialog) {
        var oldPin by remember { mutableStateOf("") }
        var newPin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var changeErr by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showChangePinDialog = false },
            title = { Text(stringResource(R.string.tools_vault_change_pin)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = oldPin,
                        onValueChange = { oldPin = it.filter(Char::isDigit).take(6); changeErr = null },
                        label = { Text("Current PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                    )
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { newPin = it.filter(Char::isDigit).take(6); changeErr = null },
                        label = { Text("New PIN (4–6 digits)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { confirmPin = it.filter(Char::isDigit).take(6); changeErr = null },
                        label = { Text("Confirm New PIN") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
                    )
                    changeErr?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (newPin.length !in 4..6 || newPin != confirmPin) {
                        changeErr = context.getString(R.string.tools_vault_pin_mismatch)
                        return@Button
                    }
                    scope.launch {
                        val updated = PrivateVaultManager.changePin(context, oldPin, newPin)
                        if (updated != null) {
                            vaultKey = updated
                            showChangePinDialog = false
                            Toast.makeText(context, "PIN updated", Toast.LENGTH_SHORT).show()
                        } else {
                            changeErr = context.getString(R.string.tools_vault_wrong_pin)
                        }
                    }
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangePinDialog = false }) {
                    Text(stringResource(R.string.tools_cancel))
                }
            }
        )
    }

    accessPromptMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { accessPromptMessage = null },
            title = { Text(stringResource(R.string.tools_vault_need_access_title)) },
            text = { Text(msg) },
            confirmButton = {
                Button(onClick = {
                    accessPromptMessage = null
                    StorageAccess.openAllFilesAccessSettings(context)
                }) {
                    Text(stringResource(R.string.tools_vault_grant_access))
                }
            },
            dismissButton = {
                TextButton(onClick = { accessPromptMessage = null }) {
                    Text(stringResource(R.string.tools_cancel))
                }
            }
        )
    }
}

@Composable
private fun VaultPinPad(
    title: String,
    pin: String,
    errorText: String?,
    isBusy: Boolean,
    canSubmit: Boolean,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp)
            .padding(bottom = 120.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_shield_lock),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val dots = maxOf(4, pin.length)
            for (i in 0 until dots) {
                Box(
                    modifier = Modifier
                        .size(13.dp)
                        .clip(CircleShape)
                        .background(
                            if (i < pin.length) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .border(
                            width = 1.dp,
                            color = if (i < pin.length) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            shape = CircleShape
                        )
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (!errorText.isNullOrBlank()) {
            Text(errorText, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        } else {
            Spacer(modifier = Modifier.height(18.dp))
        }
        Spacer(modifier = Modifier.height(12.dp))
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("BACK", "0", "OK")
        )
        rows.forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.padding(vertical = 6.dp)
            ) {
                row.forEach { key ->
                    val isSubmit = key == "OK"
                    val isBack = key == "BACK"
                    val enabled = if (isSubmit) canSubmit && !isBusy else !isBusy
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(
                                if (isSubmit && canSubmit) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainer
                            )
                            .border(
                                width = 0.8.dp,
                                color = if (isSubmit && canSubmit) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                            .clickable(enabled = enabled) {
                                when (key) {
                                    "BACK" -> onBackspace()
                                    "OK" -> onSubmit()
                                    else -> onDigit(key)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isBack -> Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_arrow_left),
                                contentDescription = "Backspace",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                            isSubmit -> Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_check),
                                contentDescription = "Confirm",
                                tint = if (canSubmit) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.size(24.dp)
                            )
                            else -> Text(
                                text = key,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}
