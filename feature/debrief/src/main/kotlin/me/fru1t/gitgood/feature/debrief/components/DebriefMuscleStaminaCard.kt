package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.debrief.SubRegionShiftItem
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import me.fru1t.gitgood.feature.debrief.contract.MuscleLoadPercentUi
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/**
 * Phase B `Muscle Stamina Used` card (`ObsidianCard`):
 * - Per-muscle session load vs expected baseline with pre-workout ghost bar
 * - Indented sub-region shift bars grouped under parent major muscles
 * - Non-punitive `roughDay` colors (never error red) when below baseline
 */
@Composable
internal fun DebriefMuscleStaminaCard(
  content: DebriefContent,
  onEvent: (DebriefUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val hasLoads = content.muscleLoadPercents.isNotEmpty() || content.systemicRatioLabel != null
  val hasMuscleDiffs = content.workoutDiff?.muscleDiffs.orEmpty().isNotEmpty()
  val shift = content.subRegionShift
  if (!hasLoads && !hasMuscleDiffs && shift == null) return

  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val subRegionsByParent = shift?.items.orEmpty().groupBy { it.subRegion.parentGroup }
  val renderedSubRegions = mutableSetOf<MajorMuscleGroup>()

  ObsidianCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("debrief_muscle_stamina_card"),
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("debrief_muscle_loads_section"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Muscle Stamina Used",
          style = typography.titleMd,
          color = colors.inkPrimary,
        )
        content.systemicRatioLabel?.let { ratio ->
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.xs),
            color = colors.xpSoftFill,
            border = BorderStroke(1.dp, colors.xpSoftBorder),
          ) {
            Text(
              text = "Systemic r $ratio",
              style = typography.monoMicro,
              color = colors.xpHi,
              modifier = Modifier
                .padding(horizontal = 7.dp, vertical = 3.dp)
                .testTag("debrief_systemic_ratio"),
            )
          }
        }
      }

      content.muscleLoadPercents.forEach { item ->
        val childSubRegions = subRegionsByParent[item.muscleId].orEmpty()
        if (childSubRegions.isNotEmpty()) renderedSubRegions.add(item.muscleId)
        MuscleStaminaRow(
          item = item,
          subRegions = childSubRegions,
          onTapMuscle = { onEvent(DebriefUiEvent.TapMuscleRow(item.muscleId)) },
        )
      }

      if (hasMuscleDiffs) {
        HorizontalDivider(color = colors.border)
        content.workoutDiff?.muscleDiffs.orEmpty().forEach { muscleDiff ->
          MuscleBaselineDiffRow(
            diff = muscleDiff,
            onTapMuscle = { onEvent(DebriefUiEvent.TapMuscleRow(muscleDiff.muscleId)) },
          )
        }
      }

      if (shift != null) {
        val unrenderedItems = shift.items.filter { it.subRegion.parentGroup !in renderedSubRegions }
        SubRegionShiftFooter(shift = shift, extraItems = unrenderedItems)
      }
    }
  }
}

@Composable
private fun MuscleStaminaRow(
  item: MuscleLoadPercentUi,
  subRegions: List<SubRegionShiftItem>,
  onTapMuscle: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val readinessStyle = ReadinessStyle.from(item.postWorkoutRemainingPct)
  val barColor = if (item.isBelowBaseline) colors.roughDayBorder else readinessStyle.stroke
  val accentInk = if (item.isBelowBaseline) colors.roughDayInk else readinessStyle.ink

  val ghostFraction = (item.preWorkoutGhostPct / 100f).coerceIn(0.08f, 1f)
  val animatedRemaining by animateFloatAsState(
    targetValue = (item.postWorkoutRemainingPct / 100f).coerceIn(0.05f, ghostFraction),
    animationSpec = tween(360),
    label = "stamina_bar_${item.muscleId.name}",
  )

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(GitGoodRadii.sm))
      .clickable(onClick = onTapMuscle)
      .padding(vertical = 4.dp)
      .testTag("debrief_muscle_load_row_${item.muscleId.name}"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        MuscleIcon(muscle = item.muscleId, tint = barColor, size = 16.dp)
        Text(
          text = DebriefUiMapper.muscleLabel(item.muscleId),
          style = typography.bodyMd,
          color = colors.inkPrimary,
        )
        if (item.isCapacityHigh) {
          Text(text = "★", style = typography.monoMicro, color = colors.legendaryHi)
        }
      }
      val expectedPart = item.expectedLoadLabel?.let { " / $it" }.orEmpty()
      val pctPart = item.percentLabel?.let { " ($it)" }.orEmpty()
      Text(
        text = "${item.sessionLoadLabel}$expectedPart$pctPart",
        style = typography.monoLabelSm,
        color = accentInk,
      )
    }

    GhostComparisonBar(
      ghostFraction = ghostFraction,
      activeFraction = animatedRemaining,
      barColor = barColor,
      heightDp = 9,
    )

    if (subRegions.isNotEmpty()) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(start = 12.dp)
          .background(colors.canvas.copy(alpha = 0.55f), RoundedCornerShape(GitGoodRadii.xs))
          .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        subRegions.forEach { sr ->
          SubRegionBarItem(item = sr, accentColor = barColor)
        }
      }
    }
  }
}
