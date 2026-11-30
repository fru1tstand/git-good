package me.fru1t.gitgood.feature.datalab.deepdive

import java.util.Locale
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.datalab.ChartDataPoint
import me.fru1t.gitgood.core.contracts.datalab.PerExerciseAnalytics
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters

/** Per-exercise mapping and unit-aware formatting helpers for `View 19`. */
internal object MuscleDeepDiveExerciseMapper {

  fun mapPerExercise(
    detail: PerExerciseAnalytics,
    unitSystem: UnitSystem,
    calibrationRow: CalibrationRowUi?,
  ): PerExerciseDetailUi {
    val unitClass = detail.activeVersion.measurementProfile.anchorUnitClass
    return PerExerciseDetailUi(
      exerciseId = detail.exercise.uuid,
      canonicalName = detail.exercise.canonicalName,
      metadataLabel = "${detail.exercise.movementVerb.name} • ${detail.exercise.equipmentType.name}",
      latestA1eLabel = detail.latestA1e?.let { formatAnchor(it, unitClass, unitSystem) },
      availablePinnedTuples = detail.availablePinnedTuples.ifEmpty { listOf("") },
      selectedPinnedTupleKey = detail.selectedPinnedTupleKey,
      prTable = detail.prTable.map { pr ->
        PerExercisePrRowUi(
          repLabel = "${pr.reactiveCount}RM",
          bestAnchorLabel = formatAnchor(pr.bestAnchor, unitClass, unitSystem),
          effectiveLoadLabel = UnitFormatters.formatWeight(pr.effectiveLoadSi, unitSystem),
          dateLabel = pr.achievedLocalDate.toString(),
        )
      },
      est1RmTrend = mapSeries(detail.est1RmTrend) { formatAnchor(it, unitClass, unitSystem) },
      volumeTrend = mapSeries(detail.volumeTrend) { UnitFormatters.formatCompactMass(it, unitSystem) },
      commitHistory = detail.commitHistory.map { day ->
        val summary = day.sets.joinToString(", ") { s ->
          "${UnitFormatters.formatWeight(s.effectiveLoadSi, unitSystem)}×${s.rawReactive}"
        }
        PerExerciseHistoryDayUi(
          commitId = day.commitId,
          dateLabel = day.localDate.toString(),
          setsSummary = summary.ifEmpty { "No sets" },
        )
      },
      versionHistory = detail.versionHistory.map { v ->
        val ratios = v.majorSubregionRatios.majorWeights.entries
          .sortedByDescending { it.value }
          .joinToString(", ") { (m, w) -> "${m.name}:${formatDecimal(w, 2)}" }
        PerExerciseVersionUi(
          versionNum = v.versionNum,
          systemicCostLabel = "Cost ${formatDecimal(v.systemicCostFactor, 2)}",
          ratiosSummary = ratios,
        )
      },
      calibrationRow = calibrationRow,
    )
  }

  fun filterExercises(
    options: List<ExerciseSearchOptionUi>,
    query: String,
  ): List<ExerciseSearchOptionUi> {
    val trimmed = query.trim().lowercase(Locale.US)
    if (trimmed.isEmpty()) return options
    return options.filter { it.canonicalName.lowercase(Locale.US).contains(trimmed) }
  }

  fun mapSeries(
    points: List<ChartDataPoint>,
    formatter: (Double) -> String,
  ): List<HeroSeriesPointUi> = points.map { pt ->
    HeroSeriesPointUi(dateLabel = pt.localDate.toString(), valueLabel = formatter(pt.value))
  }

  fun formatSeriesVal(
    value: Double,
    normalized: Boolean,
    unitClass: AnchorUnitClass,
    unitSystem: UnitSystem,
  ): String = if (normalized) formatDecimal(value, 2) else formatAnchor(value, unitClass, unitSystem)

  fun formatAnchor(
    value: Double,
    unitClass: AnchorUnitClass,
    unitSystem: UnitSystem,
  ): String = when (unitClass) {
    AnchorUnitClass.MASS_KG -> UnitFormatters.formatWeight(value, unitSystem)
    AnchorUnitClass.DURATION_S -> UnitFormatters.formatDuration(value.roundToInt())
    AnchorUnitClass.DISTANCE_M -> UnitFormatters.formatDistance(value, unitSystem)
    AnchorUnitClass.PRESSURE_PSI -> "${formatDecimal(value, 1)} psi"
    AnchorUnitClass.MACHINE_LEVEL -> "Lv ${formatDecimal(value, 1)}"
    AnchorUnitClass.REPS_COUNT -> "${value.roundToInt()} reps"
    AnchorUnitClass.SPEED_MPS -> "${formatDecimal(value, 2)} m/s"
    AnchorUnitClass.INCLINE_PCT -> "${formatDecimal(value, 1)}%"
  }

  fun formatDensity(
    valueKgPerMin: Double,
    normalized: Boolean,
    unitSystem: UnitSystem,
  ): String {
    if (normalized) return formatDecimal(valueKgPerMin, 2)
    val localized = when (unitSystem) {
      UnitSystem.IMPERIAL -> SiConversions.kgToLb(valueKgPerMin)
      UnitSystem.METRIC -> valueKgPerMin
    }
    return "${formatDecimal(localized, 1)} ${UnitFormatters.weightUnitLabel(unitSystem)}/min"
  }

  fun formatDecimal(value: Double, decimals: Int): String {
    if (!value.isFinite()) return "0"
    val formatted = String.format(Locale.US, "%.${decimals}f", value)
    return if (decimals > 0) formatted.trimEnd('0').trimEnd('.') else formatted
  }
}
