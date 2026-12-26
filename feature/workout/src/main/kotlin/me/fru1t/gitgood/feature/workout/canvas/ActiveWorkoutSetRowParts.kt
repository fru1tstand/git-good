package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.components.SetAttributePills
import me.fru1t.gitgood.core.ui.components.SetStatusTagPill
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
        style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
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
          text = "✨ GET READY — PR!",
          style = typography.monoMicro.copy(fontWeight = FontWeight.ExtraBold),
          color = colors.legendaryHi,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
      }
    }
    if (set.wasSwapped) {
      SetStatusTagPill(
        label = "SWAPPED",
        accent = colors.xpHi,
        modifier = Modifier.testTag("workout_set_${set.setId}_swapped_badge"),
      )
    }
  }
}

/** Inline `[W]`, `[D]`, `[F]` (`#C084FC` non-red), `[RP]`, `FIN` pills opening the Attributes sheet. */
@Composable
internal fun SetInlineAttributePills(
  set: ActiveDraftSetItem,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
) {
  SetAttributePills(
    attributes = set.attributes,
    compact = compact,
    showInactiveWdf = true,
    onClick = onClick,
    modifier = modifier.testTag("workout_set_${set.setId}_attributes"),
  )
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
        text = "↗ Try ${NumpadValidator.formatNumber(chip.suggestedAnchor)} $unit × $reactiveLabel · ${chip.reason}",
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
      )
    }
    TextButton(
      onClick = { onEvent(ActiveWorkoutUiEvent.DismissLiveAdjustmentChip(setId)) },
      modifier = Modifier.testTag("workout_set_${setId}_live_chip_dismiss"),
    ) {
      Text("✕", style = typography.monoLabelSm, color = colors.inkMuted)
    }
  }
}

/** TalkBack accessibility custom actions replacing removed `⋮` menu per ADR-016. */
internal fun buildSetRowTalkBackActions(
  sectionId: String,
  set: ActiveDraftSetItem,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
): List<CustomAccessibilityAction> = buildList {
  add(
    CustomAccessibilityAction("Complete set as planned") {
      onEvent(ActiveWorkoutUiEvent.CompleteSetAsPlanned(set.setId))
      true
    },
  )
  add(
    CustomAccessibilityAction("Edit metrics") {
      onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor(set.setId, focusAnchor = true))
      true
    },
  )
  add(
    CustomAccessibilityAction("Attributes") {
      onEvent(ActiveWorkoutUiEvent.OpenAttributesPopover(set.setId))
      true
    },
  )
  add(
    CustomAccessibilityAction(if (set.isUnilateralSplit) "Unsplit L/R" else "Split L/R") {
      onEvent(ActiveWorkoutUiEvent.ToggleUnilateralSplit(set.setId))
      true
    },
  )
  if (canMoveUp) {
    add(
      CustomAccessibilityAction("Move set up") {
        onEvent(ActiveWorkoutUiEvent.MoveSetRow(sectionId, set.setId, -1))
        true
      },
    )
  }
  if (canMoveDown) {
    add(
      CustomAccessibilityAction("Move set down") {
        onEvent(ActiveWorkoutUiEvent.MoveSetRow(sectionId, set.setId, 1))
        true
      },
    )
  }
  add(
    CustomAccessibilityAction("Delete set") {
      onEvent(ActiveWorkoutUiEvent.DeleteSet(set.setId))
      true
    },
  )
}
