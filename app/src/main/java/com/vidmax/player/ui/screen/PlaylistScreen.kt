package com.vidmax.player.ui.screen

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidmax.player.R
import com.vidmax.player.data.model.AudioItem
import com.vidmax.player.ui.theme.JoyrideMotion
import com.vidmax.player.viewmodel.LibraryViewModel

@Composable
fun PlaylistScreen(
    viewModel: LibraryViewModel,
    onBack: () -> Unit,
    onAudioClick: (List<AudioItem>, Int) -> Unit
) {
  val title by viewModel.openedPlaylistTitle.collectAsState()
  val audioList by viewModel.openedPlaylistAudio.collectAsState()

  // 🔥 ম্যাজিক: প্লেলিস্টেও কারেন্ট প্লেয়িং গানের হাইলাইট
  val currentlyPlayingPath by viewModel.recentlyPlayedPath.collectAsState()
  val isAudioPlaying by viewModel.isAudioPlaying.collectAsState()

  Column(
      modifier =
          Modifier.fillMaxSize()
              .background(MaterialTheme.colorScheme.background)
              .statusBarsPadding()
              .padding(horizontal = 16.dp)) {
        Spacer(modifier = Modifier.height(12.dp))

        // Top Bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically) {
              IconButton(onClick = onBack) {
                Icon(
                    imageVector = ImageVector.vectorResource(R.drawable.ic_tabler_arrow_left),
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground)
              }
              Spacer(modifier = Modifier.width(8.dp))
              Column {
                Text(
                    text = title,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold)
                Text(
                    text = pluralStringResource(R.plurals.pl_songs_count, audioList.size, audioList.size),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp)
              }
            }

        if (audioList.isEmpty()) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.pl_empty, title),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 16.sp)
          }
        } else {
          LazyColumn(
              verticalArrangement = Arrangement.spacedBy(8.dp),
              contentPadding = PaddingValues(bottom = 180.dp)) {
                itemsIndexed(items = audioList, key = { _, item -> item.id }) { index, audio ->
                  val isPlayingNow = currentlyPlayingPath == audio.path

                  Box(
                      modifier = Modifier.animateItem(
                          fadeInSpec = tween(200, easing = JoyrideMotion.GlideEasing),
                          placementSpec = JoyrideMotion.ItemPlacementSpring
                      )
                  ) {
                    AudioCard(
                        audio = audio,
                        duration = viewModel.formatDuration(audio.duration),
                        isPlayingNow = isPlayingNow,
                        isAudioPlayingState = isAudioPlaying,
                        onClick = { onAudioClick(audioList, index) })
                  }
                }
              }
        }
      }
}
