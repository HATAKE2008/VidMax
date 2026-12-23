package com.vidmax.player.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidmax.player.R
import com.vidmax.player.data.model.AudioItem
import com.vidmax.player.data.model.VideoItem
import com.vidmax.player.ui.screen.tools.FileReceiveToolScreen
import com.vidmax.player.ui.screen.tools.FileSendToolScreen
import com.vidmax.player.ui.screen.tools.MediaInspectorToolScreen
import com.vidmax.player.ui.screen.tools.PrivateVaultToolScreen
import com.vidmax.player.ui.screen.tools.StorageCleanerToolScreen
import com.vidmax.player.ui.screen.tools.VideoMuteToolScreen
import com.vidmax.player.ui.screen.tools.VideoToMp3ToolScreen
import com.vidmax.player.ui.screen.tools.VideoTrimmerToolScreen
import com.vidmax.player.viewmodel.LibraryViewModel

private enum class ToolRoute {
    SEND,
    RECEIVE,
    VIDEO_TO_MP3,
    TRIMMER,
    MUTE,
    VAULT,
    CLEANER,
    INSPECTOR
}

/**
 * Dedicated Tools Panel containing only genuine media & file utilities:
 * LocalSend v2 File Send/Receive, Video to MP3 (LAME), Private Vault (AES-256),
 * Video Trimmer, Mute Video, Duplicate & Large File Cleaner, and Media Inspector.
 */
@Composable
fun ToolsScreen(
    viewModel: LibraryViewModel,
    onPlayVideo: (List<VideoItem>, Int) -> Unit,
    onPlayAudio: (List<AudioItem>, Int) -> Unit
) {
    var activeTool by rememberSaveable { mutableStateOf<ToolRoute?>(null) }

    BackHandler(enabled = activeTool != null) {
        activeTool = null
    }

    AnimatedContent(
        targetState = activeTool,
        transitionSpec = {
            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                scaleIn(initialScale = 0.97f, animationSpec = tween(220, easing = FastOutSlowInEasing)))
                .togetherWith(fadeOut(tween(180, easing = FastOutSlowInEasing)))
        },
        label = "toolsRouteTransition"
    ) { route ->
        when (route) {
            ToolRoute.SEND -> FileSendToolScreen(
                viewModel = viewModel,
                onBack = { activeTool = null }
            )
            ToolRoute.RECEIVE -> FileReceiveToolScreen(
                viewModel = viewModel,
                onBack = { activeTool = null },
                onPlayVideo = onPlayVideo,
                onPlayAudio = onPlayAudio
            )
            ToolRoute.VIDEO_TO_MP3 -> VideoToMp3ToolScreen(
                viewModel = viewModel,
                onBack = { activeTool = null },
                onPlayAudio = onPlayAudio
            )
            ToolRoute.TRIMMER -> VideoTrimmerToolScreen(
                viewModel = viewModel,
                onBack = { activeTool = null },
                onPlayVideo = onPlayVideo
            )
            ToolRoute.MUTE -> VideoMuteToolScreen(
                viewModel = viewModel,
                onBack = { activeTool = null },
                onPlayVideo = onPlayVideo
            )
            ToolRoute.VAULT -> PrivateVaultToolScreen(
                viewModel = viewModel,
                onBack = { activeTool = null }
            )
            ToolRoute.CLEANER -> StorageCleanerToolScreen(
                viewModel = viewModel,
                onBack = { activeTool = null }
            )
            ToolRoute.INSPECTOR -> MediaInspectorToolScreen(
                viewModel = viewModel,
                onBack = { activeTool = null }
            )
            null -> ToolsHubContent(onOpenTool = { activeTool = it })
        }
    }
}

@Composable
private fun ToolsHubContent(onOpenTool: (ToolRoute) -> Unit) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 150.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 6.dp)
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

        // File Transfer (LocalSend Protocol v2)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                ToolSectionHeader(
                    title = stringResource(R.string.tools_section_transfer),
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .padding(top = 8.dp, end = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "LocalSend v2",
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TransferActionCard(
                    title = stringResource(R.string.tools_send_title),
                    subtitle = stringResource(R.string.tools_send_sub),
                    iconRes = R.drawable.ic_tabler_send,
                    onClick = { onOpenTool(ToolRoute.SEND) },
                    modifier = Modifier.weight(1f)
                )
                TransferActionCard(
                    title = stringResource(R.string.tools_receive_title),
                    subtitle = stringResource(R.string.tools_receive_sub),
                    iconRes = R.drawable.ic_tabler_download,
                    onClick = { onOpenTool(ToolRoute.RECEIVE) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Media Tools
        item { ToolSectionHeader(stringResource(R.string.tools_section_media)) }
        item {
            ToolGroupCard {
                ToolRow(
                    title = stringResource(R.string.tools_mp3_title),
                    subtitle = stringResource(R.string.tools_mp3_sub),
                    iconRes = R.drawable.ic_tabler_music,
                    onClick = { onOpenTool(ToolRoute.VIDEO_TO_MP3) }
                )
                ToolDivider()
                ToolRow(
                    title = stringResource(R.string.tools_trim_title),
                    subtitle = stringResource(R.string.tools_trim_sub),
                    iconRes = R.drawable.ic_tabler_crop,
                    onClick = { onOpenTool(ToolRoute.TRIMMER) }
                )
                ToolDivider()
                ToolRow(
                    title = stringResource(R.string.tools_mute_title),
                    subtitle = stringResource(R.string.tools_mute_sub),
                    iconRes = R.drawable.ic_tabler_volume,
                    onClick = { onOpenTool(ToolRoute.MUTE) }
                )
            }
        }

        // Privacy & Storage
        item { ToolSectionHeader(stringResource(R.string.tools_section_privacy)) }
        item {
            ToolGroupCard {
                ToolRow(
                    title = stringResource(R.string.tools_vault_title),
                    subtitle = stringResource(R.string.tools_vault_sub),
                    iconRes = R.drawable.ic_tabler_lock,
                    onClick = { onOpenTool(ToolRoute.VAULT) }
                )
                ToolDivider()
                ToolRow(
                    title = stringResource(R.string.tools_cleaner_title),
                    subtitle = stringResource(R.string.tools_cleaner_sub),
                    iconRes = R.drawable.ic_tabler_trash,
                    onClick = { onOpenTool(ToolRoute.CLEANER) }
                )
                ToolDivider()
                ToolRow(
                    title = stringResource(R.string.tools_inspector_title),
                    subtitle = stringResource(R.string.tools_inspector_sub),
                    iconRes = R.drawable.ic_tabler_info_circle,
                    onClick = { onOpenTool(ToolRoute.INSPECTOR) }
                )
            }
        }
    }
}

@Composable
private fun TransferActionCard(
    title: String,
    subtitle: String,
    iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(iconRes),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp)
            )
        }
        Column {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun ToolSectionHeader(title: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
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
                tint = MaterialTheme.colorScheme.primary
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
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
    }
}
