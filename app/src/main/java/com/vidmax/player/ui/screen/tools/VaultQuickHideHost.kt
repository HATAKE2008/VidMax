package com.vidmax.player.ui.screen.tools

import android.app.Activity
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidmax.player.R
import com.vidmax.player.data.model.VideoItem
import com.vidmax.player.tools.PrivateVaultManager
import com.vidmax.player.ui.components.DialogCancelButton
import com.vidmax.player.ui.components.DialogConfirmButton
import com.vidmax.player.ui.components.DialogHeaderBadge
import com.vidmax.player.utils.StorageAccess
import com.vidmax.player.viewmodel.LibraryViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.crypto.SecretKey

/**
 * Self-contained dialog host to hide one or more videos straight into Private Vault
 * from HomeScreen without leaving the browsing context.
 */
@Composable
fun VaultQuickHideHost(
    videos: List<VideoItem>,
    viewModel: LibraryViewModel,
    onCompleted: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingConsentHides by remember { mutableStateOf<List<PrivateVaultManager.StagedHide>>(emptyList()) }
    var pendingImmediateHiddenCount by remember { mutableIntStateOf(0) }
    var pendingFailureCount by remember { mutableIntStateOf(0) }
    var pendingFailureMessage by remember { mutableStateOf<String?>(null) }
    var activeVaultKey by remember { mutableStateOf<SecretKey?>(null) }
    var accessPromptMessage by remember { mutableStateOf<String?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    val deleteConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val pending = pendingConsentHides
        val immediateCount = pendingImmediateHiddenCount
        val failCount = pendingFailureCount
        val failMessage = pendingFailureMessage
        val key = activeVaultKey
        pendingConsentHides = emptyList()
        pendingImmediateHiddenCount = 0
        pendingFailureCount = 0
        pendingFailureMessage = null
        activeVaultKey = null

        scope.launch {
            if (result.resultCode == Activity.RESULT_OK && key != null) {
                val committed = PrivateVaultManager.commitStagedEntries(context, pending, key)
                if (committed.isNotEmpty()) {
                    viewModel.onFilesHiddenFromLibrary(committed.map { it.originalPath }.toSet())
                }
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
                isBusy = false
                if (totalHidden > 0) onCompleted(totalHidden) else onDismiss()
            } else {
                PrivateVaultManager.rollbackStagedEntries(context, pending)
                if (immediateCount > 0) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.tools_vault_hidden_toast, immediateCount),
                        Toast.LENGTH_SHORT
                    ).show()
                    isBusy = false
                    onCompleted(immediateCount)
                } else {
                    Toast.makeText(
                        context,
                        context.getString(R.string.tools_vault_hide_cancelled),
                        Toast.LENGTH_SHORT
                    ).show()
                    isBusy = false
                    onDismiss()
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            val leftover = pendingConsentHides
            if (leftover.isNotEmpty()) {
                pendingConsentHides = emptyList()
                CoroutineScope(Dispatchers.IO).launch {
                    PrivateVaultManager.rollbackStagedEntries(context, leftover)
                }
            }
        }
    }

    if (accessPromptMessage != null) {
        AlertDialog(
            onDismissRequest = {
                accessPromptMessage = null
                onDismiss()
            },
            shape = RoundedCornerShape(28.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = {
                DialogHeaderBadge(
                    icon = ImageVector.vectorResource(R.drawable.ic_tabler_shield_lock),
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                    contentColor = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(stringResource(R.string.tools_vault_need_access_title), fontWeight = FontWeight.Bold) },
            text = { Text(accessPromptMessage!!) },
            confirmButton = {
                DialogConfirmButton(
                    label = stringResource(R.string.tools_vault_grant_access),
                    onClick = {
                        accessPromptMessage = null
                        onDismiss()
                        StorageAccess.openAllFilesAccessSettings(context)
                    }
                )
            },
            dismissButton = {
                DialogCancelButton(
                    label = stringResource(R.string.tools_cancel),
                    onClick = {
                        accessPromptMessage = null
                        onDismiss()
                    }
                )
            }
        )
        return
    }

    if (videos.isEmpty()) return

    val pinIsSet = remember(videos) { PrivateVaultManager.isPinSet(context) }
    var pinInput by remember(videos) { mutableStateOf("") }
    var confirmPin by remember(videos) { mutableStateOf("") }
    var pinError by remember(videos) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            DialogHeaderBadge(
                icon = ImageVector.vectorResource(R.drawable.ic_tabler_shield_lock),
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                contentColor = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = stringResource(R.string.home_vault_dialog_title),
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (pinIsSet) {
                        stringResource(R.string.home_vault_dialog_desc, videos.size)
                    } else {
                        stringResource(R.string.home_vault_setup_desc, videos.size)
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp
                )
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = {
                        pinInput = it.filter(Char::isDigit).take(6)
                        pinError = null
                    },
                    label = { Text(stringResource(R.string.home_vault_pin_label)) },
                    singleLine = true,
                    enabled = !isBusy,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )
                if (!pinIsSet) {
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = {
                            confirmPin = it.filter(Char::isDigit).take(6)
                            pinError = null
                        },
                        label = { Text(stringResource(R.string.home_vault_confirm_pin_label)) },
                        singleLine = true,
                        enabled = !isBusy,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                }
                if (isBusy) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text(
                            text = stringResource(R.string.home_vault_hiding),
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                pinError?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && pinInput.length in 4..6 && (pinIsSet || confirmPin.length in 4..6),
                shape = RoundedCornerShape(14.dp),
                onClick = {
                    if (!pinIsSet && pinInput != confirmPin) {
                        pinError = context.getString(R.string.tools_vault_pin_mismatch)
                        return@Button
                    }
                    isBusy = true
                    pinError = null
                    scope.launch {
                        val key = if (pinIsSet) {
                            PrivateVaultManager.verifyPin(context, pinInput)
                        } else {
                            PrivateVaultManager.setupPin(context, pinInput)
                        }
                        if (key == null) {
                            isBusy = false
                            pinError = context.getString(R.string.tools_vault_wrong_pin)
                            pinInput = ""
                            return@launch
                        }

                        val outcomes = videos.map { video ->
                            PrivateVaultManager.hideFile(context, video.path, key, video.id)
                        }
                        val hidden = outcomes.filterIsInstance<PrivateVaultManager.HideOutcome.Hidden>().map { it.entry }
                        val needsConsent = outcomes.filterIsInstance<PrivateVaultManager.HideOutcome.NeedsDeleteConsent>().map { it.staged }
                        val failures = outcomes.filterIsInstance<PrivateVaultManager.HideOutcome.Failed>()

                        if (hidden.isNotEmpty()) {
                            viewModel.onFilesHiddenFromLibrary(hidden.map { it.originalPath }.toSet())
                        }

                        if (needsConsent.isNotEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            pendingConsentHides = needsConsent
                            pendingImmediateHiddenCount = hidden.size
                            pendingFailureCount = failures.size
                            pendingFailureMessage = failures.firstOrNull()?.message
                            activeVaultKey = key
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
                                return@launch
                            } else {
                                pendingConsentHides = emptyList()
                                pendingImmediateHiddenCount = 0
                                pendingFailureCount = 0
                                pendingFailureMessage = null
                                activeVaultKey = null
                                PrivateVaultManager.rollbackStagedEntries(context, needsConsent)
                                isBusy = false
                                accessPromptMessage = context.getString(R.string.tools_vault_need_access_msg)
                                return@launch
                            }
                        }

                        if (needsConsent.isNotEmpty()) {
                            PrivateVaultManager.rollbackStagedEntries(context, needsConsent)
                        }

                        isBusy = false
                        val allFailures = if (needsConsent.isNotEmpty() && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
                            failures + PrivateVaultManager.HideOutcome.Failed(
                                "All Files Access is required to remove the original file.",
                                needsFullAccess = true
                            )
                        } else {
                            failures
                        }

                        when {
                            hidden.isNotEmpty() && allFailures.isEmpty() -> {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.tools_vault_hidden_toast, hidden.size),
                                    Toast.LENGTH_SHORT
                                ).show()
                                onCompleted(hidden.size)
                            }
                            hidden.isNotEmpty() -> {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.tools_vault_partial_hidden, hidden.size, allFailures.size),
                                    Toast.LENGTH_LONG
                                ).show()
                                onCompleted(hidden.size)
                            }
                            allFailures.any { it.needsFullAccess } || (hidden.isEmpty() && needsConsent.isNotEmpty()) -> {
                                accessPromptMessage = context.getString(R.string.tools_vault_need_access_msg)
                            }
                            else -> {
                                Toast.makeText(
                                    context,
                                    context.getString(
                                        R.string.tools_vault_hide_failed,
                                        allFailures.size.coerceAtLeast(1),
                                        allFailures.firstOrNull()?.message ?: "Unknown error"
                                    ),
                                    Toast.LENGTH_LONG
                                ).show()
                                onDismiss()
                            }
                        }
                    }
                }
            ) {
                Text(stringResource(R.string.home_vault_hide_btn))
            }
        },
        dismissButton = {
            TextButton(enabled = !isBusy, onClick = onDismiss) {
                Text(stringResource(R.string.tools_cancel))
            }
        }
    )
}
