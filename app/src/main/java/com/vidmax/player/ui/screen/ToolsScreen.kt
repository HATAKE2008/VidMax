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
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.vidmax.player.ui.components.GlassTopScrim
import com.vidmax.player.ui.screen.tools.FileReceiveToolScreen
import com.vidmax.player.ui.screen.tools.FileSendToolScreen
import com.vidmax.player.ui.screen.tools.MediaInspectorToolScreen
import com.vidmax.player.ui.screen.tools.PrivateVaultToolScreen
import com.vidmax.player.ui.screen.tools.StorageCleanerToolScreen
import com.vidmax.player.ui.screen.tools.VideoMuteToolScreen
import com.vidmax.player.ui.screen.tools.VideoToMp3ToolScreen
import com.vidmax.player.ui.screen.tools.VideoTrimmerToolScreen
import com.vidmax.player.viewmodel.LibraryViewModel

sealed class ToolLaunchRequest {
    abstract val requestId: Long

    data class SendFiles(
        val videos: List<VideoItem>,
        override val requestId: Long = System.nanoTime()
    ) : ToolLaunchRequest()

    data class VideoToMp3(
        val video: VideoItem,
        override val requestId: Long = System.nanoTime()
    ) : ToolLaunchRequest()

    data class TrimVideo(
        val video: VideoItem,
        override val requestId: Long = System.nanoTime()
    ) : ToolLaunchRequest()
}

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

private fun ToolLaunchRequest?.toToolRoute(): ToolRoute? = when (this) {
    is ToolLaunchRequest.SendFiles -> ToolRoute.SEND
    is ToolLaunchRequest.VideoToMp3 -> ToolRoute.VIDEO_TO_MP3
    is ToolLaunchRequest.TrimVideo -> ToolRoute.TRIMMER
    null -> null
}

private fun ToolLaunchRequest?.toVideos(): List<VideoItem> = when (this) {
    is ToolLaunchRequest.SendFiles -> videos
    is ToolLaunchRequest.VideoToMp3 -> listOf(video)
    is ToolLaunchRequest.TrimVideo -> listOf(video)
    null -> emptyList()
}

private val AccentBlue = Color(0xFF3B82F6)
private val AccentEmerald = Color(0xFF10B981)
private val AccentIndigo = Color(0xFF6366F1)
private val AccentAmber = Color(0xFFF59E0B)
private val AccentRose = Color(0xFFF43F5E)
private val AccentCyan = Color(0xFF06B6D4)
private val AccentSky = Color(0xFF0EA5E9)

/**
 * Dedicated Tools Panel containing only genuine media & file utilities:
 * LocalSend v2 File Send/Receive, Video to MP3 (LAME), Private Vault (AES-256),
 * Video Trimmer, Mute Video, Duplicate & Large File Cleaner, and Media Inspector.
 */
@Composable
fun ToolsScreen(
    viewModel: LibraryViewModel,
    onPlayVideo: (List<VideoItem>, Int) -> Unit,
    onPlayAudio: (List<AudioItem>, Int) -> Unit,
    launchRequest: ToolLaunchRequest? = null,
    onLaunchConsumed: () -> Unit = {}
) {
    var activeTool by rememberSaveable { mutableStateOf(launchRequest.toToolRoute()) }
    var preselectedVideos by remember { mutableStateOf(launchRequest.toVideos()) }
    var lastHandledRequestId by remember { mutableLongStateOf(launchRequest?.requestId ?: -1L) }

    val closeActiveTool = {
        activeTool = null
        preselectedVideos = emptyList()
    }

    LaunchedEffect(launchRequest?.requestId) {
        if (launchRequest != null) {
            if (launchRequest.requestId != lastHandledRequestId) {
                preselectedVideos = launchRequest.toVideos()
                activeTool = launchRequest.toToolRoute()
                lastHandledRequestId = launchRequest.requestId
            }
            onLaunchConsumed()
        }
    }

    BackHandler(enabled = activeTool != null) {
        closeActiveTool()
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
                onBack = closeActiveTool,
                initialVideos = preselectedVideos
            )
            ToolRoute.RECEIVE -> FileReceiveToolScreen(
                viewModel = viewModel,
                onBack = closeActiveTool,
                onPlayVideo = onPlayVideo,
                onPlayAudio = onPlayAudio
            )
            ToolRoute.VIDEO_TO_MP3 -> VideoToMp3ToolScreen(
                viewModel = viewModel,
                onBack = closeActiveTool,
                onPlayAudio = onPlayAudio,
                initialVideo = preselectedVideos.firstOrNull()
            )
            ToolRoute.TRIMMER -> VideoTrimmerToolScreen(
                viewModel = viewModel,
                onBack = closeActiveTool,
                onPlayVideo = onPlayVideo,
                initialVideo = preselectedVideos.firstOrNull()
            )
            ToolRoute.MUTE -> VideoMuteToolScreen(
                viewModel = viewModel,
                onBack = closeActiveTool,
                onPlayVideo = onPlayVideo
            )
            ToolRoute.VAULT -> PrivateVaultToolScreen(
                viewModel = viewModel,
                onBack = closeActiveTool
            )
            ToolRoute.CLEANER -> StorageCleanerToolScreen(
                viewModel = viewModel,
                onBack = closeActiveTool
            )
            ToolRoute.INSPECTOR -> MediaInspectorToolScreen(
                viewModel = viewModel,
                onBack = closeActiveTool
            )
            null -> ToolsHubContent(onOpenTool = {
                preselectedVideos = emptyList()
                activeTool = it
            })
        }
    }
}

@Composable
private fun ToolsHubContent(onOpenTool: (ToolRoute) -> Unit) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = statusBarTop + 14.dp, bottom = 150.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(R.string.tools_title),
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.tools_subtitle),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 3.dp)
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
                        .padding(top = 6.dp, end = 4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(AccentBlue.copy(alpha = 0.14f))
                        .padding(horizontal = 9.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "LocalSend v2",
                        color = AccentBlue,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TransferActionCard(
                    title = stringResource(R.string.tools_send_title),
                    subtitle = stringResource(R.string.tools_send_sub),
                    iconRes = R.drawable.ic_tabler_send,
                    accentColor = AccentBlue,
                    onClick = { onOpenTool(ToolRoute.SEND) },
                    modifier = Modifier.weight(1f)
                )
                TransferActionCard(
                    title = stringResource(R.string.tools_receive_title),
                    subtitle = stringResource(R.string.tools_receive_sub),
                    iconRes = R.drawable.ic_tabler_download,
                    accentColor = AccentEmerald,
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
                    iconRes = R.drawable.ic_tabler_file_music,
                    accentColor = AccentIndigo,
                    onClick = { onOpenTool(ToolRoute.VIDEO_TO_MP3) }
                )
                ToolDivider()
                ToolRow(
                    title = stringResource(R.string.tools_trim_title),
                    subtitle = stringResource(R.string.tools_trim_sub),
                    iconRes = R.drawable.ic_tabler_scissors,
                    accentColor = AccentAmber,
                    onClick = { onOpenTool(ToolRoute.TRIMMER) }
                )
                ToolDivider()
                ToolRow(
                    title = stringResource(R.string.tools_mute_title),
                    subtitle = stringResource(R.string.tools_mute_sub),
                    iconRes = R.drawable.ic_tabler_volume_off,
                    accentColor = AccentRose,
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
                    iconRes = R.drawable.ic_tabler_shield_lock,
                    accentColor = AccentEmerald,
                    onClick = { onOpenTool(ToolRoute.VAULT) }
                )
                ToolDivider()
                ToolRow(
                    title = stringResource(R.string.tools_cleaner_title),
                    subtitle = stringResource(R.string.tools_cleaner_sub),
                    iconRes = R.drawable.ic_tabler_sparkles,
                    accentColor = AccentCyan,
                    onClick = { onOpenTool(ToolRoute.CLEANER) }
                )
                ToolDivider()
                ToolRow(
                    title = stringResource(R.string.tools_inspector_title),
                    subtitle = stringResource(R.string.tools_inspector_sub),
                    iconRes = R.drawable.ic_tabler_file_analytics,
                    accentColor = AccentSky,
                    onClick = { onOpenTool(ToolRoute.INSPECTOR) }
                )
            }
        }
    }
        GlassTopScrim(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(statusBarTop + 30.dp)
        )
    }
}

@Composable
private fun TransferActionCard(
    title: String,
    subtitle: String,
    iconRes: Int,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                width = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f),
                shape = RoundedCornerShape(22.dp)
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = ImageVector.vectorResource(iconRes),
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(23.dp)
                )
            }
            Icon(
                imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier
                    .padding(top = 4.dp)
                    .size(18.dp)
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
                modifier = Modifier.padding(top = 3.dp)
            )
        }
    }
}

@Composable
private fun ToolSectionHeader(title: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .padding(start = 4.dp, end = 4.dp, top = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(13.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.primary)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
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
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(
                width = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f),
                shape = RoundedCornerShape(20.dp)
            )
            .padding(vertical = 4.dp)
    ) {
        content()
    }
}

@Composable
private fun ToolDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 72.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    )
}

@Composable
private fun ToolRow(
    title: String,
    subtitle: String,
    iconRes: Int,
    accentColor: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(accentColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = accentColor
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 17.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Icon(
            imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.size(20.dp)
        )
    }
}
