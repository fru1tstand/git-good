package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.CalibrationExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.ExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/** Per-exercise Prediction Engine row with PR badges, before/after curve canvas, and `k_e` preview. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PredictionExerciseRow(
  exercise: ExerciseDiffUi,
  calibration: CalibrationExerciseDiffUi?,
  onTapExercise: () -> Unit,
  onOpenCalibration: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isRough = exercise.isRoughDay
  val container = if (isRough) colors.roughDaySurface else colors.canvas
  val border = if (isRough) colors.roughDayBorder.copy(alpha = 0.45f) else colors.border
  val curveColor = when {
    isRough -> colors.roughDayBorder
    exercise.prTypes.isNotEmpty() -> colors.commitHi
    else -> colors.xp
  }

  Surface(
    shape = RoundedCornerShape(GitGoodRadii.md),
    color = container,
    border = BorderStroke(1.dp, border),
    modifier = Modifier
      .fillMaxWidth()
      .clickable(enabled = exercise.primaryMuscle != null, onClick = onTapExercise)
      .testTag("debrief_exercise_diff_row_${exercise.exerciseId}"),
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(text = exercise.canonicalName, style = typography.bodyMd, color = colors.inkPrimary)
          val baseline = exercise.baselineVolumeLabel?.let { " vs $it" }.orEmpty()
          val bestPart = exercise.bestSetSummary?.let { " · Best $it" }.orEmpty()
          Text(
            text = "${exercise.currentVolumeLabel}$baseline$bestPart",
            style = typography.monoMicro,
            color = colors.inkSecondary,
          )
        }
        exercise.volumeDeltaLabel?.let { delta ->
          val prefix = if (isRough) "😢 " else ""
          val deltaTint = when {
            isRough -> colors.roughDayInk
            delta.startsWith("+") -> colors.commitHi
            else -> colors.xpHi
          }
          Text(text = "$prefix$delta", style = typography.monoLabelSm, color = deltaTint)
        }
      }

      if (exercise.prTypes.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          exercise.prTypes.forEach { pr ->
            Surface(
              shape = RoundedCornerShape(GitGoodRadii.xs),
              color = colors.legendarySoftFill,
              border = BorderStroke(1.dp, colors.legendarySoftBorder),
              modifier = Modifier.testTag("debrief_pr_badge_${exercise.exerciseId}_${pr.name}"),
            ) {
              Text(
                text = "🏆 ${DebriefUiMapper.prLabel(pr)}",
                style = typography.monoMicro,
                color = colors.legendaryHi,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
      }

      MiniPredictionCurveCanvas(
        deltaPct = exercise.volumeDeltaPct ?: 0.0,
        curveColor = curveColor,
        modifier = Modifier
          .fillMaxWidth()
          .height(64.dp)
          .clip(RoundedCornerShape(GitGoodRadii.sm))
          .background(colors.card)
          .padding(horizontal = 8.dp, vertical = 6.dp)
          .testTag("debrief_prediction_curve_${exercise.exerciseId}"),
      )

      if (calibration != null) {
        CompactCalibrationSummaryRow(item = calibration, onClick = onOpenCalibration)
      }
    }
  }
}

@Composable
private fun MiniPredictionCurveCanvas(
  deltaPct: Double,
  curveColor: Color,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val shiftFrac = (deltaPct / 100.0).toFloat().coerceIn(-0.14f, 0.16f)

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val oldCurve = listOf(0.84f, 0.70f, 0.56f, 0.39f, 0.24f)
    val newCurve = oldCurve.map { (it + shiftFrac).coerceIn(0.10f, 0.94f) }

    fun buildPath(points: List<Float>): Path = Path().apply {
      points.forEachIndexed { idx, yNorm ->
        val x = (idx / (points.size - 1f)) * w
        val y = h * (1f - yNorm)
        if (idx == 0) moveTo(x, y) else lineTo(x, y)
      }
    }

    drawLine(
      color = colors.border,
      start = Offset(0f, h - 1.dp.toPx()),
      end = Offset(w, h - 1.dp.toPx()),
      strokeWidth = 1.dp.toPx(),
    )
    drawPath(
      path = buildPath(oldCurve),
      color = colors.inkMuted.copy(alpha = 0.7f),
      style = Stroke(
        width = 1.4.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)),
      ),
    )
    drawPath(
      path = buildPath(newCurve),
      color = curveColor,
      style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
    )

    val dotX = w * 0.25f
    val dotY = h * (1f - newCurve[1])
    drawCircle(color = colors.legendaryHi, radius = 4.dp.toPx(), center = Offset(dotX, dotY))
    drawCircle(
      color = colors.canvas,
      radius = 4.dp.toPx(),
      center = Offset(dotX, dotY),
      style = Stroke(width = 1.2.dp.toPx()),
    )
  }
}

/** Compact tappable `k_e` slope & clamp band summary line inside the Prediction Engine card. */
@Composable
internal fun CompactCalibrationSummaryRow(
  item: CalibrationExerciseDiffUi,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(GitGoodRadii.xs))
      .clickable(onClick = onClick)
      .padding(horizontal = 4.dp, vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "k_e ${item.previousKeLabel} → ${item.newKeLabel}",
      style = typography.monoMicro,
      color = colors.inkSecondary,
    )
    Text(
      text = item.clampBandLabel,
      style = typography.monoMicro,
      color = colors.xp,
    )
  }
}
