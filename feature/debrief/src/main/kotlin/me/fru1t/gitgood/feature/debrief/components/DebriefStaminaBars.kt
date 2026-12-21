package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import me.fru1t.gitgood.core.contracts.debrief.SubRegionShiftItem
import me.fru1t.gitgood.core.contracts.debrief.SubRegionShiftSummary
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.ui.components.diagonalStripes
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.MuscleDiffUi
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/** Sub-region balance L1 error summary footer and any ungrouped sub-region shift bars. */
@Composable
internal fun SubRegionShiftFooter(
  shift: SubRegionShiftSummary,
  extraItems: List<SubRegionShiftItem>,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val windowLabel = when (shift.window) {
    SubRegionWindow.DAYS_7 -> "7d"
    SubRegionWindow.DAYS_42 -> "42d"
    SubRegionWindow.SEASON -> "Season"
  }
  val improved = shift.afterL1Error <= shift.beforeL1Error

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(GitGoodRadii.sm))
      .background(colors.canvas)
      .padding(10.dp)
      .testTag("debrief_subregion_shift_section"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Sub-Region Shift ($windowLabel)",
        style = typography.monoLabelSm,
        color = colors.inkSecondary,
      )
      Text(
        text = "L1 ${DebriefUiMapper.formatDecimal3(shift.beforeL1Error)} → " +
          DebriefUiMapper.formatDecimal3(shift.afterL1Error),
        style = typography.monoMicro,
        color = if (improved) colors.commitHi else colors.roughDayInk,
      )
    }
    extraItems.forEach { sr ->
      SubRegionBarItem(item = sr, accentColor = colors.xp)
    }
  }
}

/** Indented sub-region share comparison bar (pre-session ghost vs post-session share). */
@Composable
internal fun SubRegionBarItem(
  item: SubRegionShiftItem,
  accentColor: Color,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val beforePct = DebriefUiMapper.formatDecimal1(item.beforeShare * 100.0)
  val afterPct = DebriefUiMapper.formatDecimal1(item.afterShare * 100.0)
  val targetPct = DebriefUiMapper.formatDecimal1(item.targetShare * 100.0)
  val improved = abs(item.afterShare - item.targetShare) <= abs(item.beforeShare - item.targetShare)
  val fillTint = if (improved) accentColor else colors.roughDayBorder

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_stamina_subregion_${item.subRegion.name}"),
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = DebriefUiMapper.subRegionLabel(item.subRegion),
        style = typography.monoMicro,
        color = colors.inkSecondary,
      )
      Text(
        text = "$beforePct% → $afterPct% (tgt $targetPct%)",
        style = typography.monoMicro,
        color = if (improved) colors.inkPrimary else colors.roughDayInk,
      )
    }
    GhostComparisonBar(
      ghostFraction = item.beforeShare.toFloat().coerceIn(0.05f, 1f),
      activeFraction = item.afterShare.toFloat().coerceIn(0.05f, 1f),
      barColor = fillTint,
      heightDp = 5,
    )
  }
}

/** Horizontal stamina/share bar showing a `-45deg` striped pre-workout ghost track, active fill, and tick. */
@Composable
internal fun GhostComparisonBar(
  ghostFraction: Float,
  activeFraction: Float,
  barColor: Color,
  heightDp: Int,
) {
  val colors = GitGoodTheme.colors
  val trackShape = RoundedCornerShape(GitGoodRadii.full)
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(heightDp.dp)
      .clip(trackShape)
      .background(colors.canvas)
      .border(0.75.dp, colors.border.copy(alpha = 0.7f), trackShape),
  ) {
    // Pre-workout ghost capacity bar with -45deg diagonal stripes.
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .fillMaxWidth(ghostFraction)
        .clip(trackShape)
        .diagonalStripes(
          stripeColor = barColor.copy(alpha = 0.36f),
          baseColor = barColor.copy(alpha = 0.08f),
          stripeWidth = 3.dp,
          gapWidth = 3.dp,
        ),
    )
    Box(
      modifier = Modifier
        .fillMaxHeight()
        .fillMaxWidth(activeFraction)
        .clip(trackShape)
        .background(barColor),
    )
    // Crisp vertical tick marker at the pre-workout level.
    Box(
      modifier = Modifier
        .align(Alignment.CenterStart)
        .fillMaxHeight()
        .fillMaxWidth(ghostFraction),
    ) {
      Box(
        modifier = Modifier
          .align(Alignment.CenterEnd)
          .fillMaxHeight()
          .width(2.dp)
          .background(colors.inkSecondary.copy(alpha = 0.78f)),
      )
    }
  }
}

/** Per-muscle baseline diff row with non-punitive rough-day ink for negative deltas. */
@Composable
internal fun MuscleBaselineDiffRow(
  diff: MuscleDiffUi,
  onTapMuscle: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val deltaSuffix = diff.deltaLabel?.let { " ($it)" }.orEmpty()
  val basePart = diff.baselineLoadLabel?.let { " vs $it" }.orEmpty()
  val isNegative = diff.deltaLabel?.startsWith("-") == true
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clickable(onClick = onTapMuscle)
      .padding(vertical = 3.dp)
      .testTag("debrief_muscle_diff_row_${diff.muscleId.name}"),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = DebriefUiMapper.muscleLabel(diff.muscleId),
      style = typography.labelSm,
      color = colors.inkPrimary,
    )
    Text(
      text = "${diff.currentLoadLabel}$basePart$deltaSuffix",
      style = typography.monoLabelSm,
      color = if (isNegative) colors.roughDayInk else colors.commitHi,
    )
  }
}
