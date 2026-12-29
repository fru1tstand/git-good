package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.SWIPE_DELETE_REVEAL_WIDTH
import me.fru1t.gitgood.core.ui.components.SwipeRevealDeleteBox
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

internal val SET_ROW_DELETE_REVEAL_WIDTH = SWIPE_DELETE_REVEAL_WIDTH

/**
 * Unclipped horizontal swipe-left reveal container for planned set rows.
 * Delegates swipe physics and delete-rail behavior to [SwipeRevealDeleteBox].
 */
@Composable
internal fun SetRowSwipeRevealBox(
  setId: String,
  enabled: Boolean,
  isRevealed: Boolean,
  onRevealChanged: (Boolean) -> Unit,
  onDeleteClick: () -> Unit,
  shape: RoundedCornerShape,
  modifier: Modifier = Modifier,
  tagPrefix: String = "workout_set",
  content: @Composable () -> Unit,
) {
  SwipeRevealDeleteBox(
    itemKey = setId,
    enabled = enabled,
    isRevealed = isRevealed,
    onRevealChanged = onRevealChanged,
    onDeleteClick = onDeleteClick,
    shape = shape,
    deleteButtonTestTag = "${tagPrefix}_${setId}_delete_button",
    dismissScrimTestTag = "${tagPrefix}_${setId}_swipe_dismiss_scrim",
    modifier = modifier,
    content = content,
  )
}

/** Attached sub-drawer unfolding directly beneath an edited planned set card to propagate targets. */
@Composable
internal fun SetRowTargetPropagationDrawer(
  setId: String,
  prompt: TargetPropagationPromptUi?,
  visible: Boolean,
  onApply: () -> Unit,
  onClose: () -> Unit,
  tagPrefix: String = "workout_set",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var displayedPrompt by remember(setId) { mutableStateOf(prompt) }
  if (prompt != null) {
    displayedPrompt = prompt
  }

  AnimatedVisibility(
    visible = visible && prompt != null,
    enter = expandVertically(tween(220)) + fadeIn(tween(180)),
    exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
  ) {
    val activePrompt = displayedPrompt ?: return@AnimatedVisibility
    Surface(
      shape = RoundedCornerShape(bottomStart = GitGoodRadii.md, bottomEnd = GitGoodRadii.md),
      color = colors.elevated,
      border = BorderStroke(1.dp, colors.xpSoftBorder),
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 4.dp)
        .testTag("${tagPrefix}_${setId}_propagate_drawer"),
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          text = activePrompt.summaryLabel,
          style = typography.labelSm.copy(fontWeight = FontWeight.SemiBold),
          color = colors.inkPrimary,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedButton(
            onClick = onApply,
            shape = RoundedCornerShape(GitGoodRadii.sm),
            border = BorderStroke(1.dp, colors.xpSoftBorder),
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = colors.xpSoftFill,
              contentColor = colors.xpHi,
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier
              .weight(1f)
              .heightIn(min = 38.dp)
              .testTag("${tagPrefix}_${setId}_propagate_apply"),
          ) {
            Text(
              text = "Apply to remaining sets",
              style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
            )
          }
          TextButton(
            onClick = onClose,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier
              .heightIn(min = 38.dp)
              .testTag("${tagPrefix}_${setId}_propagate_close"),
          ) {
            Text(
              text = "Close",
              style = typography.monoLabelSm,
              color = colors.inkSecondary,
            )
          }
        }
      }
    }
  }
}
