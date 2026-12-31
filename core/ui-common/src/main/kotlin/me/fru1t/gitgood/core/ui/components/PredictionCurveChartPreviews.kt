package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlin.math.pow
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val PREVIEW_BG = 0xFF0B0E14

@Preview(name = "Prediction Curve Charts (344dp)", widthDp = 344, showBackground = true, backgroundColor = PREVIEW_BG)
@Composable
private fun PredictionCurveChartFoldedPreview() = PredictionCurveChartPreviewBody()

@Preview(name = "Prediction Curve Charts (390dp)", widthDp = 390, showBackground = true, backgroundColor = PREVIEW_BG)
@Composable
private fun PredictionCurveChartPhonePreview() = PredictionCurveChartPreviewBody()

@Composable
private fun PredictionCurveChartPreviewBody() {
  GitGoodTheme {
    val colors = GitGoodTheme.colors
    val typography = GitGoodTheme.typography
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(colors.canvas)
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      MathFormulaText(
        text = "A_{1,e}: 245 lb • k_e: 0.178 • s_{e,Chest}: 1.000",
        style = typography.monoLabelSm,
        color = colors.inkSecondary,
        subscriptColor = colors.inkMuted,
      )
      PredictionCurveChart(
        data = sampleStrengthCurveData(),
        curveColor = colors.commitHi,
        modifier = Modifier
          .clip(RoundedCornerShape(GitGoodRadii.sm))
          .background(colors.card)
          .padding(horizontal = 8.dp, vertical = 6.dp),
      )
      PredictionCurveChart(
        data = sampleSessionOneBodyweightCurveData(),
        curveColor = colors.xp,
        modifier = Modifier
          .clip(RoundedCornerShape(GitGoodRadii.sm))
          .background(colors.card)
          .padding(horizontal = 8.dp, vertical = 6.dp),
      )
      PredictionCurveChart(
        data = sampleCardioFlatCurveData(),
        curveColor = colors.cardio,
        modifier = Modifier
          .clip(RoundedCornerShape(GitGoodRadii.sm))
          .background(colors.card)
          .padding(horizontal = 8.dp, vertical = 6.dp),
      )
    }
  }
}

private fun sampleStrengthCurveData(): PredictionCurveChartData {
  val repTicks = listOf(1, 5, 10, 15, 20, 30).map { CurveAxisTick(it.toFloat(), it.toString()) }
  val prior = (1..30).map { r -> CurvePlotPoint(r.toFloat(), (238.0 * r.toDouble().pow(-0.185)).toFloat()) }
  val updated = (1..30).map { r -> CurvePlotPoint(r.toFloat(), (245.0 * r.toDouble().pow(-0.178)).toFloat()) }
  return PredictionCurveChartData(
    xMin = 1f,
    xMax = 30f,
    xUnitLabel = "reps",
    yUnitLabel = "lb",
    xTicks = repTicks,
    updatedCurve = updated,
    priorCurve = prior,
    scatterPoints = listOf(
      CurveScatterPoint(10f, 155f, CurveScatterStyle.PRIOR_HISTORY),
      CurveScatterPoint(8f, 165f, CurveScatterStyle.PRIOR_HISTORY),
      CurveScatterPoint(5f, 185f, CurveScatterStyle.TODAY_HIGHLIGHT),
      CurveScatterPoint(8f, 170f, CurveScatterStyle.TODAY_HIGHLIGHT),
    ),
  )
}

private fun sampleSessionOneBodyweightCurveData(): PredictionCurveChartData {
  val repTicks = listOf(1, 5, 10, 15, 20, 30).map { CurveAxisTick(it.toFloat(), it.toString()) }
  val updated = (1..30).map { r -> CurvePlotPoint(r.toFloat(), (260.0 * r.toDouble().pow(-0.18)).toFloat()) }
  return PredictionCurveChartData(
    xMin = 1f,
    xMax = 30f,
    xUnitLabel = "reps",
    yUnitLabel = "eff lb",
    xTicks = repTicks,
    updatedCurve = updated,
    scatterPoints = listOf(
      CurveScatterPoint(8f, 180f, CurveScatterStyle.COMPLETED_SET),
      CurveScatterPoint(10f, 170f, CurveScatterStyle.PLANNED_SET),
    ),
  )
}

private fun sampleCardioFlatCurveData(): PredictionCurveChartData = PredictionCurveChartData(
  xMin = 0f,
  xMax = 35f,
  xUnitLabel = "min",
  yUnitLabel = "W",
  xTicks = listOf(0f, 10f, 20f, 30f).map { CurveAxisTick(it, it.toInt().toString()) },
  updatedCurve = listOf(CurvePlotPoint(0f, 220f), CurvePlotPoint(35f, 220f)),
  scatterPoints = listOf(
    CurveScatterPoint(20f, 225f, CurveScatterStyle.TODAY_HIGHLIGHT),
    CurveScatterPoint(30f, 210f, CurveScatterStyle.TODAY_HIGHLIGHT),
  ),
)
