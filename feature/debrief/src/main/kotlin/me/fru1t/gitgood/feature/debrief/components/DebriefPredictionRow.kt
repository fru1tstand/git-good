package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.MathFormulaText
import me.fru1t.gitgood.core.ui.components.PredictionCurveChart
import me.fru1t.gitgood.core.ui.components.SetPrBadge
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.CalibrationExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.ExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/** Per-exercise Prediction Engine row with PR badges, `128.dp` curve chart, and math footer. */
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
          val deltaTint = when {
            isRough -> colors.roughDayInk
            delta.startsWith("+") -> colors.commitHi
            else -> colors.xpHi
          }
          Text(text = delta, style = typography.monoLabelSm, color = deltaTint)
        }
      }

      if (exercise.prTypes.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          exercise.prTypes.forEach { pr ->
            SetPrBadge(
              label = DebriefUiMapper.prLabel(pr),
              modifier = Modifier.testTag("debrief_pr_badge_${exercise.exerciseId}_${pr.name}"),
            )
          }
        }
      }

      val curve = exercise.predictionCurve
      if (curve != null) {
        if (!curve.hasPriorBaseline && curve.baselineNote != null) {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.xs),
            color = colors.xpSoftFill,
            border = BorderStroke(1.dp, colors.xpSoftBorder),
          ) {
            Text(
              text = curve.baselineNote,
              style = typography.monoMicro,
              color = colors.xpHi,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
        }
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GitGoodRadii.sm))
            .background(colors.card)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        ) {
          PredictionCurveChart(
            data = curve.chartData,
            curveColor = curveColor,
            chartHeight = 128.dp,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("debrief_prediction_curve_${exercise.exerciseId}"),
          )
        }
      } else {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GitGoodRadii.sm))
            .background(colors.card)
            .padding(horizontal = 10.dp, vertical = 12.dp)
            .testTag("debrief_prediction_curve_${exercise.exerciseId}"),
        ) {
          Text(
            text = "Not enough working-set data to plot curve.",
            style = typography.monoMicro,
            color = colors.inkMuted,
          )
        }
      }

      if (calibration != null) {
        CompactCalibrationSummaryRow(item = calibration, onClick = onOpenCalibration)
      }
    }
  }
}

/** Compact tappable dimmed parameter table (`A_1`, `k_e`, `s_{e,m}`) + clamp pill. */
@Composable
internal fun CompactCalibrationSummaryRow(
  item: CalibrationExerciseDiffUi,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(GitGoodRadii.xs))
      .background(colors.card.copy(alpha = 0.55f))
      .clickable(onClick = onClick)
      .padding(horizontal = 8.dp, vertical = 6.dp)
      .testTag("debrief_prediction_calib_row_${item.exerciseId}"),
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "CALIBRATION",
        style = typography.monoMicro,
        color = colors.inkMuted,
      )
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.xs),
        color = colors.xpSoftFill,
        border = BorderStroke(1.dp, colors.xpSoftBorder),
      ) {
        Text(
          text = item.clampBandLabel,
          style = typography.monoMicro,
          color = colors.xpHi,
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
      }
    }

    item.newA1eLabel?.let { newA1e ->
      val deltaSuffix = item.a1eDeltaLabel?.let { " ($it)" }.orEmpty()
      ParameterTableRow(
        labelMarkup = "A_1 (Est. 1RM)",
        valueText = "${item.previousA1eLabel ?: "Initial"} → $newA1e$deltaSuffix",
      )
    }

    val keDeltaSuffix = item.keDeltaLabel?.let { " ($it)" }.orEmpty()
    ParameterTableRow(
      labelMarkup = "k_e (Slope)",
      valueText = "${item.previousKeLabel} → ${item.newKeLabel}$keDeltaSuffix",
    )

    if (item.showSemRow && item.primarySemAfterLabel != null && item.primarySemMuscleLabel != null) {
      ParameterTableRow(
        labelMarkup = "s_{e,${item.primarySemMuscleLabel}}",
        valueText = "${item.primarySemBeforeLabel ?: "Initial"} → ${item.primarySemAfterLabel}",
      )
    }
  }
}

@Composable
private fun ParameterTableRow(
  labelMarkup: String,
  valueText: String,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    MathFormulaText(
      text = labelMarkup,
      style = typography.monoMicro,
      color = colors.inkMuted,
      subscriptColor = colors.inkMuted,
    )
    Text(
      text = valueText,
      style = typography.monoMicro,
      color = colors.inkSecondary,
    )
  }
}
