package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.ui.components.diagonalStripes
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.MuscleStaminaUsageUi
import me.fru1t.gitgood.feature.debrief.contract.SubRegionStaminaUi
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/** Indented sub-region stamina comparison bar showing `(−used%) after% ← before%`. */
@Composable
internal fun SubRegionStaminaRow(item: SubRegionStaminaUi) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val style = ReadinessStyle.from(item.afterPct.toFloat())
  val ghostFraction = (item.beforePct / 100f).coerceIn(0.04f, 1f)
  val animatedRemaining by animateFloatAsState(
    targetValue = (item.afterPct / 100f).coerceIn(0.04f, ghostFraction),
    animationSpec = tween(360),
    label = "sub_stamina_bar_${item.subRegion.name}",
  )

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_stamina_subregion_${item.subRegion.name}"),
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = item.label,
        style = typography.labelSm.copy(fontSize = 11.sp),
        color = colors.inkSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = buildAnnotatedString {
          withStyle(SpanStyle(color = colors.inkMuted)) {
            append("(−${item.usedDeltaPct}%) ")
          }
          withStyle(SpanStyle(color = style.ink, fontWeight = FontWeight.SemiBold)) {
            append("${item.afterPct}%")
          }
          withStyle(SpanStyle(color = colors.inkMuted)) {
            append(" ← ${item.beforePct}%")
          }
        },
        style = typography.monoMicro,
      )
    }
    GhostComparisonBar(
      ghostFraction = ghostFraction,
      activeFraction = animatedRemaining,
      barColor = style.stroke,
      heightDp = 6,
    )
  }
}

/** Horizontal stamina bar showing a `-45deg` striped pre-workout ghost track, active fill, and tick. */
@Composable
internal fun GhostComparisonBar(
  ghostFraction: Float,
  activeFraction: Float,
  barColor: Color,
  heightDp: Int,
) {
  val colors = GitGoodTheme.colors
  val trackShape = RoundedCornerShape(GitGoodRadii.full)
  val borderMod = if (heightDp >= 8) {
    Modifier.border(0.75.dp, colors.border.copy(alpha = 0.7f), trackShape)
  } else {
    Modifier
  }

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(heightDp.dp)
      .clip(trackShape)
      .background(colors.canvas)
      .then(borderMod),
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
          .width(if (heightDp >= 8) 2.dp else 1.5.dp)
          .background(colors.inkSecondary.copy(alpha = 0.78f)),
      )
    }
  }
}

/** Fallback stamina builder for synthetic UI fixtures lacking populated `muscleStaminaItems`. */
internal fun fallbackStaminaItems(content: DebriefContent): List<MuscleStaminaUsageUi> {
  if (content.muscleLoadPercents.isEmpty()) return emptyList()
  val shiftByParent = content.subRegionShift?.items.orEmpty().groupBy { it.subRegion.parentGroup }
  return content.muscleLoadPercents.map { load ->
    val beforePct = load.preWorkoutGhostPct.roundToInt().coerceIn(0, 100)
    val afterPct = load.postWorkoutRemainingPct.roundToInt().coerceIn(0, beforePct)
    val subRegions = shiftByParent[load.muscleId].orEmpty()
      .filter { it.afterShare > 0.0 || it.beforeShare > 0.0 }
      .take(3)
      .map { sr ->
        val srAfter = (afterPct - ((sr.afterShare - sr.beforeShare) * 40.0).roundToInt()).coerceIn(12, beforePct)
        SubRegionStaminaUi(
          subRegion = sr.subRegion,
          label = DebriefUiMapper.subRegionLabel(sr.subRegion),
          beforePct = beforePct,
          afterPct = srAfter,
          usedDeltaPct = (beforePct - srAfter).coerceAtLeast(0),
        )
      }
    MuscleStaminaUsageUi(
      muscleId = load.muscleId,
      beforePct = beforePct,
      afterPct = afterPct,
      usedDeltaPct = (beforePct - afterPct).coerceAtLeast(0),
      isCapacityHigh = load.isCapacityHigh,
      subRegions = subRegions,
    )
  }
}
