package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiMapper

/** Top badge strip for superset exercise label, PR anticipation, and swap status on planned set rows. */
@Composable
internal fun SetRowHeaderBadges(
  set: ActiveDraftSetItem,
  isSupersetGroup: Boolean,
  supersetAccent: Color,
  isPrAnticipation: Boolean,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (isSupersetGroup) {
      Text(
        text = set.exerciseCanonicalName,
        style = typography.labelSm,
        color = supersetAccent,
        modifier = Modifier.testTag("workout_set_${set.setId}_superset_label"),
      )
    }
    if (isPrAnticipation) {
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.xs),
        color = colors.legendarySoftFill,
        border = BorderStroke(1.dp, colors.legendarySoftBorder),
        modifier = Modifier.testTag("workout_set_${set.setId}_pr_badge"),
      ) {
        Text(
          text = "🏆 PR READY",
          style = typography.monoMicro,
          color = colors.legendaryHi,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
    }
    if (set.wasSwapped) {
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.xs),
        color = colors.xpSoftFill,
        border = BorderStroke(1.dp, colors.xpSoftBorder),
        modifier = Modifier.testTag("workout_set_${set.setId}_swapped_badge"),
      ) {
        Text(
          text = "SWAPPED",
          style = typography.monoMicro,
          color = colors.xpHi,
          modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
        )
      }
    }
  }
}

/** Inline `[W]`, `[D]`, `[F]` (`#C084FC` non-red), `[RP]`, `FIN` pills opening the Attributes sheet. */
@Composable
internal fun SetInlineAttributePills(
  set: ActiveDraftSetItem,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val pills = listOf(
    Triple("W", set.attributes.warmup, colors.warmup),
    Triple("D", set.attributes.dropSet, colors.dropset),
    Triple("F", set.attributes.failure, colors.failure),
  )
  Row(
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
      .testTag("workout_set_${set.setId}_attributes")
      .clickable(onClick = onClick),
  ) {
    pills.forEach { (code, active, accent) ->
      AttributeCodeChip(code = code, active = active, accent = accent)
    }
    if (set.attributes.restPause) {
      AttributeCodeChip(code = "RP", active = true, accent = colors.modifier)
    }
    if (set.attributes.finisher) {
      AttributeCodeChip(code = "FIN", active = true, accent = colors.modifier)
    }
  }
}

@Composable
private fun AttributeCodeChip(
  code: String,
  active: Boolean,
  accent: Color,
) {
  val colors = GitGoodTheme.colors
  Surface(
    shape = RoundedCornerShape(GitGoodRadii.xs),
    color = if (active) colors.softFill(accent, 0.20f) else colors.canvas.copy(alpha = 0.55f),
    border = BorderStroke(1.dp, if (active) colors.softBorder(accent, 0.55f) else colors.border),
  ) {
    Text(
      text = code,
      style = GitGoodTheme.typography.monoMicro,
      color = if (active) accent else colors.inkMuted,
      modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
    )
  }
}

/** Non-destructive 1-tap Live Adjustment suggestion chip surfaced on planned rows. */
@Composable
fun SetRowLiveAdjustmentChip(
  setId: String,
  chip: LiveAdjustmentChip,
  exercise: ActiveDraftExerciseItem,
  set: ActiveDraftSetItem,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val unit = SetEntryUiMapper.anchorUnitLabel(
    exercise.measurementProfile.anchorDimension,
    set.stationSnapshot.inputUnit,
  )
  val reactiveLabel = if (chip.suggestedReactive > 30) "∞" else chip.suggestedReactive.toString()
  Row(
    modifier = modifier
      .fillMaxWidth()
      .testTag("workout_set_${setId}_live_chip"),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    OutlinedButton(
      onClick = { onEvent(ActiveWorkoutUiEvent.ApplyLiveAdjustmentChip(setId)) },
      shape = RoundedCornerShape(GitGoodRadii.sm),
      border = BorderStroke(1.dp, colors.xpSoftBorder),
      colors = ButtonDefaults.outlinedButtonColors(
        containerColor = colors.xpSoftFill,
        contentColor = colors.xpHi,
      ),
      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
      modifier = Modifier
        .weight(1f)
        .testTag("workout_set_${setId}_live_chip_apply"),
    ) {
      Text(
        text = "✦ ${NumpadValidator.formatNumber(chip.suggestedAnchor)} $unit × $reactiveLabel · ${chip.reason}",
        style = typography.monoLabelSm,
      )
    }
    TextButton(
      onClick = { onEvent(ActiveWorkoutUiEvent.DismissLiveAdjustmentChip(setId)) },
      modifier = Modifier.testTag("workout_set_${setId}_live_chip_dismiss"),
    ) {
      Text("Dismiss", style = typography.monoMicro, color = colors.inkMuted)
    }
  }
}

/** Mandatory `⋮` accessibility fallback menu giving 1-tap parity for every set-row gesture. */
@Composable
fun SetRowOverflowMenu(
  set: ActiveDraftSetItem,
  sectionId: String,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val actions = buildList {
    add(
      OverflowMenuAction(
        id = "complete_toggle",
        label = if (set.isCompleted) "Un-Complete" else "Complete As-Planned",
      ),
    )
    add(OverflowMenuAction(id = "edit_metrics", label = "Edit Metrics"))
    add(OverflowMenuAction(id = "attributes", label = "Attributes"))
    add(OverflowMenuAction(id = "note", label = "Add/Edit Note"))
    add(
      OverflowMenuAction(
        id = "split_lr",
        label = if (set.isUnilateralSplit) "Unsplit L/R" else "Split L/R",
      ),
    )
    if (canMoveUp) add(OverflowMenuAction(id = "move_up", label = "Move Set Up"))
    if (canMoveDown) add(OverflowMenuAction(id = "move_down", label = "Move Set Down"))
    add(OverflowMenuAction(id = "swap", label = "Swap"))
    add(OverflowMenuAction(id = "delete", label = "Delete", isDestructive = true))
  }

  RowOverflowFallbackMenu(
    actions = actions,
    tagPrefix = "workout_set_${set.setId}",
    modifier = modifier,
    onActionClick = { action ->
      when (action.id) {
        "complete_toggle" -> if (set.isCompleted) {
          onEvent(ActiveWorkoutUiEvent.UncompleteSet(set.setId))
        } else {
          onEvent(ActiveWorkoutUiEvent.CompleteSetAsPlanned(set.setId))
        }
        "edit_metrics" -> onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId))
        "attributes" -> onEvent(ActiveWorkoutUiEvent.OpenAttributesPopover(set.setId))
        "note" -> onEvent(ActiveWorkoutUiEvent.OpenNoteEditor(set.setId))
        "split_lr" -> onEvent(ActiveWorkoutUiEvent.ToggleUnilateralSplit(set.setId))
        "move_up" -> onEvent(ActiveWorkoutUiEvent.MoveSetRow(sectionId, set.setId, -1))
        "move_down" -> onEvent(ActiveWorkoutUiEvent.MoveSetRow(sectionId, set.setId, 1))
        "swap" -> onEvent(ActiveWorkoutUiEvent.SwapSetClicked(set.setId))
        "delete" -> onEvent(ActiveWorkoutUiEvent.DeleteSet(set.setId))
      }
    },
  )
}
