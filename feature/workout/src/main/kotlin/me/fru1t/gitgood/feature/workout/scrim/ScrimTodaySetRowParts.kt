package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.SetPrBadge
import me.fru1t.gitgood.core.ui.components.SetStatusTagPill
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun ScrimSetRowMetaStrip(
  setUi: ScrimTodaySetUi,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isCompleted = setUi.isCompleted

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier.weight(1f),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "#${setUi.displayNumber}",
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
        color = if (isCompleted) colors.inkSecondary else colors.inkPrimary,
      )
      Text(
        text = "· ${setUi.effectiveLoadLabel}",
        style = typography.monoLabelSm,
        color = colors.inkMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (setUi.isPrFlagged) {
        SetPrBadge(
          label = "PR",
          icon = if (isCompleted) GitGoodIconType.TROPHY else GitGoodIconType.SPARKLE,
        )
      }
      if (setUi.wasSwapped) {
        SetStatusTagPill(label = "SWAPPED", accent = colors.xpHi)
      }
    }

    Row(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Surface(
          onClick = { onEvent(ExerciseScrimUiEvent.OpenNoteEditor(setUi.setId)) },
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = if (setUi.note != null) colors.xpSoftFill else colors.interactive.copy(alpha = 0.7f),
          border = BorderStroke(1.dp, if (setUi.note != null) colors.xpSoftBorder else colors.border),
          modifier = Modifier
            .heightIn(min = 26.dp)
            .testTag("scrim_set_${setUi.setId}_note"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val noteTint = if (setUi.note != null) colors.xpHi else colors.inkSecondary
            GitGoodIcon(
              icon = GitGoodIconType.NOTE,
              contentDescription = if (setUi.note != null) "Edit note" else "Add note",
              tint = noteTint,
              size = 13.dp,
            )
            if (setUi.note != null) {
              Text(
                text = "Note",
                style = typography.monoLabelSm,
                color = noteTint,
              )
            }
          }
        }
        Surface(
          onClick = { onEvent(ExerciseScrimUiEvent.DeleteSet(setUi.setId)) },
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = colors.interactive.copy(alpha = 0.7f),
          border = BorderStroke(1.dp, colors.border),
          modifier = Modifier
            .size(26.dp)
            .testTag("scrim_set_${setUi.setId}_delete"),
        ) {
          Box(contentAlignment = Alignment.Center) {
            GitGoodIcon(
              icon = GitGoodIconType.CLOSE,
              contentDescription = "Delete set",
              tint = colors.inkMuted,
              size = 13.dp,
            )
          }
        }
      }
    }
  }
}

internal fun buildScrimSetRowTalkBackActions(
  setUi: ScrimTodaySetUi,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
): List<CustomAccessibilityAction> = listOf(
  CustomAccessibilityAction("Edit set metrics") {
    onEvent(
      ExerciseScrimUiEvent.OpenMetricEditor(
        setId = setUi.setId,
        focusAnchor = true,
        isCustomAchievedCompletion = false,
      ),
    )
    true
  },
  CustomAccessibilityAction("Edit attributes") {
    onEvent(ExerciseScrimUiEvent.OpenAttributesPopover(setUi.setId))
    true
  },
  CustomAccessibilityAction("Edit note") {
    onEvent(ExerciseScrimUiEvent.OpenNoteEditor(setUi.setId))
    true
  },
  CustomAccessibilityAction("Toggle L/R split") {
    onEvent(ExerciseScrimUiEvent.ToggleUnilateralSplit(setUi.setId))
    true
  },
  CustomAccessibilityAction(if (setUi.isCompleted) "Un-complete set" else "Complete set") {
    if (setUi.isCompleted) {
      onEvent(ExerciseScrimUiEvent.UncompleteSet(setUi.setId))
    } else {
      onEvent(ExerciseScrimUiEvent.CompleteSetAsPlanned(setUi.setId))
    }
    true
  },
  CustomAccessibilityAction("Delete set") {
    onEvent(ExerciseScrimUiEvent.DeleteSet(setUi.setId))
    true
  },
)
