package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import kotlin.math.pow
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.ChartDataPoint
import me.fru1t.gitgood.core.contracts.datalab.DecayCurveData
import me.fru1t.gitgood.core.contracts.datalab.DecayScatterPoint
import me.fru1t.gitgood.core.contracts.datalab.HeroChartSeries
import me.fru1t.gitgood.core.contracts.datalab.PerExerciseAnalytics
import me.fru1t.gitgood.core.contracts.datalab.ReferenceContender
import me.fru1t.gitgood.core.contracts.datalab.SubRegionSetInput
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseDetail
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.ScrimProjectionPoint
import me.fru1t.gitgood.core.domain.workout.ScrimAnalyticsBuilder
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
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.prediction.PredictionMath

/** Hero chart, decay curve, sub-region input, per-exercise, and 13w contender helpers for `View 19`. */
internal object MuscleDeepDiveMetricsHelper {

  fun resolveHeroUnitClass(
    muscleId: MajorMuscleGroup,
    calib: CalibrationSnapshot,
    finalizedCommits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): AnchorUnitClass {
    if (muscleId != MajorMuscleGroup.CARDIO) return AnchorUnitClass.MASS_KG
    return calib.muscleStrengthIndices.firstOrNull { it.muscleId == muscleId }?.anchorUnitClass
      ?: finalizedCommits.asSequence()
        .flatMap { it.segments.asSequence() }
        .flatMap { it.sections.asSequence() }
        .flatMap { it.exercises.asSequence() }
        .mapNotNull {
          versionsById[it.exercise.exerciseVersionId]
            ?: exercisesById[it.exercise.exerciseId]?.activeVersion
        }
        .firstOrNull { MajorMuscleGroup.CARDIO in it.majorSubregionRatios.primaryMuscles() }
        ?.measurementProfile?.anchorUnitClass
      ?: AnchorUnitClass.SPEED_MPS
  }

  fun buildPerExerciseAnalytics(
    detail: ExerciseDetail,
    pinnedTupleKey: String?,
    finalizedCommits: List<CommitAggregate>,
    calib: CalibrationSnapshot,
  ): PerExerciseAnalytics {
    val exerciseId = detail.exercise.uuid
    val allExSets = finalizedCommits.flatMap { it.segments }
      .filter { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
      .flatMap { it.sections }.flatMap { it.exercises }
      .filter { it.exercise.exerciseId == exerciseId }
      .flatMap { it.sets }
    val availableTuples = ScrimAnalyticsBuilder.availableTuples(allExSets, emptyList())
    val selectedTuple = pinnedTupleKey?.takeIf { it in availableTuples } ?: availableTuples.firstOrNull() ?: ""
    val historyDays = ScrimAnalyticsBuilder.buildHistoryDays(finalizedCommits, exerciseId, selectedTuple)
    val prTable = ScrimAnalyticsBuilder.buildPrTable(finalizedCommits, exerciseId, selectedTuple)
    val ke = calib.exerciseCalibrations
      .firstOrNull { it.exerciseId == exerciseId && it.pinnedTupleKey == selectedTuple }
      ?.ke ?: PredictionMath.DEFAULT_DECAY_KE
    val (est1Rm, volume) = ScrimAnalyticsBuilder.buildTrends(
      historyDays, detail.activeVersion.measurementProfile.anchorUnitClass, ke,
    )
    return PerExerciseAnalytics(
      exercise = detail.exercise,
      activeVersion = detail.activeVersion,
      availablePinnedTuples = availableTuples,
      selectedPinnedTupleKey = selectedTuple,
      prTable = prTable,
      est1RmTrend = est1Rm.map { ChartDataPoint(it.localDate, it.value) },
      volumeTrend = volume.map { ChartDataPoint(it.localDate, it.value) },
      commitHistory = historyDays,
      versionHistory = ScrimAnalyticsBuilder.buildVersionHistory(detail),
      latestA1e = est1Rm.lastOrNull()?.value,
    )
  }

  fun buildHeroSeries(
    muscleId: MajorMuscleGroup,
    startDate: LocalDate,
    today: LocalDate,
    timeframe: ChartTimeframe,
    normalized: Boolean,
    snapshots: List<DerivedDailySnapshot>,
    commits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
    bwRecords: List<BodyweightRecord>,
  ): HeroChartSeries {
    val msi = CustomChartSeriesCalculator.computeSeriesPoints(
      ChartSeriesSpec(ChartMetric.MSI, ChartScopeType.MUSCLE, muscleId.name),
      startDate, today, normalized, snapshots, commits, versionsById, exercisesById, calib, bwRecords, emptyList(),
    )
    val cap = CustomChartSeriesCalculator.computeSeriesPoints(
      ChartSeriesSpec(ChartMetric.CAPACITY, ChartScopeType.MUSCLE, muscleId.name),
      startDate, today, normalized, snapshots, commits, versionsById, exercisesById, calib, bwRecords, emptyList(),
    )
    val vol = CustomChartSeriesCalculator.computeSeriesPoints(
      ChartSeriesSpec(ChartMetric.VOLUME, ChartScopeType.MUSCLE, muscleId.name),
      startDate, today, normalized, snapshots, commits, versionsById, exercisesById, calib, bwRecords, emptyList(),
    )
    val eff = commits
      .filter { !it.commit.localDate.isBefore(startDate) && !it.commit.localDate.isAfter(today) }
      .sortedBy { it.commit.localDate }
      .mapNotNull { agg ->
        val segs = agg.segments.filter { seg ->
          seg.segment.finalizationStatus == FinalizationStatus.FINALIZED &&
            seg.sections.flatMap { it.exercises }.any { ex ->
              val v = versionsById[ex.exercise.exerciseVersionId] ?: exercisesById[ex.exercise.exerciseId]?.activeVersion
              (v?.majorSubregionRatios?.majorWeights?.get(muscleId) ?: 0.0) > 0.0
            }
        }
        if (segs.isEmpty()) null else ChartDataPoint(agg.commit.localDate, segs.maxOf { it.segment.effortSlider }.toDouble())
      }
    val bw = CustomChartSeriesCalculator.computeSeriesPoints(
      ChartSeriesSpec(ChartMetric.BODYWEIGHT, ChartScopeType.ATHLETE),
      startDate, today, normalized, snapshots, commits, versionsById, exercisesById, calib, bwRecords, emptyList(),
    )
    return HeroChartSeries(timeframe, normalized, msi, cap, vol, eff, bw)
  }

  fun buildDecayCurve(
    refExerciseId: String?,
    msiVal: Double?,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    commits: List<CommitAggregate>,
    calib: CalibrationSnapshot,
    config: XpEconomyConfig,
  ): DecayCurveData {
    if (refExerciseId == null) return DecayCurveData()
    val profile = exercisesById[refExerciseId]?.activeVersion?.measurementProfile ?: MeasurementProfile.P01
    val bypassesPowerLaw = ReactiveScaling.bypassesRepPowerLaw(profile)
    val ke = calib.exerciseCalibrations.firstOrNull { it.exerciseId == refExerciseId && it.pinnedTupleKey == "" }?.ke
      ?: PredictionMath.DEFAULT_DECAY_KE
    val scatter = mutableListOf<DecayScatterPoint>()
    for (agg in commits) {
      for (seg in agg.segments) {
        if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        for (sec in seg.sections) {
          for (ex in sec.exercises) {
            if (ex.exercise.exerciseId != refExerciseId) continue
            for (s in ex.sets) {
              if (!s.attributes.isWorkingSet || s.rawReactive <= 0) continue
              scatter += DecayScatterPoint(
                reactive = s.rawReactive,
                anchorSi = s.perSideEffectiveLoadSi,
                localDate = agg.commit.localDate,
                excludedFromCurveFit = bypassesPowerLaw ||
                  ReactiveScaling.isReactiveInfinity(s.rawReactive, profile, config.maxEffectiveReps),
              )
            }
          }
        }
      }
    }
    if (bypassesPowerLaw) {
      return DecayCurveData(
        referenceExerciseId = refExerciseId,
        referenceExerciseName = exercisesById[refExerciseId]?.exercise?.canonicalName,
        a1e = msiVal,
        ke = ke,
        curvePoints = emptyList(),
        scatterPoints = scatter,
      )
    }
    val estimatedA1 = msiVal ?: scatter.filter { !it.excludedFromCurveFit && it.anchorSi > 0.0 }
      .maxOfOrNull {
        val blocks = ReactiveScaling.effectiveReactiveBlocks(it.reactive, profile) ?: 1.0
        it.anchorSi * blocks.pow(PredictionMath.safeDecayExponent(ke))
      }
    val curve = if (estimatedA1 != null && estimatedA1 > 0.0) {
      (PredictionMath.MIN_REACTIVE..PredictionMath.MAX_REACTIVE).map { r ->
        val rawR = ReactiveScaling.blocksToRaw(r.toDouble(), profile)
        ScrimProjectionPoint(rawR, PredictionMath.anchorAtReactive(estimatedA1, ke, rawR, profile))
      }
    } else {
      emptyList()
    }
    return DecayCurveData(
      referenceExerciseId = refExerciseId,
      referenceExerciseName = exercisesById[refExerciseId]?.exercise?.canonicalName,
      a1e = estimatedA1,
      ke = ke,
      curvePoints = curve,
      scatterPoints = scatter,
    )
  }

  fun buildSubRegionSetInputs(
    muscleId: MajorMuscleGroup,
    commits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
  ): List<SubRegionSetInput> = buildList {
    for (agg in commits) {
      for (seg in agg.segments) {
        if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        for (sec in seg.sections) {
          for (ex in sec.exercises) {
            val v = versionsById[ex.exercise.exerciseVersionId]
              ?: exercisesById[ex.exercise.exerciseId]?.activeVersion ?: continue
            if (muscleId !in v.majorSubregionRatios.majorWeights) continue
            val msi = calib.muscleStrengthIndices.firstOrNull {
              it.muscleId == muscleId && it.anchorUnitClass == v.measurementProfile.anchorUnitClass
            }?.msi
            for (s in ex.sets) {
              val sem = calib.muscleScales.firstOrNull {
                it.exerciseId == ex.exercise.exerciseId &&
                  it.pinnedTupleKey == s.pinnedTupleKey &&
                  it.muscleId == muscleId
              }?.sem
              val a1 = if (msi != null && sem != null) msi * sem else null
              add(SubRegionSetInput(agg.commit.localDate, s, v, a1))
            }
          }
        }
      }
    }
  }

  fun buildReferenceContenders(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
    today: LocalDate,
    commits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    currentRefId: String?,
    isManualOverride: Boolean,
    config: XpEconomyConfig,
  ): List<ReferenceContender> {
    val windowStart = today.minusDays(config.referenceRollingWindowDays.toLong())
    val sessionsByEx = LinkedHashMap<String, MutableSet<String>>()
    val setsByEx = LinkedHashMap<String, Int>()
    for (agg in commits) {
      if (agg.commit.localDate.isBefore(windowStart) || agg.commit.localDate.isAfter(today)) continue
      for (seg in agg.segments) {
        if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        for (sec in seg.sections) {
          for (ex in sec.exercises) {
            if (ex.exercise.isCutShort) continue
            val v = versionsById[ex.exercise.exerciseVersionId]
              ?: exercisesById[ex.exercise.exerciseId]?.activeVersion ?: continue
            if (v.measurementProfile.anchorUnitClass != unitClass) continue
            if (muscleId !in v.majorSubregionRatios.primaryMuscles()) continue
            val eligible = ex.sets.count {
              it.attributes.isEligibleForTopSetCalibration &&
                (it.perSideEffectiveLoadSi > 0.0 ||
                  (v.measurementProfile.anchorUnitClass != AnchorUnitClass.MASS_KG && it.rawAnchor > 0.0)) &&
                !ReactiveScaling.isReactiveInfinity(it.rawReactive, v.measurementProfile, config.maxEffectiveReps)
            }
            if (eligible <= 0) continue
            sessionsByEx.getOrPut(ex.exercise.exerciseId) { LinkedHashSet() }.add(seg.segment.id)
            setsByEx[ex.exercise.exerciseId] = (setsByEx[ex.exercise.exerciseId] ?: 0) + eligible
          }
        }
      }
    }
    return sessionsByEx.entries
      .sortedWith(
        compareByDescending<Map.Entry<String, MutableSet<String>>> { it.value.size }
          .thenByDescending { setsByEx[it.key] ?: 0 }
          .thenBy { it.key },
      )
      .map { (exId, segIds) ->
        ReferenceContender(
          muscleId = muscleId,
          anchorUnitClass = unitClass,
          exerciseId = exId,
          canonicalName = exercisesById[exId]?.exercise?.canonicalName ?: exId,
          qualifyingSessionCount = segIds.size,
          totalWorkingSets = setsByEx[exId] ?: 0,
          isCurrentReference = exId == currentRefId,
          isManualOverride = isManualOverride && exId == currentRefId,
          hysteresisMarginNeeded = config.referenceHysteresisMargin,
        )
      }
  }
}
