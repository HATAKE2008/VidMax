package com.vidmax.player.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vidmax.player.R

/**
 * Floating bottom action bar for multi-selection mode with compact labeled actions:
 * Copy, Move, Rename (single selection), Playlist, Vault (optional), and Delete.
 */
@Composable
fun SelectionBottomBar(
    visible: Boolean,
    isSingleSelection: Boolean,
    onCopyClick: () -> Unit,
    onMoveClick: () -> Unit,
    onRenameClick: () -> Unit,
    onAddToPlaylistClick: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
    onHideToVaultClick: (() -> Unit)? = null,
) {
  val haptic = LocalHapticFeedback.current

  AnimatedVisibility(
      visible = visible,
      modifier = modifier,
      enter = fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)) +
          slideInVertically(
              animationSpec = spring(
                  dampingRatio = Spring.DampingRatioMediumBouncy,
                  stiffness = Spring.StiffnessMediumLow),
              initialOffsetY = { it / 2 }) +
          scaleIn(
              animationSpec = spring(
                  dampingRatio = Spring.DampingRatioMediumBouncy,
                  stiffness = Spring.StiffnessMediumLow),
              initialScale = 0.88f),
      exit = fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMedium)) +
          slideOutVertically(
              animationSpec = spring(stiffness = Spring.StiffnessMedium),
              targetOffsetY = { it / 2 }) +
          scaleOut(
              animationSpec = spring(stiffness = Spring.StiffnessMedium),
              targetScale = 0.9f),
  ) {
    Surface(
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.systemBars)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .border(
                width = 0.8.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                shape = RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        tonalElevation = 6.dp,
        shadowElevation = 12.dp) {
      Row(
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically) {
        val container = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
        val content = MaterialTheme.colorScheme.onSecondaryContainer

        SelectionActionItem(
            icon = ImageVector.vectorResource(R.drawable.ic_tabler_copy),
            label = stringResource(R.string.home_action_copy),
            containerColor = container,
            contentColor = content,
            onClick = {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onCopyClick()
            })

        SelectionActionItem(
            icon = ImageVector.vectorResource(R.drawable.ic_tabler_folder_symlink),
            label = stringResource(R.string.home_action_move),
            containerColor = container,
            contentColor = content,
            onClick = {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onMoveClick()
            })

        if (isSingleSelection) {
          SelectionActionItem(
              icon = ImageVector.vectorResource(R.drawable.ic_tabler_pencil),
              label = stringResource(R.string.home_action_rename),
              containerColor = container,
              contentColor = content,
              onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onRenameClick()
              })
        }

        SelectionActionItem(
            icon = ImageVector.vectorResource(R.drawable.ic_tabler_playlist_add),
            label = stringResource(R.string.home_action_playlist),
            containerColor = container,
            contentColor = content,
            onClick = {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onAddToPlaylistClick()
            })

        if (onHideToVaultClick != null) {
          SelectionActionItem(
              icon = ImageVector.vectorResource(R.drawable.ic_tabler_shield_lock),
              label = stringResource(R.string.home_action_vault),
              containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onHideToVaultClick()
              })
        }

        SelectionActionItem(
            icon = ImageVector.vectorResource(R.drawable.ic_tabler_trash),
            label = stringResource(R.string.home_action_delete),
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
            onClick = {
              haptic.performHapticFeedback(HapticFeedbackType.LongPress)
              onDeleteClick()
            })
      }
    }
  }
}

@Composable
private fun SelectionActionItem(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    onClick: () -> Unit
) {
  Column(
      modifier = Modifier
          .widthIn(min = 50.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(containerColor)
          .clickable(role = Role.Button, onClick = onClick)
          .padding(horizontal = 8.dp, vertical = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Icon(
        imageVector = icon,
        contentDescription = label,
        tint = contentColor,
        modifier = Modifier.size(19.dp))
    Text(
        text = label,
        color = contentColor,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis)
  }
}
