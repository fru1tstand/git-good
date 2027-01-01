package me.fru1t.gitgood.feature.datalab.deepdive

import java.util.Locale
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.datalab.ChartDataPoint
import me.fru1t.gitgood.core.contracts.datalab.PerExerciseAnalytics
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.displayLabel

/** Per-exercise mapping and unit-aware formatting helpers for `View 19`. */
internal object MuscleDeepDiveExerciseMapper {

  fun mapPerExercise(
    detail: PerExerciseAnalytics,
    unitSystem: UnitSystem,
    calibrationRow: CalibrationRowUi?,
  ): PerExerciseDetailUi {
    val profile = detail.activeVersion.measurementProfile
    val unitClass = profile.anchorUnitClass
    val equipmentType = detail.exercise.equipmentType
    val preferredSpeedUnit = detail.exercise.preferredSpeedUnit
    return PerExerciseDetailUi(
      exerciseId = detail.exercise.uuid,
      canonicalName = detail.exercise.canonicalName,
      metadataLabel = "${detail.exercise.movementVerb.name} • ${equipmentType.displayLabel()}",
      latestA1eLabel = detail.latestA1e?.let { formatAnchor(it, unitClass, unitSystem, preferredSpeedUnit) },
      availablePinnedTuples = detail.availablePinnedTuples.ifEmpty { listOf("") },
      selectedPinnedTupleKey = detail.selectedPinnedTupleKey,
      prTable = detail.prTable.map { pr ->
        PerExercisePrRowUi(
          repLabel = formatReactivePrLabel(pr.reactiveCount, profile, unitSystem),
          bestAnchorLabel = formatAnchor(pr.bestAnchor, unitClass, unitSystem, preferredSpeedUnit),
          effectiveLoadLabel = if (unitClass == AnchorUnitClass.MASS_KG) {
            UnitFormatters.formatWeight(pr.effectiveLoadSi, unitSystem)
          } else {
            ""
          },
          dateLabel = pr.achievedLocalDate.toString(),
        )
      },
      est1RmTrend = mapSeries(detail.est1RmTrend) { formatAnchor(it, unitClass, unitSystem, preferredSpeedUnit) },
      volumeTrend = mapSeries(detail.volumeTrend) { UnitFormatters.formatCompactMass(it, unitSystem) },
      commitHistory = detail.commitHistory.map { day ->
        val summary = day.sets.joinToString(", ") { s ->
          val anchorPart = if (unitClass == AnchorUnitClass.MASS_KG) {
            UnitFormatters.formatWeight(s.effectiveLoadSi, unitSystem)
          } else {
            UnitFormatters.formatAnchorValue(
              rawAnchor = s.rawAnchor,
              profile = profile,
              inputUnit = s.stationSnapshot.inputUnit,
              unitSystem = unitSystem,
              preferredSpeedUnit = preferredSpeedUnit,
            )
          }
          val reactivePart = if (profile.reactiveDimension == ReactiveDimension.REPS) {
            "${s.rawReactive}"
          } else {
            UnitFormatters.formatReactiveValue(
              rawReactive = s.rawReactive,
              dimension = profile.reactiveDimension,
              unitSystem = unitSystem,
              isShortDistance = profile.id == "P03",
            )
          }
          "$anchorPart×$reactivePart"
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

  private fun formatReactivePrLabel(
    reactiveCount: Int,
    profile: MeasurementProfile,
    unitSystem: UnitSystem,
  ): String = when (profile.reactiveDimension) {
    ReactiveDimension.REPS -> "${reactiveCount}RM"
    ReactiveDimension.DURATION -> UnitFormatters.formatDurationMmSs(reactiveCount)
    ReactiveDimension.DISTANCE ->
      if (profile.id == "P03") {
        UnitFormatters.formatShortDistance(reactiveCount.toDouble(), unitSystem)
      } else {
        UnitFormatters.formatDistance(reactiveCount.toDouble(), unitSystem)
      }
    ReactiveDimension.CYCLES -> "$reactiveCount cyc"
  }

  fun formatAnchor(
    value: Double,
    unitClass: AnchorUnitClass,
    unitSystem: UnitSystem,
    preferredSpeedUnit: SpeedDisplayUnit? = null,
  ): String = UnitFormatters.formatAnchorByUnitClass(
    valueSi = value,
    unitClass = unitClass,
    unitSystem = unitSystem,
    preferredSpeedUnit = preferredSpeedUnit,
  )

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
