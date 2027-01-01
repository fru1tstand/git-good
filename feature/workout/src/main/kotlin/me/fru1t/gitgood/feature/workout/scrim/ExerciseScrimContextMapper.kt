package me.fru1t.gitgood.feature.workout.scrim

import java.util.Locale
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.contracts.workout.ScrimCalibrationCard
import me.fru1t.gitgood.core.contracts.workout.ScrimHistoryDay
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters

/** Pure mapper for View 8 lower-context analytics (PRs, history, trends, calibration, versions). */
internal object ExerciseScrimContextMapper {

  fun mapHistoryDays(
    history: List<ScrimHistoryDay>,
    profile: MeasurementProfile,
    unitSystem: UnitSystem,
    preferredSpeedUnit: SpeedDisplayUnit? = null,
  ): List<ScrimHistoryDayUi> = history.map { day ->
    val reactiveDim = profile.reactiveDimension
    ScrimHistoryDayUi(
      commitId = day.commitId,
      dateLabel = day.localDate.toString(),
      sets = day.sets.mapIndexed { idx, s ->
        val anchorStr = UnitFormatters.formatAnchorValue(
          rawAnchor = s.rawAnchor,
          profile = profile,
          inputUnit = s.stationSnapshot.inputUnit,
          unitSystem = unitSystem,
          preferredSpeedUnit = preferredSpeedUnit,
        )
        val reactiveStr = if (reactiveDim == ReactiveDimension.DURATION) {
          UnitFormatters.formatDurationMmSs(s.rawReactive)
        } else {
          "${s.rawReactive} ${reactiveUnitShort(reactiveDim)}"
        }
        ScrimHistorySetUi(
          indexInDay = idx,
          summaryLabel = "$anchorStr × $reactiveStr",
          effectiveLoadLabel = UnitFormatters.formatWeight(s.effectiveLoadSi, unitSystem),
          tagsLabel = buildTagsLabel(s.attributes, s.prFlags.hasAnyPr, wasSwapped = false),
        )
      },
    )
  }

  fun mapPrTable(
    context: ExerciseScrimContext,
    unitSystem: UnitSystem,
  ): List<ScrimPrRowUi> {
    val profile = context.activeVersion.measurementProfile
    val reactiveDim = profile.reactiveDimension
    return context.prTable.map { pr ->
      val isInf = ReactiveScaling.isReactiveInfinity(pr.reactiveCount, profile)
      val suffix = if (isInf) " (Exact)" else ""
      val countLabel = if (reactiveDim == ReactiveDimension.DURATION) {
        "${UnitFormatters.formatDurationMmSs(pr.reactiveCount)}$suffix"
      } else {
        "${pr.reactiveCount}${reactiveUnitShort(reactiveDim)}$suffix"
      }
      ScrimPrRowUi(
        label = countLabel,
        bestAnchorLabel = UnitFormatters.formatAnchorValue(
          rawAnchor = pr.bestAnchor,
          profile = profile,
          inputUnit = context.stationSnapshot.inputUnit,
          unitSystem = unitSystem,
          preferredSpeedUnit = context.preferredSpeedUnit,
        ),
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
        valueLabel = UnitFormatters.formatAnchorByUnitClass(
          pt.value,
          unitClass,
          unitSystem,
          preferredSpeedUnit = context.preferredSpeedUnit,
        ),
      )
    }
    val volume = context.volumeTrend.map { pt ->
      ScrimTrendRowUi(
        dateLabel = pt.localDate.toString(),
        valueLabel = when {
          unitClass == AnchorUnitClass.MASS_KG -> UnitFormatters.formatCompactMass(pt.value, unitSystem)
          reactiveDim == ReactiveDimension.DURATION -> UnitFormatters.formatDurationMmSs(pt.value.roundToInt())
          else -> "${pt.value.roundToInt()} ${reactiveUnitShort(reactiveDim)}"
        },
      )
    }
    return est1Rm to volume
  }

  fun mapCalibrationCard(
    card: ScrimCalibrationCard,
    unitClass: AnchorUnitClass,
    unitSystem: UnitSystem,
    preferredSpeedUnit: SpeedDisplayUnit? = null,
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
        "${m.name}: ${UnitFormatters.formatAnchorByUnitClass(v, unitClass, unitSystem, preferredSpeedUnit)}"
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
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  ): List<ScrimProjectionRowUi> {
    val profile = context.activeVersion.measurementProfile
    return context.projectionCurvePoints.map { pt ->
      ScrimProjectionRowUi(
        reactive = pt.reactive,
        projectedAnchorLabel = UnitFormatters.formatAnchorValue(
          rawAnchor = pt.projectedAnchor,
          profile = profile,
          inputUnit = inputUnit,
          unitSystem = unitSystem,
          preferredSpeedUnit = context.preferredSpeedUnit,
        ),
        projectedAnchorValue = pt.projectedAnchor,
      )
    }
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
}
