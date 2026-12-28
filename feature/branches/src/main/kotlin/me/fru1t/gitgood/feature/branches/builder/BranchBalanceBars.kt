package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

internal fun computeScaleMax(actuals: List<Float>, targets: List<Float>): Float =
  maxOf(actuals.maxOrNull() ?: 0f, targets.maxOrNull() ?: 0f).coerceAtLeast(0.01f)

internal fun isWithinTargetTolerance(actual: Float, target: Float): Boolean =
  target > 0f && abs(actual.toDouble() - target.toDouble()) / target.toDouble() <= 0.20 + 1e-6

@Composable
internal fun MuscleBalanceBarList(
  nonagonRows: List<NonagonMusclePreviewRowUi>,
  subRegionGroupsByMuscle: Map<MajorMuscleGroup, SubRegionGroupPreviewUi>,
  showSubRegions: Boolean,
  modifier: Modifier = Modifier,
  showMajorTargetMarkers: Boolean = true,
) {
  val scaleMax = remember(nonagonRows, showMajorTargetMarkers) {
    if (showMajorTargetMarkers) {
      computeScaleMax(nonagonRows.map { it.projectedShare }, nonagonRows.map { it.targetShare })
    } else {
      nonagonRows.maxOfOrNull { it.projectedShare }?.coerceAtLeast(0.01f) ?: 0.01f
    }
  }
  val hasAnyProjectedLoad = remember(nonagonRows) {
    nonagonRows.any { it.projectedShare > 0f }
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    nonagonRows.forEach { row ->
      Column(modifier = Modifier.fillMaxWidth()) {
        MuscleBalanceBarRow(
          row = row,
          scaleMax = scaleMax,
          hasAnyProjectedLoad = hasAnyProjectedLoad,
          showTargetMarker = showMajorTargetMarkers,
        )
        val subRows = subRegionGroupsByMuscle[row.muscle]?.rows.orEmpty()
        AnimatedVisibility(visible = showSubRegions && subRows.isNotEmpty()) {
          val subScaleMax = remember(subRows) {
            computeScaleMax(subRows.map { it.projectedShare }, subRows.map { it.targetShare })
          }
          val hasParentLoad = remember(subRows) { subRows.any { it.projectedShare > 0f } }
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(start = 14.dp, top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            subRows.forEach { sub ->
              SubRegionBalanceBarRow(
                sub = sub,
                scaleMax = subScaleMax,
                hasParentLoad = hasParentLoad,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun MuscleBalanceBarRow(
  row: NonagonMusclePreviewRowUi,
  scaleMax: Float,
  hasAnyProjectedLoad: Boolean,
  showTargetMarker: Boolean,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val (barColor, valueColor) = if (showTargetMarker) {
    resolveBarColors(
      hasLoad = hasAnyProjectedLoad,
      actualShare = row.projectedShare,
      targetShare = row.targetShare,
      isBonusOnly = false,
    )
  } else {
    val fill = if (row.projectedShare > 0f) colors.xp else Color.Transparent
    val ink = if (row.projectedShare > 0f) colors.xpHi else colors.inkMuted
    fill to ink
  }
  BalanceBarRowLayout(
    title = row.muscle.displayName,
    titleStyle = typography.labelSm.copy(fontWeight = FontWeight.Bold),
    titleColor = colors.inkPrimary,
    projectedShare = row.projectedShare,
    targetShare = row.targetShare,
    scaleMax = scaleMax,
    projectedPercentLabel = row.projectedPercentLabel,
    targetPercentLabel = row.targetPercentLabel,
    targetLabelColor = colors.inkSecondary,
    barColor = barColor,
    valueColor = valueColor,
    barHeight = 10.dp,
    showTargetMarker = showTargetMarker,
    rowTestTag = "branch_builder_nonagon_${row.muscle.name}",
    animationLabel = "muscle_bar_${row.muscle.name}",
  )
}

@Composable
private fun SubRegionBalanceBarRow(
  sub: SubRegionRowUi,
  scaleMax: Float,
  hasParentLoad: Boolean,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val (barColor, valueColor) = resolveBarColors(
    hasLoad = hasParentLoad,
    actualShare = sub.projectedShare,
    targetShare = sub.targetShare,
    isBonusOnly = sub.isBonusOnly,
  )
  BalanceBarRowLayout(
    title = sub.displayName,
    titleStyle = typography.labelSm,
    titleColor = colors.inkSecondary,
    projectedShare = sub.projectedShare,
    targetShare = sub.targetShare,
    scaleMax = scaleMax,
    projectedPercentLabel = sub.projectedPercentLabel,
    targetPercentLabel = sub.targetPercentLabel,
    targetLabelColor = colors.inkMuted,
    barColor = barColor,
    valueColor = valueColor,
    barHeight = 7.dp,
    showTargetMarker = !sub.isBonusOnly,
    rowTestTag = "branch_builder_subregion_${sub.subRegion.name}",
    animationLabel = "subregion_bar_${sub.subRegion.name}",
    badge = if (sub.isBonusOnly) {
      {
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.full),
          color = colors.xpSoftFill,
          border = BorderStroke(1.dp, colors.xpSoftBorder),
          modifier = Modifier.testTag("branch_builder_subregion_bonus_${sub.subRegion.name}"),
        ) {
          Text(
            text = "Bonus",
            style = typography.monoMicro,
            color = colors.xpHi,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
          )
        }
      }
    } else {
      null
    },
  )
}

@Composable
private fun resolveBarColors(
  hasLoad: Boolean,
  actualShare: Float,
  targetShare: Float,
  isBonusOnly: Boolean,
): Pair<Color, Color> {
  val colors = GitGoodTheme.colors
  return when {
    isBonusOnly -> {
      val fill = if (actualShare > 0f) colors.xp else Color.Transparent
      val text = if (actualShare > 0f) colors.xpHi else colors.inkMuted
      fill to text
    }

    !hasLoad -> Color.Transparent to colors.inkMuted
    isWithinTargetTolerance(actualShare, targetShare) -> colors.commit to colors.commitHi
    else -> colors.resume to colors.resumeHi
  }
}
