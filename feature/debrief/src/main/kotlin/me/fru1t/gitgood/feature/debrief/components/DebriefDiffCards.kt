package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.CurveScatterStyle
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent

/**
 * Phase B `Prediction Engine` card (`ObsidianCard`):
 * - Before/after strength curve preview + exercise volume/PR diffs (`workoutDiff`)
 * - Inline tabular monospace `k_e` / `s_{e,m}` summary for calibrated exercises
 * - Tappable trigger opening [CalibrationDiffDrawer]
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DebriefPredictionEngineCard(
  content: DebriefContent,
  onEvent: (DebriefUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val diff = content.workoutDiff
  val calibByExId = content.calibrationDiffItems.associateBy { it.exerciseId }
  val curves = diff?.exerciseDiffs.orEmpty().mapNotNull { it.predictionCurve }
  val showPrior = curves.any { it.hasPriorBaseline }
  val showPast = curves.any { curve ->
    curve.chartData.scatterPoints.any { it.style == CurveScatterStyle.PRIOR_HISTORY }
  }

  ObsidianCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("debrief_prediction_engine_card"),
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("debrief_workout_diff_section"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = "Prediction Engine",
          style = typography.titleMd,
          color = colors.inkPrimary,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (showPrior) {
            CurveLegendDot(label = "Prior", color = colors.inkMuted)
          }
          CurveLegendDot(label = "Updated", color = colors.xp)
          CurveLegendDot(label = "Today", color = colors.legendaryHi)
          if (showPast) {
            CurveLegendDot(label = "Past", color = colors.inkSecondary)
          }
        }
      }

      diff?.let { summary ->
        Text(
          text = "${summary.totalWorkingSets} sets · ${summary.totalEffectiveTonnageLabel} tonnage" +
            (summary.totalCardioDistanceLabel?.let { " · $it" }.orEmpty()),
          style = typography.monoLabelSm,
          color = colors.inkSecondary,
          modifier = Modifier.testTag("debrief_workout_diff_totals"),
        )
      }

      if (diff != null && diff.exerciseDiffs.isNotEmpty()) {
        diff.exerciseDiffs.forEach { ex ->
          PredictionExerciseRow(
            exercise = ex,
            calibration = calibByExId[ex.exerciseId],
            onTapExercise = {
              onEvent(DebriefUiEvent.TapExerciseRow(ex.primaryMuscle, ex.exerciseId))
            },
            onOpenCalibration = { onEvent(DebriefUiEvent.OpenCalibrationDiffDrawer) },
          )
        }
      } else if (content.calibrationDiffItems.isNotEmpty()) {
        content.calibrationDiffItems.forEach { calib ->
          CompactCalibrationSummaryRow(
            item = calib,
            onClick = { onEvent(DebriefUiEvent.OpenCalibrationDiffDrawer) },
          )
        }
      } else {
        Text(
          text = "Prediction curves hold steady when no new calibration sets are logged.",
          style = typography.labelSm,
          color = colors.roughDayInk,
        )
      }

      OutlinedButton(
        onClick = { onEvent(DebriefUiEvent.OpenCalibrationDiffDrawer) },
        shape = RoundedCornerShape(GitGoodRadii.md),
        border = BorderStroke(1.dp, colors.xpSoftBorder),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = colors.xpSoftFill,
          contentColor = colors.xpHi,
        ),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("debrief_view_calibration_diff_button"),
      ) {
        val countSuffix = if (content.calibrationDiffItems.isNotEmpty()) {
          " (${content.calibrationDiffItems.size})"
        } else {
          ""
        }
        Text(
          text = "Inspect Calibration Diff & Math$countSuffix →",
          style = typography.monoLabelSm,
        )
      }
    }
  }
}

@Composable
private fun CurveLegendDot(label: String, color: Color) {
  Row(
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .size(6.dp)
        .clip(CircleShape)
        .background(color),
    )
    Text(
      text = label,
      style = GitGoodTheme.typography.monoMicro,
      color = GitGoodTheme.colors.inkMuted,
    )
  }
}
