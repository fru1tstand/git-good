package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.ui.NumpadValidator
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
  compact: Boolean = false,
) {
  val colors = GitGoodTheme.colors
  val pills = listOf(
    Triple("W", set.attributes.warmup, colors.warmup),
    Triple("D", set.attributes.dropSet, colors.dropset),
    Triple("F", set.attributes.failure, colors.failure),
  )
  Row(
    horizontalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
      .testTag("workout_set_${set.setId}_attributes")
      .clickable(onClick = onClick),
  ) {
    pills.forEach { (code, active, accent) ->
      AttributeCodeChip(code = code, active = active, accent = accent, compact = compact)
    }
    if (set.attributes.restPause) {
      AttributeCodeChip(code = "RP", active = true, accent = colors.modifier, compact = compact)
    }
    if (set.attributes.finisher) {
      AttributeCodeChip(code = "FIN", active = true, accent = colors.modifier, compact = compact)
    }
  }
}

@Composable
private fun AttributeCodeChip(
  code: String,
  active: Boolean,
  accent: Color,
  compact: Boolean,
) {
  val colors = GitGoodTheme.colors
  val minDim = if (compact) 20.dp else 24.dp
  Surface(
    shape = RoundedCornerShape(6.dp),
    color = if (active) colors.softFill(accent, 0.20f) else colors.canvas.copy(alpha = 0.55f),
    border = BorderStroke(1.dp, if (active) colors.softBorder(accent, 0.55f) else colors.border),
    modifier = Modifier.defaultMinSize(minWidth = minDim, minHeight = minDim),
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier = Modifier.padding(horizontal = if (code.length > 1) 4.dp else 0.dp),
    ) {
      Text(
        text = code,
        style = GitGoodTheme.typography.monoLabelSm.copy(
          fontSize = if (compact) 9.5.sp else 11.sp,
          fontWeight = FontWeight.ExtraBold,
        ),
        color = if (active) accent else colors.inkMuted,
      )
    }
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

/** Swipe-left-to-delete reveal rail behind planned set rows. */
@Composable
internal fun SetRowDeleteBackground(shape: RoundedCornerShape) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .fillMaxHeight()
      .clip(shape)
      .background(colors.destructiveSoftFill)
      .padding(horizontal = 14.dp),
    contentAlignment = Alignment.CenterEnd,
  ) {
    Surface(
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = colors.destructive,
      contentColor = colors.inkPrimary,
    ) {
      Text(
        text = "🗑 Delete",
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      )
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
