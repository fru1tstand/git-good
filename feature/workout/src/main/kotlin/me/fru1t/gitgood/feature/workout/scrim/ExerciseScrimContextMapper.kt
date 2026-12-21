package me.fru1t.gitgood.feature.workout.scrim

import java.util.Locale
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.contracts.workout.ScrimCalibrationCard
import me.fru1t.gitgood.core.contracts.workout.ScrimHistoryDay
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters

/** Pure mapper for View 8 lower-context analytics (PRs, history, trends, calibration, versions). */
internal object ExerciseScrimContextMapper {

  fun mapHistoryDays(
    history: List<ScrimHistoryDay>,
    reactiveDim: ReactiveDimension,
    unitSystem: UnitSystem,
  ): List<ScrimHistoryDayUi> = history.map { day ->
    ScrimHistoryDayUi(
      commitId = day.commitId,
      dateLabel = day.localDate.toString(),
      sets = day.sets.mapIndexed { idx, s ->
        val anchorStr = UnitFormatters.formatInputValue(s.rawAnchor, s.stationSnapshot.inputUnit)
        ScrimHistorySetUi(
          indexInDay = idx,
          summaryLabel = "$anchorStr × ${s.rawReactive} ${reactiveUnitShort(reactiveDim)}",
          effectiveLoadLabel = UnitFormatters.formatWeight(s.effectiveLoadSi, unitSystem),
          tagsLabel = buildTagsLabel(s.attributes, s.prFlags.hasAnyPr, wasSwapped = false),
          note = s.note,
        )
      },
    )
  }

  fun mapPrTable(
    context: ExerciseScrimContext,
    unitSystem: UnitSystem,
  ): List<ScrimPrRowUi> {
    val reactiveDim = context.activeVersion.measurementProfile.reactiveDimension
    return context.prTable.map { pr ->
      val suffix = if (pr.reactiveCount > 30) " (Exact)" else ""
      ScrimPrRowUi(
        label = "${pr.reactiveCount}${reactiveUnitShort(reactiveDim)}$suffix",
        bestAnchorLabel = UnitFormatters.formatInputValue(pr.bestAnchor, context.stationSnapshot.inputUnit),
        effectiveLoadLabel = UnitFormatters.formatWeight(pr.effectiveLoadSi, unitSystem),
        achievedDateLabel = pr.achievedLocalDate.toString(),
      )
    }
  }

  fun mapTrends(
    context: ExerciseScrimContext,
    unitSystem: UnitSystem,
  ): Pair<List<ScrimTrendRowUi>, List<ScrimTrendRowUi>> {
    val unitClass = context.activeVersion.measurementProfile.anchorUnitClass
    val reactiveDim = context.activeVersion.measurementProfile.reactiveDimension
    val est1Rm = context.est1RmTrend.map { pt ->
      ScrimTrendRowUi(
        dateLabel = pt.localDate.toString(),
        valueLabel = formatTrendScalar(pt.value, unitClass, unitSystem),
      )
    }
    val volume = context.volumeTrend.map { pt ->
      ScrimTrendRowUi(
        dateLabel = pt.localDate.toString(),
        valueLabel = if (unitClass == AnchorUnitClass.MASS_KG) {
          UnitFormatters.formatCompactMass(pt.value, unitSystem)
        } else {
          "${pt.value.roundToInt()} ${reactiveUnitShort(reactiveDim)}"
        },
      )
    }
    return est1Rm to volume
  }

  fun mapCalibrationCard(
    card: ScrimCalibrationCard,
    unitClass: AnchorUnitClass,
    unitSystem: UnitSystem,
  ): ScrimCalibrationUi {
    val semStr = card.primaryScaleSem?.let { String.format(Locale.US, "%.3f", it) } ?: "Cold"
    val scalesStr = if (card.muscleScales.isEmpty()) {
      "—"
    } else {
      card.muscleScales.entries.joinToString(", ") { (m, v) ->
        "${m.name}: ${String.format(Locale.US, "%.3f", v)}"
      }
    }
    val keStr = card.decaySlopeKe?.let { String.format(Locale.US, "%.3f", it) } ?: "Default"
    val msiStr = if (card.msiByMuscle.isEmpty()) {
      "—"
    } else {
      card.msiByMuscle.entries.joinToString(", ") { (m, v) ->
        "${m.name}: ${formatTrendScalar(v, unitClass, unitSystem)}"
      }
    }
    val clampPctInt = (card.clampPct * 100.0).roundToInt()
    return ScrimCalibrationUi(
      primarySemLabel = semStr,
      muscleScalesSummary = scalesStr,
      decayKeLabel = keStr,
      msiSummary = msiStr,
      tierLabel = "Tier ${card.predictionTier}",
      sessionCount = card.sessionCount,
      clampBandLabel = "±$clampPctInt%",
    )
  }

  fun mapVersions(context: ExerciseScrimContext): List<ScrimVersionUi> =
    context.versionHistory.map { ver ->
      val muscles = ver.majorSubregionRatios.majorWeights.entries
        .sortedByDescending { it.value }
        .joinToString(", ") { (m, w) -> "${m.name} (${String.format(Locale.US, "%.2f", w)})" }
      ScrimVersionUi(
        versionId = ver.versionId,
        versionNum = ver.versionNum,
        systemicCostFactor = ver.systemicCostFactor,
        muscleSummary = muscles,
        createdAtUtc = ver.createdAtUtc,
      )
    }

  fun mapProjection(
    context: ExerciseScrimContext,
    inputUnit: InputUnit,
  ): List<ScrimProjectionRowUi> = context.projectionCurvePoints.map { pt ->
    ScrimProjectionRowUi(
      reactive = pt.reactive,
      projectedAnchorLabel = UnitFormatters.formatInputValue(pt.projectedAnchor, inputUnit),
      projectedAnchorValue = pt.projectedAnchor,
    )
  }

  fun reactiveUnitShort(dim: ReactiveDimension): String = when (dim) {
    ReactiveDimension.REPS -> "reps"
    ReactiveDimension.DURATION -> "s"
    ReactiveDimension.DISTANCE -> "m"
    ReactiveDimension.CYCLES -> "cyc"
  }

  fun buildTagsLabel(
    attrs: SetAttributes,
    isPr: Boolean,
    wasSwapped: Boolean,
  ): String {
    val tags = buildList {
      if (attrs.warmup) add("[W]")
      if (attrs.dropSet) add("[D]")
      if (attrs.failure) add("[F]")
      if (attrs.finisher) add("[FIN]")
      if (attrs.restPause) add("[RP]")
      if (isPr) add("[PR]")
      if (wasSwapped) add("[SWAP]")
    }
    return tags.joinToString(" ")
  }

  private fun formatTrendScalar(
    valueSi: Double,
    unitClass: AnchorUnitClass,
    unitSystem: UnitSystem,
  ): String = when (unitClass) {
    AnchorUnitClass.MASS_KG -> UnitFormatters.formatWeight(valueSi, unitSystem)
    AnchorUnitClass.DISTANCE_M -> UnitFormatters.formatDistance(valueSi, unitSystem)
    AnchorUnitClass.DURATION_S -> UnitFormatters.formatDuration(valueSi.roundToInt())
    else -> String.format(Locale.US, "%.1f", valueSi)
  }
}
