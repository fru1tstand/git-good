package me.fru1t.gitgood.feature.debrief.mapper

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.debrief.ExerciseDiffItem
import me.fru1t.gitgood.core.contracts.debrief.ExercisePredictionCurveData
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ExerciseCalibrationDelta
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.CurveAxisTick
import me.fru1t.gitgood.core.ui.components.CurvePlotPoint
import me.fru1t.gitgood.core.ui.components.CurveScatterPoint
import me.fru1t.gitgood.core.ui.components.CurveScatterStyle
import me.fru1t.gitgood.core.ui.components.PredictionCurveChartData
import me.fru1t.gitgood.core.ui.components.formatDefaultCurveTick
import me.fru1t.gitgood.feature.debrief.contract.CalibrationExerciseDiffUi
import me.fru1t.gitgood.feature.debrief.contract.ExercisePredictionCurveUi

/**
 * Maps domain prediction curves, structured best-set telemetry, and `A_1` / `k_e` / `s_{e,m}`
 * calibration diffs into UI-localized Debrief models without importing `:engine:*`.
 */
internal object DebriefPredictionUiMapper {

  private val REP_TICKS = listOf(1, 5, 10, 15, 20, 30).map { CurveAxisTick(it.toFloat(), it.toString()) }
  private val TEN_UNIT_BLOCK_TICKS = listOf(10, 60, 120, 180, 240, 300).map { CurveAxisTick(it.toFloat(), it.toString()) }
  private const val SEM_REFERENCE_EPSILON = 1e-3

  fun formatBestSetSummary(ex: ExerciseDiffItem, unitSystem: UnitSystem): String? {
    val rawAnchor = ex.bestSetRawAnchor ?: return ex.bestSetSummary
    val rawReactive = ex.bestSetReactive ?: return ex.bestSetSummary
    val station = ex.bestSetStationSnapshot ?: StationSnapshot()
    val profile = ex.measurementProfile
    val bwFrac = ex.bodyweightFraction

    val anchorLabel = if (bwFrac > 0.0 && profile.anchorUnitClass == AnchorUnitClass.MASS_KG) {
      UnitFormatters.formatBodyweightAnchorFull(rawAnchor, bwFrac, station.inputUnit)
        ?: UnitFormatters.formatAnchorValue(rawAnchor, profile, station.inputUnit, unitSystem, ex.preferredSpeedUnit)
    } else {
      UnitFormatters.formatAnchorValue(rawAnchor, profile, station.inputUnit, unitSystem, ex.preferredSpeedUnit)
    }

    val reactiveLabel = when (profile.reactiveDimension) {
      ReactiveDimension.REPS -> rawReactive.toString()
      ReactiveDimension.DURATION -> UnitFormatters.formatDurationMmSs(rawReactive)
      ReactiveDimension.DISTANCE -> if (ReactiveScaling.usesTenUnitBlocks(profile)) {
        UnitFormatters.formatShortDistance(rawReactive.toDouble(), unitSystem)
      } else {
        UnitFormatters.formatDistance(rawReactive.toDouble(), unitSystem)
      }
      ReactiveDimension.CYCLES -> "$rawReactive cycles"
    }
    return "$anchorLabel × $reactiveLabel"
  }

  fun mapPredictionCurve(
    data: ExercisePredictionCurveData,
    unitSystem: UnitSystem,
  ): ExercisePredictionCurveUi {
    val xAxis = resolveXAxisSpec(data, unitSystem)
    val yUnitLabel = if (data.isEffectiveLoadBasis) {
      "eff ${UnitFormatters.weightUnitLabel(unitSystem)}"
    } else {
      UnitFormatters.anchorUnitLabel(
        dimension = data.measurementProfile.anchorDimension,
        inputUnit = data.stationSnapshot.inputUnit,
        unitSystem = unitSystem,
        preferredSpeedUnit = data.preferredSpeedUnit,
      )
    }
    val yValueFormatter: (Float) -> String = when (data.measurementProfile.anchorDimension) {
      AnchorDimension.SPEED -> { v -> UnitFormatters.formatSpeedValue(v.toDouble(), unitSystem, data.preferredSpeedUnit) }
      AnchorDimension.DURATION -> { v -> UnitFormatters.formatDurationMmSs(v.roundToInt()) }
      else -> ::formatDefaultCurveTick
    }

    val priorCurve = if (data.hasPriorBaseline) {
      data.priorCurvePoints.map { CurvePlotPoint(xAxis.toPlotX(it.reactive), toPlotY(it.anchorValue, data, unitSystem)) }
    } else {
      emptyList()
    }
    val updatedCurve = data.updatedCurvePoints.map {
      CurvePlotPoint(xAxis.toPlotX(it.reactive), toPlotY(it.anchorValue, data, unitSystem))
    }
    val scatterPoints = buildList {
      data.priorHistoryPoints.forEach {
        add(CurveScatterPoint(xAxis.toPlotX(it.reactive), toPlotY(it.anchorValue, data, unitSystem), CurveScatterStyle.PRIOR_HISTORY))
      }
      data.todaySetPoints.forEach {
        add(CurveScatterPoint(xAxis.toPlotX(it.reactive), toPlotY(it.anchorValue, data, unitSystem), CurveScatterStyle.TODAY_HIGHLIGHT))
      }
    }

    return ExercisePredictionCurveUi(
      chartData = PredictionCurveChartData(
        xMin = xAxis.xMin,
        xMax = xAxis.xMax,
        xUnitLabel = xAxis.xUnitLabel,
        yUnitLabel = yUnitLabel,
        xTicks = xAxis.xTicks,
        updatedCurve = updatedCurve,
        priorCurve = priorCurve,
        scatterPoints = scatterPoints,
        yValueFormatter = yValueFormatter,
      ),
      hasPriorBaseline = data.hasPriorBaseline,
      isPowerLaw = data.isPowerLaw,
      baselineNote = if (!data.hasPriorBaseline) "Baseline established" else null,
    )
  }

  fun enrichCalibrationDiff(
    base: CalibrationExerciseDiffUi,
    delta: ExerciseCalibrationDelta,
    exDiff: ExerciseDiffItem?,
    unitSystem: UnitSystem,
  ): CalibrationExerciseDiffUi {
    val curve = exDiff?.predictionCurve
    val updatedA1e = formatPlotA1e(curve?.updatedA1ePlotAnchor, delta.newA1eSi ?: curve?.updatedA1eSi, curve, exDiff, unitSystem)
    val priorA1e = if (delta.previousKe != null) {
      formatPlotA1e(curve?.priorA1ePlotAnchor, delta.previousA1eSi ?: curve?.priorA1eSi, curve, exDiff, unitSystem)
    } else {
      null to null
    }
    val newA1eLabel = updatedA1e.second
    val previousA1eLabel = if (newA1eLabel != null) priorA1e.second ?: "Initial" else null
    val a1eDeltaLabel = when {
      newA1eLabel == null -> null
      priorA1e.first == null -> "New"
      updatedA1e.first != null -> formatSignedPercentDelta(priorA1e.first!!, updatedA1e.first!!)
      else -> null
    }
    val nonRefScale = delta.muscleScaleDeltas.firstOrNull { scale ->
      abs(scale.newSem - 1.0) > SEM_REFERENCE_EPSILON ||
        (scale.previousSem != null && abs(scale.previousSem!! - 1.0) > SEM_REFERENCE_EPSILON)
    }
    return base.copy(
      previousA1eLabel = previousA1eLabel,
      newA1eLabel = newA1eLabel,
      a1eDeltaLabel = a1eDeltaLabel,
      primarySemBeforeLabel = nonRefScale?.let { it.previousSem?.let(DebriefUiMapper::formatDecimal3) ?: "Initial" },
      primarySemAfterLabel = nonRefScale?.let { DebriefUiMapper.formatDecimal3(it.newSem) },
      primarySemMuscleLabel = nonRefScale?.let { DebriefUiMapper.muscleLabel(it.muscleId) },
      showSemRow = nonRefScale != null,
    )
  }

  private fun formatPlotA1e(
    plotAnchor: Double?,
    a1eSi: Double?,
    curve: ExercisePredictionCurveData?,
    exDiff: ExerciseDiffItem?,
    unitSystem: UnitSystem,
  ): Pair<Double?, String?> {
    val speedPref = curve?.preferredSpeedUnit ?: exDiff?.preferredSpeedUnit
    if (curve != null && plotAnchor != null && plotAnchor > 0.0) {
      return when {
        curve.isEffectiveLoadBasis -> {
          val scalar = if (unitSystem == UnitSystem.IMPERIAL) SiConversions.kgToLb(plotAnchor) else plotAnchor
          scalar to "${formatDefaultCurveTick(scalar.toFloat())} eff ${UnitFormatters.weightUnitLabel(unitSystem)}"
        }
        curve.measurementProfile.anchorUnitClass == AnchorUnitClass.MASS_KG ->
          plotAnchor to UnitFormatters.formatAnchorValue(plotAnchor, curve.measurementProfile, curve.stationSnapshot.inputUnit, unitSystem, speedPref)
        a1eSi != null && a1eSi > 0.0 ->
          a1eSi to UnitFormatters.formatAnchorByUnitClass(a1eSi, curve.measurementProfile.anchorUnitClass, unitSystem, speedPref)
        else ->
          plotAnchor to UnitFormatters.formatAnchorValue(plotAnchor, curve.measurementProfile, curve.stationSnapshot.inputUnit, unitSystem, speedPref)
      }
    }
    if (a1eSi != null && a1eSi > 0.0) {
      val unitClass = curve?.measurementProfile?.anchorUnitClass ?: exDiff?.measurementProfile?.anchorUnitClass ?: AnchorUnitClass.MASS_KG
      val isEffBasis = curve?.isEffectiveLoadBasis ?: ((exDiff?.bodyweightFraction ?: 0.0) > 0.0 && unitClass == AnchorUnitClass.MASS_KG)
      if (isEffBasis) {
        val scalar = if (unitSystem == UnitSystem.IMPERIAL) SiConversions.kgToLb(a1eSi) else a1eSi
        return scalar to "${formatDefaultCurveTick(scalar.toFloat())} eff ${UnitFormatters.weightUnitLabel(unitSystem)}"
      }
      val inputUnit = curve?.stationSnapshot?.inputUnit ?: exDiff?.bestSetStationSnapshot?.inputUnit ?: InputUnit.LB
      if (unitClass == AnchorUnitClass.MASS_KG) {
        val scalar = SiConversions.siToInput(a1eSi, inputUnit)
        return scalar to UnitFormatters.formatInputValue(scalar, inputUnit)
      }
      return a1eSi to UnitFormatters.formatAnchorByUnitClass(a1eSi, unitClass, unitSystem, speedPref)
    }
    return null to null
  }

  private fun formatSignedPercentDelta(previous: Double, updated: Double): String? {
    if (abs(previous) <= 1e-6) return null
    val pct = ((updated - previous) / previous) * 100.0
    val sign = if (pct > 0.0) "+" else ""
    return String.format(Locale.US, "%s%.1f%%", sign, pct)
  }

  private fun toPlotY(rawY: Double, data: ExercisePredictionCurveData, unitSystem: UnitSystem): Float {
    val converted = when {
      data.isEffectiveLoadBasis -> if (unitSystem == UnitSystem.IMPERIAL) SiConversions.kgToLb(rawY) else rawY
      data.measurementProfile.anchorDimension == AnchorDimension.DISTANCE ->
        if (unitSystem == UnitSystem.IMPERIAL) SiConversions.metersToMiles(rawY) else SiConversions.metersToKm(rawY)
      else -> rawY
    }
    return converted.toFloat()
  }

  private data class XAxisSpec(
    val xMin: Float,
    val xMax: Float,
    val xUnitLabel: String,
    val xTicks: List<CurveAxisTick>,
    val toPlotX: (Double) -> Float,
  )

  private fun resolveXAxisSpec(data: ExercisePredictionCurveData, unitSystem: UnitSystem): XAxisSpec {
    val profile = data.measurementProfile
    if (data.isPowerLaw) {
      return when {
        ReactiveScaling.usesTenUnitBlocks(profile) && profile.reactiveDimension == ReactiveDimension.DURATION ->
          XAxisSpec(10f, 300f, "sec", TEN_UNIT_BLOCK_TICKS) { it.toFloat() }
        ReactiveScaling.usesTenUnitBlocks(profile) && profile.reactiveDimension == ReactiveDimension.DISTANCE ->
          XAxisSpec(10f, 300f, "m", TEN_UNIT_BLOCK_TICKS) { it.toFloat() }
        else -> XAxisSpec(1f, 30f, "reps", REP_TICKS) { it.toFloat() }
      }
    }
    return when (profile.reactiveDimension) {
      ReactiveDimension.DURATION -> {
        val useMinutes = data.xMax >= 120.0
        val scale = if (useMinutes) 1f / 60f else 1f
        val minPlot = (data.xMin * scale).toFloat()
        val maxPlot = (data.xMax * scale).toFloat().coerceAtLeast(minPlot + 1f)
        XAxisSpec(minPlot, maxPlot, if (useMinutes) "min" else "sec", buildLinearAxisTicks(minPlot, maxPlot)) { (it * scale).toFloat() }
      }
      ReactiveDimension.DISTANCE -> {
        val useLarge = data.xMax >= 1000.0
        val toX: (Double) -> Float = { meters ->
          when {
            useLarge && unitSystem == UnitSystem.IMPERIAL -> SiConversions.metersToMiles(meters).toFloat()
            useLarge -> SiConversions.metersToKm(meters).toFloat()
            unitSystem == UnitSystem.IMPERIAL -> SiConversions.metersToFeet(meters).toFloat()
            else -> meters.toFloat()
          }
        }
        val unit = if (useLarge) UnitFormatters.distanceUnitLabel(unitSystem) else UnitFormatters.shortDistanceUnitLabel(unitSystem)
        val minPlot = toX(data.xMin)
        val maxPlot = toX(data.xMax).coerceAtLeast(minPlot + 1f)
        XAxisSpec(minPlot, maxPlot, unit, buildLinearAxisTicks(minPlot, maxPlot), toX)
      }
      ReactiveDimension.CYCLES -> {
        val minPlot = data.xMin.toFloat()
        val maxPlot = data.xMax.toFloat().coerceAtLeast(minPlot + 1f)
        XAxisSpec(minPlot, maxPlot, "cyc", buildLinearAxisTicks(minPlot, maxPlot)) { it.toFloat() }
      }
      ReactiveDimension.REPS -> {
        val minPlot = data.xMin.toFloat().coerceAtLeast(1f)
        val maxPlot = data.xMax.toFloat().coerceAtLeast(minPlot + 1f)
        XAxisSpec(minPlot, maxPlot, "reps", buildLinearAxisTicks(minPlot, maxPlot)) { it.toFloat() }
      }
    }
  }

  private fun buildLinearAxisTicks(minVal: Float, maxVal: Float): List<CurveAxisTick> {
    val span = (maxVal - minVal).coerceAtLeast(1e-3f)
    val roughStep = (span / 4f).toDouble()
    val mag = 10.0.pow(floor(log10(roughStep)))
    val step = listOf(0.5, 1.0, 2.0, 2.5, 5.0, 10.0).map { it * mag }.firstOrNull { (span / it).toInt() in 3..6 }
      ?: (span / 4.0)
    val first = ceil((minVal / step) - 1e-6).toInt()
    val last = floor((maxVal / step) + 1e-6).toInt()
    val ticks = (first..last).map { idx ->
      val v = (idx * step).toFloat().let { if (abs(it) < 1e-5f) 0f else it }
      CurveAxisTick(v, formatDefaultCurveTick(v))
    }
    return if (ticks.size >= 2) ticks else listOf(CurveAxisTick(minVal, formatDefaultCurveTick(minVal)), CurveAxisTick(maxVal, formatDefaultCurveTick(maxVal)))
  }
}
