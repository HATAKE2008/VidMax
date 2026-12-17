@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package com.vidmax.player.ui.screen

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.vidmax.player.BuildConfig
import com.vidmax.player.R
import com.vidmax.player.ui.components.UpdateResultDialog
import com.vidmax.player.utils.StorageAccess
import com.vidmax.player.utils.UpdateChecker
import kotlinx.coroutines.launch

/**
 * Tools hub: a calm grouped list of shortcuts that already exist in the app.
 * New utilities can be added as extra rows in the Utilities / Community cards.
 */
@Composable
fun ToolsScreen(
    networkAvailable: Boolean,
    onOpenSettings: () -> Unit,
    onOpenNetwork: () -> Unit
) {
    val context = LocalContext.current

    // Re-check storage access whenever the user returns from system settings.
    val hostActivity = remember(context) { context as? ComponentActivity }
    var resumeTick by remember { mutableStateOf(0) }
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

    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateChecker.CheckResult?>(null) }
    val scope = rememberCoroutineScope()
    val openLinkFail = stringResource(R.string.tools_open_link_fail)

    val openLink: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure {
            Toast.makeText(context, openLinkFail, Toast.LENGTH_SHORT).show()
        }
    }

    val checkForUpdates: () -> Unit = {
        if (!isCheckingUpdate) {
            isCheckingUpdate = true
            scope.launch {
                val result = UpdateChecker.checkForUpdate()
                isCheckingUpdate = false
                updateResult = result
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 150.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 8.dp)
            ) {
                Text(
                    text = stringResource(R.string.tools_title),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.tools_subtitle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }

        item { ToolSectionHeader(stringResource(R.string.tools_section_utilities)) }
        item {
            ToolGroupCard {
                ToolRow(
                    title = stringResource(R.string.tools_settings_title),
                    subtitle = stringResource(R.string.tools_settings_sub),
                    iconRes = R.drawable.ic_tabler_settings,
                    onClick = onOpenSettings
                )
                if (networkAvailable) {
                    ToolDivider()
                    ToolRow(
                        title = stringResource(R.string.tools_network_title),
                        subtitle = stringResource(R.string.tools_network_sub),
                        iconRes = R.drawable.ic_tabler_server,
                        onClick = onOpenNetwork
                    )
                }
                ToolDivider()
                ToolRow(
                    title = stringResource(R.string.tools_storage_title),
                    subtitle = stringResource(
                        if (hasFullAccess) R.string.tools_storage_enabled_sub
                        else R.string.tools_storage_disabled_sub
                    ),
                    iconRes = R.drawable.ic_tabler_lock_open,
                    onClick = { StorageAccess.openAllFilesAccessSettings(context) }
                )
                ToolDivider()
                ToolRow(
                    title = stringResource(R.string.tools_updates_title),
                    subtitle = if (isCheckingUpdate) {
                        stringResource(R.string.sett_checking_updates)
                    } else {
                        stringResource(R.string.sett_installed_version, BuildConfig.VERSION_NAME)
                    },
                    iconRes = R.drawable.ic_tabler_refresh,
                    trailing = {
                        if (isCheckingUpdate) {
                            LoadingIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            ToolChevron()
                        }
                    },
                    onClick = checkForUpdates
                )
            }
        }

        item { ToolSectionHeader(stringResource(R.string.tools_section_community)) }
        item {
            ToolGroupCard {
                ToolRow(
                    title = stringResource(R.string.tools_telegram_title),
                    subtitle = stringResource(R.string.tools_telegram_sub),
                    iconRes = R.drawable.ic_tabler_brand_telegram,
                    onClick = { openTelegramCommunity(context) }
                )
                ToolDivider()
                ToolRow(
                    title = stringResource(R.string.tools_github_title),
                    subtitle = stringResource(R.string.tools_github_sub),
                    iconRes = R.drawable.ic_tabler_brand_github,
                    onClick = { openLink(UpdateChecker.RELEASES_URL) }
                )
            }
        }
    }

    updateResult?.let { result ->
        UpdateResultDialog(
            result = result,
            onDismiss = { updateResult = null },
            onOpenUrl = { url ->
                updateResult = null
                openLink(url)
            }
        )
    }
}

@Composable
private fun ToolSectionHeader(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 4.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(12.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ToolGroupCard(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(vertical = 4.dp)
    ) {
        content()
    }
}

@Composable
private fun ToolDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 72.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    )
}

@Composable
private fun ToolRow(
    title: String,
    subtitle: String,
    iconRes: Int,
    trailing: @Composable () -> Unit = { ToolChevron() },
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        trailing()
    }
}

@Composable
private fun ToolChevron() {
    Icon(
        imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_chevron_right),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(22.dp)
    )
}
