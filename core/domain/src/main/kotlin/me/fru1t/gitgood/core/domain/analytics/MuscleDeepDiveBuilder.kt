package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import kotlin.math.pow
import me.fru1t.gitgood.core.contracts.datalab.CalibrationInspectorState
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.ExerciseCalibrationInspectorRow
import me.fru1t.gitgood.core.contracts.datalab.ExerciseRotationSlice
import me.fru1t.gitgood.core.contracts.datalab.LrAsymmetrySummary
import me.fru1t.gitgood.core.contracts.datalab.MuscleDeepDiveState
import me.fru1t.gitgood.core.contracts.datalab.MuscleExerciseSummary
import me.fru1t.gitgood.core.contracts.datalab.PerExerciseAnalytics
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseDetail
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.prediction.PredictionMath

/** Pure builder for [MuscleDeepDiveState] and [PerExerciseAnalytics] (`View 19`). */
internal object MuscleDeepDiveBuilder {

  fun buildMuscleDeepDive(
    muscleId: MajorMuscleGroup,
    window: SubRegionWindow,
    normalized: Boolean,
    timeframe: ChartTimeframe,
    today: LocalDate,
    snapshots: List<DerivedDailySnapshot>,
    finalizedCommits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
    windows: List<RecoveryWindow>,
    bwRecords: List<BodyweightRecord>,
    prefs: UserPreferences,
    capacityEngine: CapacityEngine,
    config: XpEconomyConfig,
  ): MuscleDeepDiveState {
    val latestSnap = snapshots.filter { it.muscleId == muscleId }.maxByOrNull { it.localDate }
    val coldStartCount = AnalyticsSharedHelpers.buildColdStartSessionsByMuscle(
      finalizedCommits, versionsById, exercisesById, today,
    )[muscleId] ?: 0
    val activeInjury = windows.firstOrNull {
      it.type == RecoveryWindowType.INJURY && it.isActiveOn(today) && muscleId in it.targetMuscleIds
    }
    val cap42 = latestSnap?.capacity42d ?: 0.0
    val acute7 = latestSnap?.acute7d ?: 0.0
    val floorRatio = if (prefs.age != null || prefs.sex != null) {
      val floor = capacityEngine.computePopulationFloor(muscleId, prefs.age, prefs.sex, config)
      if (floor > 0.0) cap42 / floor else null
    } else {
      null
    }

    val startDate = CustomChartValidator.timeframeStart(timeframe, today)
    val heroSeries = MuscleDeepDiveMetricsHelper.buildHeroSeries(
      muscleId, startDate, today, timeframe, normalized, snapshots, finalizedCommits,
      versionsById, exercisesById, calib, bwRecords,
    )

    val unitClass = MuscleDeepDiveMetricsHelper.resolveHeroUnitClass(
      muscleId, calib, finalizedCommits, versionsById, exercisesById,
    )
    val msiEntry = calib.muscleStrengthIndices.firstOrNull {
      it.muscleId == muscleId && it.anchorUnitClass == unitClass
    }
    val contenders = MuscleDeepDiveMetricsHelper.buildReferenceContenders(
      muscleId, unitClass, today, finalizedCommits, versionsById, exercisesById,
      msiEntry?.referenceExerciseId, msiEntry?.isManualOverride == true, config,
    )
    val refExerciseId = msiEntry?.referenceExerciseId ?: contenders.firstOrNull()?.exerciseId
    val decayCurve = MuscleDeepDiveMetricsHelper.buildDecayCurve(
      refExerciseId, msiEntry?.msi, exercisesById, finalizedCommits, calib, config,
    )

    val subInputs = MuscleDeepDiveMetricsHelper.buildSubRegionSetInputs(
      muscleId, finalizedCommits, versionsById, exercisesById, calib,
    )
    val subRegionBalance = capacityEngine.computeSubRegionBalance(
      muscleId, subInputs, window, today, prefs.subRegionTargetSharesMap, config = config,
    )

    val windowStart = when (window) {
      SubRegionWindow.DAYS_7 -> today.minusDays(6)
      SubRegionWindow.DAYS_42 -> today.minusDays(41)
      SubRegionWindow.SEASON -> SeasonId.fromLocalDate(today).startLocalDate
    }

    return MuscleDeepDiveState(
      muscleId = muscleId,
      capacity42d = cap42,
      acute7d = acute7,
      freshness = latestSnap?.freshness ?: 0.0,
      neglectRatio = latestSnap?.neglectRatio ?: 0.0,
      neglectState = AnalyticsSharedHelpers.evaluateNeglectState(
        cap42, acute7, coldStartCount, activeInjury != null, config,
      ),
      coldStartSessionsCount = coldStartCount,
      isColdStart = coldStartCount < config.coldStartSessionThreshold,
      populationFloorRatio = floorRatio,
      activeInjuryWindow = activeInjury,
      heroSeries = heroSeries,
      decayCurve = decayCurve,
      subRegionBalance = subRegionBalance,
      top3ReferenceContenders = contenders.take(3),
      rotationMix = buildRotationMix(muscleId, windowStart, today, finalizedCommits, versionsById, exercisesById),
      lrAsymmetry = buildLrAsymmetry(muscleId, finalizedCommits, versionsById, exercisesById),
      densityTrend = CustomChartSeriesCalculator.computeSeriesPoints(
        ChartSeriesSpec(ChartMetric.DENSITY, ChartScopeType.MUSCLE, muscleId.name),
        startDate, today, normalized, snapshots, finalizedCommits, versionsById, exercisesById, calib, bwRecords, emptyList(),
      ),
      topExercises = buildTopExercises(muscleId, finalizedCommits, versionsById, exercisesById, calib),
      calibrationInspector = buildCalibrationInspector(muscleId, unitClass, msiEntry, exercisesById, calib, config),
      hasBodyweightRecords = bwRecords.isNotEmpty(),
    )
  }

  fun buildPerExerciseAnalytics(
    detail: ExerciseDetail,
    pinnedTupleKey: String?,
    finalizedCommits: List<CommitAggregate>,
    calib: CalibrationSnapshot,
  ): PerExerciseAnalytics = MuscleDeepDiveMetricsHelper.buildPerExerciseAnalytics(
    detail, pinnedTupleKey, finalizedCommits, calib,
  )

  private fun buildRotationMix(
    muscleId: MajorMuscleGroup,
    fromDate: LocalDate,
    toDate: LocalDate,
    commits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): List<ExerciseRotationSlice> {
    val stimByEx = LinkedHashMap<String, Double>()
    val names = LinkedHashMap<String, String>()
    for (agg in commits) {
      if (agg.commit.localDate.isBefore(fromDate) || agg.commit.localDate.isAfter(toDate)) continue
      for (seg in agg.segments) {
        if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        for (sec in seg.sections) {
          for (ex in sec.exercises) {
            val v = versionsById[ex.exercise.exerciseVersionId] ?: exercisesById[ex.exercise.exerciseId]?.activeVersion ?: continue
            val weight = v.majorSubregionRatios.majorWeights[muscleId] ?: 0.0
            if (weight <= 0.0) continue
            val stim = ex.sets.filter { it.attributes.isWorkingSet }.sumOf { it.setStimulus * weight }
            if (stim > 0.0) {
              stimByEx[ex.exercise.exerciseId] = (stimByEx[ex.exercise.exerciseId] ?: 0.0) + stim
              names[ex.exercise.exerciseId] = ex.exercise.canonicalNameSnapshot
            }
          }
        }
      }
    }
    val total = stimByEx.values.sum()
    if (total <= 0.0) return emptyList()
    return stimByEx.entries.sortedByDescending { it.value }.map { (exId, stim) ->
      ExerciseRotationSlice(exId, names[exId] ?: exId, stim / total, stim)
    }
  }

  private fun buildLrAsymmetry(
    muscleId: MajorMuscleGroup,
    commits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): LrAsymmetrySummary? {
    var count = 0
    var sumL = 0
    var sumR = 0
    var pctSum = 0.0
    for (agg in commits) {
      for (seg in agg.segments) {
        if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        for (sec in seg.sections) {
          for (ex in sec.exercises) {
            val v = versionsById[ex.exercise.exerciseVersionId] ?: exercisesById[ex.exercise.exerciseId]?.activeVersion ?: continue
            if (muscleId !in v.majorSubregionRatios.majorWeights) continue
            for (s in ex.sets) {
              val l = s.actualReactiveLeft
              val r = s.actualReactiveRight
              if (s.isUnilateralSplit && l != null && r != null && (l + r) > 0) {
                count += 1
                sumL += l
                sumR += r
                pctSum += ((l - r).toDouble() / ((l + r) / 2.0)) * 100.0
              }
            }
          }
        }
      }
    }
    return if (count == 0) null else LrAsymmetrySummary(count, sumL, sumR, pctSum / count)
  }

  private fun buildTopExercises(
    muscleId: MajorMuscleGroup,
    commits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
  ): List<MuscleExerciseSummary> {
    val sessions = LinkedHashMap<String, MutableSet<String>>()
    val names = LinkedHashMap<String, String>()
    val isPrim = LinkedHashMap<String, Boolean>()
    val bestA1 = LinkedHashMap<String, Double>()
    for (agg in commits) {
      for (seg in agg.segments) {
        if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        for (sec in seg.sections) {
          for (ex in sec.exercises) {
            val v = versionsById[ex.exercise.exerciseVersionId] ?: exercisesById[ex.exercise.exerciseId]?.activeVersion ?: continue
            if ((v.majorSubregionRatios.majorWeights[muscleId] ?: 0.0) <= 0.0) continue
            val id = ex.exercise.exerciseId
            sessions.getOrPut(id) { LinkedHashSet() }.add(seg.segment.id)
            names[id] = ex.exercise.canonicalNameSnapshot
            isPrim[id] = muscleId in v.majorSubregionRatios.primaryMuscles()
            val ke = calib.exerciseCalibrations.firstOrNull { it.exerciseId == id }?.ke ?: PredictionMath.DEFAULT_DECAY_KE
            val a1 = ex.sets
              .filter {
                it.attributes.isWorkingSet &&
                  it.rawReactive in 1..PredictionMath.MAX_REACTIVE &&
                  it.perSideEffectiveLoadSi > 0.0
              }
              .maxOfOrNull {
                it.perSideEffectiveLoadSi * it.rawReactive.toDouble().pow(PredictionMath.safeDecayExponent(ke))
              }
            if (a1 != null && a1 > (bestA1[id] ?: 0.0)) bestA1[id] = a1
          }
        }
      }
    }
    return sessions.entries.sortedByDescending { it.value.size }.map { (id, segs) ->
      MuscleExerciseSummary(id, names[id] ?: id, isPrim[id] == true, segs.size, bestA1[id])
    }
  }

  private fun buildCalibrationInspector(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
    msiEntry: MuscleStrengthIndex?,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
    config: XpEconomyConfig,
  ): CalibrationInspectorState {
    val rows = calib.muscleScales.filter { it.muscleId == muscleId }.map { scale ->
      val exCalib = calib.exerciseCalibrations.firstOrNull {
        it.exerciseId == scale.exerciseId && it.pinnedTupleKey == scale.pinnedTupleKey
      }
      val sessions = exCalib?.sessionCount ?: 0
      val clampPct = if (sessions < config.calibrationInitialClampSessionCount) {
        config.calibrationInitialClamp
      } else {
        config.calibrationSteadyClamp
      }
      ExerciseCalibrationInspectorRow(
        scale.exerciseId,
        exercisesById[scale.exerciseId]?.exercise?.canonicalName ?: scale.exerciseId,
        scale.pinnedTupleKey, scale.sem, exCalib?.ke, sessions, clampPct,
      )
    }
    return CalibrationInspectorState(
      muscleId = muscleId,
      anchorUnitClass = unitClass,
      msi = msiEntry?.msi,
      currentReferenceExerciseId = msiEntry?.referenceExerciseId,
      currentReferenceExerciseName = msiEntry?.referenceExerciseId?.let { exercisesById[it]?.exercise?.canonicalName },
      isManualOverride = msiEntry?.isManualOverride == true,
      exerciseParams = rows,
    )
  }
}
