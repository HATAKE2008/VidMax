package com.vidmax.player.ui.screen

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidmax.player.R
import com.vidmax.player.data.model.VideoItem
import com.vidmax.player.ui.components.DialogCancelButton
import com.vidmax.player.ui.components.DialogConfirmButton
import com.vidmax.player.ui.components.DialogHeaderBadge
import com.vidmax.player.ui.selection.VideoSelection
import com.vidmax.player.viewmodel.LibraryViewModel

/**
 * Recent Play tab content for the Videos home screen. Rows reuse [PremiumVideoListCard]
 * so thumbnails, watched progress, favorite indicators and quick menus match Videos.
 */
@Composable
fun VideoRecentContent(
  viewModel: LibraryViewModel,
  selection: VideoSelection,
  onSelectionChange: (VideoSelection) -> Unit,
  onPlayVideos: (List<VideoItem>, Int) -> Unit,
  onMoreClick: ((VideoItem) -> Unit)? = null,
  favoritePaths: Set<String> = emptySet(),
  resumeTick: Int = 0,
) {
  val context = LocalContext.current
  val prefs = remember { context.getSharedPreferences("vidmax_settings", Context.MODE_PRIVATE) }
  val recentVideos by viewModel.recentVideos.collectAsState()
  var showClearConfirm by remember { mutableStateOf(false) }

  if (showClearConfirm) {
    AlertDialog(
        onDismissRequest = { showClearConfirm = false },
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
          DialogHeaderBadge(
              icon = ImageVector.vectorResource(R.drawable.ic_tabler_trash),
              containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f),
              contentColor = MaterialTheme.colorScheme.error)
        },
        title = { Text(stringResource(R.string.recent_clear_title), fontWeight = FontWeight.Bold, fontSize = 20.sp) },
        text = { Text(stringResource(R.string.recent_clear_message)) },
        confirmButton = {
          DialogConfirmButton(
              label = stringResource(R.string.recent_clear_confirm),
              danger = true,
              onClick = {
                viewModel.clearRecentHistory()
                showClearConfirm = false
              })
        },
        dismissButton = {
          DialogCancelButton(label = stringResource(R.string.recent_cancel), onClick = { showClearConfirm = false })
        })
  }

  if (recentVideos.isEmpty()) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
          Icon(
              imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_history),
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(64.dp))
          Spacer(modifier = Modifier.height(16.dp))
          Text(
              text = stringResource(R.string.recent_empty_title),
              color = MaterialTheme.colorScheme.onBackground,
              fontSize = 16.sp,
              fontWeight = FontWeight.SemiBold)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
              text = stringResource(R.string.recent_empty_hint),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 13.sp)
        }
  } else {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter) {
      Column(modifier = Modifier.fillMaxHeight().fillMaxWidth().widthIn(max = 1100.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
          Text(
              text = stringResource(R.string.recent_header_count, recentVideos.size),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              fontSize = 13.sp,
              fontWeight = FontWeight.SemiBold)
          Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                    .clickable(role = Role.Button) { onPlayVideos(recentVideos, 0) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              Icon(
                  imageVector = Icons.Rounded.PlayArrow,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onPrimaryContainer,
                  modifier = Modifier.size(16.dp))
              Text(
                  text = stringResource(R.string.recent_play_all),
                  color = MaterialTheme.colorScheme.onPrimaryContainer,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold)
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))
                    .clickable(role = Role.Button) { showClearConfirm = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              Icon(
                  painter = painterResource(id = R.drawable.ic_tabler_trash),
                  contentDescription = stringResource(R.string.recent_clear_btn),
                  tint = MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(14.dp))
              Text(
                  text = stringResource(R.string.recent_clear_btn),
                  color = MaterialTheme.colorScheme.error,
                  fontSize = 12.sp,
                  fontWeight = FontWeight.SemiBold)
            }
          }
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(bottom = 130.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
          itemsIndexed(items = recentVideos, key = { _, video -> video.path }) { index, video ->
            val progress = remember(video.path, video.duration, resumeTick) {
              val watched = prefs.getLong("resume_pos_${video.path}", 0L)
              if (video.duration > 0L) (watched.toFloat() / video.duration.toFloat()).coerceIn(0f, 1f) else 0f
            }
            PremiumVideoListCard(
                video = video,
                duration = viewModel.formatDuration(video.duration),
                size = viewModel.formatSize(video.size),
                resolution = viewModel.getResolutionLabel(video.width, video.height),
                isSelected = selection.isSelected(video.path),
                isFavorite = favoritePaths.contains(video.path),
                watchedProgress = progress,
                onMoreClick = onMoreClick?.let { cb -> { cb(video) } },
                onClick = {
                  if (selection.isInSelectionMode) onSelectionChange(selection.toggle(video.path))
                  else onPlayVideos(recentVideos, index)
                },
                onLongClick = { onSelectionChange(selection.toggle(video.path)) })
          }
        }
      }
    }
  }
}
