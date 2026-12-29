package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.SetAttributePills
import me.fru1t.gitgood.core.ui.components.SetStatusTagPill
import me.fru1t.gitgood.core.ui.shortLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Top badge strip for superset exercise label, PR anticipation, cardio zone, L/R, and swap status. */
@Composable
internal fun SetRowHeaderBadges(
  set: ActiveDraftSetItem,
  isSupersetGroup: Boolean,
  supersetAccent: Color,
  isPrAnticipation: Boolean,
  exercise: ActiveDraftExerciseItem? = null,
  tagPrefix: String = "workout_set",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val effectiveZone = set.targetZone ?: exercise?.targetZone
  Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (isSupersetGroup) {
      Text(
        text = set.exerciseCanonicalName,
        style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
        color = supersetAccent,
        modifier = Modifier.testTag("${tagPrefix}_${set.setId}_superset_label"),
      )
    }
    if (isPrAnticipation) {
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.xs),
        color = colors.legendarySoftFill,
        border = BorderStroke(1.dp, colors.legendarySoftBorder),
        modifier = Modifier.testTag("${tagPrefix}_${set.setId}_pr_badge"),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(3.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GitGoodIcon(
            icon = GitGoodIconType.SPARKLE,
            contentDescription = null,
            tint = colors.legendaryHi,
            size = 11.dp,
          )
          Text(
            text = "GET READY — PR!",
            style = typography.monoMicro.copy(fontWeight = FontWeight.ExtraBold),
            color = colors.legendaryHi,
          )
        }
      }
    }
    if (effectiveZone != null) {
      SetStatusTagPill(
        label = effectiveZone.shortLabel(),
        accent = colors.cardio,
        modifier = Modifier
          .semantics(mergeDescendants = true) {}
          .testTag("${tagPrefix}_${set.setId}_zone_badge"),
      )
    }
    if (exercise?.defaultLoadMode == LoadMode.INDEPENDENT_PER_SIDE && !set.isUnilateralSplit) {
      SetStatusTagPill(
        label = "L/R",
        accent = colors.xpHi,
        modifier = Modifier
          .semantics(mergeDescendants = true) {}
          .testTag("${tagPrefix}_${set.setId}_lr_badge"),
      )
    }
    if (set.wasSwapped) {
      SetStatusTagPill(
        label = "SWAPPED",
        accent = colors.xpHi,
        modifier = Modifier.testTag("${tagPrefix}_${set.setId}_swapped_badge"),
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
  tagPrefix: String = "workout_set",
) {
  SetAttributePills(
    attributes = set.attributes,
    compact = compact,
    showInactiveWdf = true,
    onClick = onClick,
    modifier = modifier.testTag("${tagPrefix}_${set.setId}_attributes"),
  )
}

/** Non-destructive 1-tap Live Adjustment suggestion chip surfaced on planned rows. */
@Composable
fun SetRowLiveAdjustmentChip(
  setId: String,
  chip: LiveAdjustmentChip,
  exercise: ActiveDraftExerciseItem,
  set: ActiveDraftSetItem,
  onApply: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  tagPrefix: String = "workout_set",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val anchorLabel = if (exercise.bodyweightFraction > 0.0 &&
    exercise.measurementProfile.anchorDimension == AnchorDimension.WEIGHT
  ) {
    UnitFormatters.formatBodyweightAnchorFull(
      rawAnchor = chip.suggestedAnchor,
      bodyweightFraction = exercise.bodyweightFraction,
      inputUnit = set.stationSnapshot.inputUnit,
    )
  } else {
    null
  } ?: UnitFormatters.formatAnchorValue(
    rawAnchor = chip.suggestedAnchor,
    profile = exercise.measurementProfile,
    inputUnit = set.stationSnapshot.inputUnit,
    unitSystem = unitSystem,
  )
  val reactiveLabel = when {
    ReactiveScaling.isReactiveInfinity(chip.suggestedReactive, exercise.measurementProfile) -> "∞"
    exercise.measurementProfile.reactiveDimension == ReactiveDimension.DURATION ->
      UnitFormatters.formatDurationMmSs(chip.suggestedReactive)
    else -> chip.suggestedReactive.toString()
  }
  Row(
    modifier = modifier
      .fillMaxWidth()
      .testTag("${tagPrefix}_${setId}_live_chip"),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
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
      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
      modifier = Modifier
        .weight(1f)
        .testTag("${tagPrefix}_${setId}_live_chip_apply"),
    ) {
      Text(
        text = "↗ Try $anchorLabel × $reactiveLabel · ${chip.reason}",
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
      )
    }
    TextButton(
      onClick = onDismiss,
      modifier = Modifier.testTag("${tagPrefix}_${setId}_live_chip_dismiss"),
    ) {
      GitGoodIcon(
        icon = GitGoodIconType.CLOSE,
        contentDescription = "Dismiss",
        tint = colors.inkMuted,
        size = 14.dp,
      )
    }
  }
}

/** Tilted top-right `CURRENT` ribbon highlighting the active planned set row. */
@Composable
internal fun CurrentSetRibbon(modifier: Modifier = Modifier) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Surface(
    shape = RoundedCornerShape(GitGoodRadii.xs),
    color = colors.xp,
    border = BorderStroke(1.dp, Color(0xCCBAE6FD)),
    shadowElevation = 6.dp,
    modifier = modifier
      .offset(x = 6.dp, y = (-8).dp)
      .zIndex(20f)
      .graphicsLayer { rotationZ = 5f },
  ) {
    Text(
      text = "CURRENT",
      style = typography.monoMicro.copy(fontWeight = FontWeight.ExtraBold),
      color = colors.inkInverse,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.5.dp),
    )
  }
}
