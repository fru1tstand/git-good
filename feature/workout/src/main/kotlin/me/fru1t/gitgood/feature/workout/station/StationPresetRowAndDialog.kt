package me.fru1t.gitgood.feature.workout.station

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.OverflowMenuTone
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun StationPresetRowCard(
  preset: StationPresetRowUi,
  isManageMode: Boolean,
  onEvent: (StationPresetUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val highlighted = !isManageMode && preset.isSelected
  val container = when {
    highlighted -> colors.xpSoftFill
    preset.isHidden -> colors.completed
    else -> colors.elevated
  }
  val border = if (highlighted) colors.xp else colors.border

  Surface(
    onClick = {
      if (isManageMode) {
        onEvent(StationPresetUiEvent.EditPresetClicked(preset.id))
      } else {
        onEvent(StationPresetUiEvent.SelectPresetClicked(preset.id))
      }
    },
    shape = RoundedCornerShape(GitGoodRadii.md),
    color = container,
    border = BorderStroke(1.dp, border),
    modifier = Modifier.fillMaxWidth().testTag("station_preset_row_${preset.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = preset.name,
            style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
            color = if (preset.isHidden) colors.inkMuted else colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (highlighted) {
            GitGoodIcon(
              icon = GitGoodIconType.CHECK,
              contentDescription = "Selected",
              tint = colors.xpHi,
              size = 15.dp,
            )
          }
          if (preset.isHidden) {
            Text(
              text = "Hidden",
              style = typography.monoMicro,
              color = colors.inkMuted,
            )
          }
        }
        StationHardwareBadgesRow(badges = preset.badges, presetId = preset.id)
      }

      if (isManageMode) {
        val actions = buildList {
          add(OverflowMenuAction("edit", "Edit"))
          if (preset.isHidden) {
            add(OverflowMenuAction("unhide", "Unhide", tone = OverflowMenuTone.POSITIVE))
          } else {
            add(OverflowMenuAction("hide", "Hide"))
          }
          add(OverflowMenuAction("delete", "Delete", tone = OverflowMenuTone.DESTRUCTIVE))
        }
        RowOverflowFallbackMenu(
          actions = actions,
          onActionClick = { action ->
            when (action.id) {
              "edit" -> onEvent(StationPresetUiEvent.EditPresetClicked(preset.id))
              "unhide" -> onEvent(StationPresetUiEvent.UnhidePresetClicked(preset.id))
              "hide" -> onEvent(StationPresetUiEvent.RequestHidePresetClicked(preset.id))
              "delete" -> onEvent(StationPresetUiEvent.RequestDeletePresetClicked(preset.id))
            }
          },
          tagPrefix = "station_preset_${preset.id}",
          compact = true,
        )
      }
    }
  }
}

@Composable
internal fun StationUsageConfirmDialog(
  dialog: StationUsageConfirmDialogUi,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = colors.elevated,
    titleContentColor = colors.inkPrimary,
    textContentColor = colors.inkSecondary,
    modifier = Modifier.testTag("station_usage_confirm_dialog"),
    title = {
      Text(
        text = if (dialog.isDeleteAction) "Delete \"${dialog.presetName}\"?" else "Hide \"${dialog.presetName}\"?",
        style = typography.titleMd,
      )
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val summary = when {
          !dialog.isDeleteAction && dialog.loggedSetCount > 0 ->
            "Used by ${dialog.loggedSetCount} logged set(s) — cannot delete. Hiding preserves workout history and removes this station from pickers."
          !dialog.isDeleteAction ->
            "Hiding removes this station from pickers. You can restore it anytime under Manage → Show Hidden."
          else ->
            "This station has 0 logged sets and will be permanently deleted."
        }
        Text(text = summary, style = typography.bodyMd, color = colors.inkPrimary)
        if (dialog.affectedExerciseNames.isNotEmpty()) {
          val preview = dialog.affectedExerciseNames.take(4).joinToString(", ")
          val extra = if (dialog.affectedExerciseNames.size > 4) " +${dialog.affectedExerciseNames.size - 4} more" else ""
          Text(
            text = "Exercises (${dialog.affectedExerciseNames.size}): $preview$extra",
            style = typography.labelSm,
            color = colors.inkSecondary,
          )
        }
        if (dialog.affectedTemplateNames.isNotEmpty()) {
          val preview = dialog.affectedTemplateNames.take(4).joinToString(", ")
          val extra = if (dialog.affectedTemplateNames.size > 4) " +${dialog.affectedTemplateNames.size - 4} more" else ""
          Text(
            text = "Workouts (${dialog.affectedTemplateNames.size}): $preview$extra",
            style = typography.labelSm,
            color = colors.inkSecondary,
          )
        }
        if (dialog.affectedExerciseNames.isNotEmpty() || dialog.affectedTemplateNames.isNotEmpty()) {
          Text(
            text = "Affected items will clear their default station and prompt to pick a replacement.",
            style = typography.labelSm,
            color = colors.legendaryHi,
          )
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onConfirm,
        modifier = Modifier.testTag("station_usage_confirm_button"),
      ) {
        Text(
          text = if (dialog.isDeleteAction) "Delete Station" else "Hide Station",
          style = typography.labelSm,
          color = if (dialog.isDeleteAction) colors.destructive else colors.legendaryHi,
        )
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("station_usage_cancel_button"),
      ) {
        Text("Cancel", style = typography.labelSm, color = colors.inkSecondary)
      }
    },
  )
}
