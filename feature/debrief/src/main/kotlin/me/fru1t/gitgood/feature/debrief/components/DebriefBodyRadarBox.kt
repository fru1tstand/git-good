package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.FloatingGeometricBackdrop
import me.fru1t.gitgood.core.ui.components.NonagonRadar
import me.fru1t.gitgood.core.ui.components.defaultNonagonTargetShares
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent

/**
 * 9-axis Muscle Balance HUD box with [FloatingGeometricBackdrop] and live-morphing [NonagonRadar].
 */
@Composable
internal fun DebriefBodyRadarBox(
  content: DebriefContent,
  readinessMap: Map<MajorMuscleGroup, Float>,
  trainedSet: Set<MajorMuscleGroup>,
  nonagonMorphProgress: Float,
  scrollOffsetPx: () -> Float,
  onAxisClick: (MajorMuscleGroup) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val resolvedTargets = content.nonagonTargetShares.ifEmpty { defaultNonagonTargetShares() }
  val beforePct = computeBalancePct(content.nonagonBeforeScores, resolvedTargets)
  val afterPct = computeBalancePct(content.nonagonAfterScores, resolvedTargets)
  val livePct = (beforePct + (afterPct - beforePct) * nonagonMorphProgress).roundToInt()
  val deltaPct = afterPct - beforePct
  val shape = RoundedCornerShape(GitGoodRadii.md)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .clip(shape)
      .background(colors.canvas),
  ) {
    FloatingGeometricBackdrop(
      cornerRadius = GitGoodRadii.md,
      shapeCount = 6,
      seed = 77,
      scrollOffsetPx = scrollOffsetPx,
      modifier = Modifier.matchParentSize(),
    )

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(vertical = 10.dp, horizontal = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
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
          Text(text = "MUSCLE BALANCE", style = typography.monoMicro, color = colors.xp)
          Text(text = "9-Axis", style = typography.monoMicro, color = colors.inkMuted)
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (beforePct > 0 && deltaPct != 0) {
            Text(text = "$beforePct% →", style = typography.monoMicro, color = colors.inkMuted)
          }
          Text(text = "$livePct%", style = typography.monoLabelSm, color = colors.inkPrimary)
          if (deltaPct > 0 && nonagonMorphProgress > 0.35f) {
            Text(text = "+$deltaPct%", style = typography.monoMicro, color = colors.commitHi)
          }
        }
      }

      NonagonRadar(
        shares = content.nonagonAfterScores,
        targetShares = resolvedTargets,
        beforeShares = content.nonagonBeforeScores.takeIf { it.isNotEmpty() },
        readinessByMuscle = readinessMap,
        highlightedMuscles = trainedSet,
        morphProgress = nonagonMorphProgress,
        mini = false,
        size = 204.dp,
        showLegend = true,
        onAxisClick = onAxisClick,
        tagPrefix = "debrief_nonagon_radar",
      )
    }
  }
}

private fun computeBalancePct(
  shares: Map<MajorMuscleGroup, Float>,
  targetShares: Map<MajorMuscleGroup, Float>,
): Int {
  if (shares.isEmpty()) return 0
  val ratios = shares.mapNotNull { (muscle, share) ->
    val target = targetShares[muscle] ?: muscle.defaultNonagonShare.toFloat()
    if (target <= 0f) return@mapNotNull null
    val s = (share / target).coerceIn(0f, 2f)
    if (s <= 1f) s else (1f / s)
  }
  if (ratios.isEmpty()) return 0
  return (ratios.average() * 100.0).roundToInt().coerceIn(0, 100)
}
