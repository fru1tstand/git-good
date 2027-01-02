package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.ui.components.RirDisplayFormatters
import me.fru1t.gitgood.core.ui.components.SetAchievedBadge
import me.fru1t.gitgood.core.ui.components.SetAttributePills
import me.fru1t.gitgood.core.ui.components.SetStatusTagPill
import me.fru1t.gitgood.core.ui.components.WorkoutSectionHeaderRow
import me.fru1t.gitgood.core.ui.components.WorkoutSetMetricPair
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Read-only Obsidian Forge exercise block and set rows matching `ActiveWorkout`. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CommitExerciseReadBlock(
  exercise: CommitExerciseDisplayUi,
  isSupersetGroup: Boolean,
) {
  val colors = GitGoodTheme.colors

  val headerSubtitle = listOfNotNull(
    exercise.stationPresetName?.takeIf { it.isNotBlank() },
    if (isSupersetGroup) "Superset" else null,
  ).joinToString(" · ").takeIf { it.isNotEmpty() }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("commit_exercise_${exercise.commitExerciseId}"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    WorkoutSectionHeaderRow(
      title = exercise.displayName,
      subtitle = headerSubtitle,
      restSeconds = exercise.restSecondsUsed,
      isSupersetGroup = isSupersetGroup,
      supersetAccent = colors.supersetColor(0),
    )

    if (exercise.rirFeedback != null || exercise.isCutShort || exercise.wasSwapped) {
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        exercise.rirFeedback?.let { rir ->
          SetStatusTagPill(label = RirDisplayFormatters.fullLabel(rir), accent = colors.xpHi)
        }
        if (exercise.wasSwapped) SetStatusTagPill(label = "SWAPPED", accent = colors.xpHi)
        if (exercise.isCutShort) SetStatusTagPill(label = "CUT SHORT", accent = colors.legendaryHi)
      }
    }

    exercise.sets.forEach { set ->
      CommitSetReadRow(
        set = set,
        isSupersetGroup = isSupersetGroup,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommitSetReadRow(
  set: CommitSetDisplayUi,
  isSupersetGroup: Boolean,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val supersetAccent = colors.supersetColor(0)
  val attributes = resolveSetAttributes(set)

  Surface(
    shape = RoundedCornerShape(GitGoodRadii.md),
    color = if (isSupersetGroup) colors.softFill(supersetAccent, alpha = 0.06f) else colors.completed,
    contentColor = colors.inkPrimary,
    border = BorderStroke(1.dp, colors.border),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("commit_set_${set.setId}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(IntrinsicSize.Min),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (isSupersetGroup) {
        Box(
          modifier = Modifier
            .width(3.dp)
            .fillMaxHeight()
            .background(supersetAccent),
        )
      }
      Column(
        modifier = Modifier
          .weight(1f)
          .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        val showE1rmPr = PrType.ESTIMATED_MAX in set.prTypes &&
          PrType.ANCHOR_AT_REACTIVE !in set.prTypes &&
          PrType.REACTIVE_AT_ANCHOR !in set.prTypes
        if (showE1rmPr) {
          SetStatusTagPill(
            label = "e1RM PR",
            accent = colors.legendaryHi,
            modifier = Modifier.testTag("commit_set_${set.setId}_e1rm_pr_badge"),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          WorkoutSetMetricPair(
            anchorValue = set.anchorValueLabel,
            anchorUnit = set.anchorUnitLabel,
            reactiveValue = set.reactiveValueLabel,
            reactiveUnit = set.reactiveUnitLabel,
            isAnchorPr = PrType.ANCHOR_AT_REACTIVE in set.prTypes,
            isReactivePr = PrType.REACTIVE_AT_ANCHOR in set.prTypes,
            isUnilateralSplit = set.isUnilateralSplit,
            anchorPrModifier = Modifier.testTag("commit_set_${set.setId}_anchor_pr"),
            reactivePrModifier = Modifier.testTag("commit_set_${set.setId}_reactive_pr"),
            modifier = Modifier.weight(1f),
          )
          SetAttributePills(
            attributes = attributes,
            compact = true,
            showInactiveWdf = false,
          )
          SetAchievedBadge(
            label = set.achievedBoxLabel,
            isPr = set.prTypes.isNotEmpty(),
          )
        }

        if (set.showEffectiveLoadHint && !set.effectiveLoadHint.isNullOrBlank()) {
          Text(
            text = set.effectiveLoadHint,
            style = typography.monoMicro,
            color = colors.inkMuted,
          )
        }
      }
    }
  }
}

private fun resolveSetAttributes(set: CommitSetDisplayUi): SetAttributes {
  val attr = set.attributes
  if (attr.warmup || attr.dropSet || attr.failure || attr.finisher || attr.restPause) return attr
  if (set.attributeTags.isEmpty()) return attr
  return SetAttributes(
    warmup = "W" in set.attributeTags,
    dropSet = "D" in set.attributeTags,
    failure = "F" in set.attributeTags,
    finisher = "FIN" in set.attributeTags,
    restPause = "RP" in set.attributeTags,
  )
}
