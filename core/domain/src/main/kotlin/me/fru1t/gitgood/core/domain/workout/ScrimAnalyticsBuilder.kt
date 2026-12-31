package me.fru1t.gitgood.core.domain.workout

import kotlin.math.min
import kotlin.math.pow
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseDetail
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.contracts.workout.RepMaxPrEntry
import me.fru1t.gitgood.core.contracts.workout.ScrimCalibrationCard
import me.fru1t.gitgood.core.contracts.workout.ScrimHistoryDay
import me.fru1t.gitgood.core.contracts.workout.ScrimHistorySetItem
import me.fru1t.gitgood.core.contracts.workout.ScrimProjectionPoint
import me.fru1t.gitgood.core.contracts.workout.ScrimVersionSummary
import me.fru1t.gitgood.core.contracts.workout.TrendPoint
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.prediction.PredictionMath

/** Pure analytics builder for View 8 Exercise Bottom Scrim curves, history, PRs, trends, and calibration. */
internal object ScrimAnalyticsBuilder {

  fun buildHistoryDays(
    commits: List<CommitAggregate>,
    exerciseId: String,
    pinnedTupleKey: String,
  ): List<ScrimHistoryDay> = commits
    .sortedWith(compareByDescending<CommitAggregate> { it.commit.localDate }.thenByDescending { it.commit.createdAtUtc })
    .mapNotNull { agg ->
      val matchingSets = agg.segments
        .flatMap { it.sections }
        .flatMap { it.exercises }
        .filter { it.exercise.exerciseId == exerciseId }
        .flatMap { it.sets }
        .filter { it.pinnedTupleKey == pinnedTupleKey }
        .sortedBy { it.sequenceIndex }
      if (matchingSets.isEmpty()) return@mapNotNull null
      ScrimHistoryDay(
        commitId = agg.commit.id,
        localDate = agg.commit.localDate,
        sets = matchingSets.map { s ->
          ScrimHistorySetItem(
            rawAnchor = s.rawAnchor,
            rawReactive = s.rawReactive,
            effectiveLoadSi = s.effectiveLoadSi,
            attributes = s.attributes,
            stationSnapshot = s.stationSnapshot,
            prFlags = s.prFlags,
          )
        },
      )
    }

  /** Builds rep-max PR table scoped to `(exerciseId, pinnedTupleKey)`, including exact `R > 30` PRs. */
  fun buildPrTable(
    commits: List<CommitAggregate>,
    exerciseId: String,
    pinnedTupleKey: String,
  ): List<RepMaxPrEntry> {
    val bestByReps = LinkedHashMap<Int, RepMaxPrEntry>()
    for (agg in commits) {
      val sets = agg.segments
        .flatMap { it.sections }
        .flatMap { it.exercises }
        .filter { it.exercise.exerciseId == exerciseId }
        .flatMap { exAgg -> if (exAgg.exercise.isCutShort) emptyList() else exAgg.sets }
        .filter { it.pinnedTupleKey == pinnedTupleKey && it.attributes.isEligibleForPr }

      for (s in sets) {
        val r = if (s.isUnilateralSplit && s.actualReactiveLeft != null && s.actualReactiveRight != null) {
          min(s.actualReactiveLeft!!, s.actualReactiveRight!!)
        } else {
          s.rawReactive
        }
        if (r <= 0) continue
        val current = bestByReps[r]
        if (current == null || s.effectiveLoadSi > current.effectiveLoadSi) {
          bestByReps[r] = RepMaxPrEntry(
            reactiveCount = r,
            bestAnchor = s.rawAnchor,
            effectiveLoadSi = s.effectiveLoadSi,
            achievedLocalDate = agg.commit.localDate,
            commitId = agg.commit.id,
          )
        }
      }
    }
    return bestByReps.values.sortedBy { it.reactiveCount }
  }

  fun buildTrends(
    historyDays: List<ScrimHistoryDay>,
    unitClass: AnchorUnitClass,
    ke: Double,
  ): Pair<List<TrendPoint>, List<TrendPoint>> {
    val safeKe = PredictionMath.safeDecayExponent(ke)
    val ascDays = historyDays.sortedBy { it.localDate }
    val est1Rm = ArrayList<TrendPoint>(ascDays.size)
    val volume = ArrayList<TrendPoint>(ascDays.size)

    for (day in ascDays) {
      val working = day.sets.filter { it.attributes.isWorkingSet && it.rawReactive > 0 }
      if (working.isEmpty()) continue
      val best1Rm = working
        .filter { it.rawReactive <= PredictionMath.MAX_REACTIVE && it.effectiveLoadSi > 0.0 }
        .maxOfOrNull {
          val perSideSi = it.effectiveLoadSi / it.stationSnapshot.loadMode.activeLimbDivisor
          perSideSi * it.rawReactive.toDouble().pow(safeKe)
        }
      if (best1Rm != null) est1Rm.add(TrendPoint(day.localDate, best1Rm))
      val vol = working.sumOf { s ->
        if (unitClass == AnchorUnitClass.MASS_KG) s.effectiveLoadSi * s.rawReactive else s.rawReactive.toDouble()
      }
      volume.add(TrendPoint(day.localDate, vol))
    }
    return est1Rm to volume
  }

  fun buildProjectionCurve(
    estimated1RmSi: Double?,
    ke: Double,
    detail: ExerciseDetail,
    station: StationSnapshot,
    bwEffKg: Double?,
  ): List<ScrimProjectionPoint> {
    if (estimated1RmSi == null || estimated1RmSi <= 0.0) return emptyList()
    val profile = detail.activeVersion.measurementProfile
    if (ReactiveScaling.bypassesRepPowerLaw(profile)) return emptyList()
    val unitClass = profile.anchorUnitClass
    return (PredictionMath.MIN_REACTIVE..PredictionMath.MAX_REACTIVE).map { r ->
      val rawR = ReactiveScaling.blocksToRaw(r.toDouble(), profile)
      val effSi = PredictionMath.anchorAtReactive(estimated1RmSi, ke, rawR, profile)
      val stationAnchor = PredictionMath.effectiveSiToStationAnchor(
        targetPerSideEffectiveSi = effSi,
        unitClass = unitClass,
        station = station,
        bodyweightFraction = detail.exercise.bodyweightFraction,
        bwEffKg = bwEffKg,
      )
      ScrimProjectionPoint(reactive = rawR, projectedAnchor = stationAnchor)
    }
  }

  fun buildCalibrationCard(
    detail: ExerciseDetail,
    pinnedTupleKey: String,
    calib: CalibrationSnapshot,
    tier: Int,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): ScrimCalibrationCard {
    val exCalib = calib.exerciseCalibrations.firstOrNull {
      it.exerciseId == detail.exercise.uuid && it.pinnedTupleKey == pinnedTupleKey
    }
    val scales = calib.muscleScales
      .filter { it.exerciseId == detail.exercise.uuid && it.pinnedTupleKey == pinnedTupleKey }
      .associate { it.muscleId to it.sem }
    val primarySem = detail.activeVersion.majorSubregionRatios.primaryMuscles().firstNotNullOfOrNull { scales[it] }
    val unitClass = detail.activeVersion.measurementProfile.anchorUnitClass
    val msiMap = LinkedHashMap<MajorMuscleGroup, Double>()
    for (m in detail.activeVersion.majorSubregionRatios.majorWeights.keys) {
      calib.muscleStrengthIndices.firstOrNull { it.muscleId == m && it.anchorUnitClass == unitClass }
        ?.msi?.let { msiMap[m] = it }
    }
    val sessions = exCalib?.sessionCount ?: 0
    val clampPct = if (sessions < config.calibrationInitialClampSessionCount) {
      config.calibrationInitialClamp
    } else {
      config.calibrationSteadyClamp
    }
    return ScrimCalibrationCard(
      primaryScaleSem = primarySem,
      muscleScales = scales,
      decaySlopeKe = exCalib?.ke,
      msiByMuscle = msiMap,
      predictionTier = tier,
      sessionCount = sessions,
      clampPct = clampPct,
    )
  }

  fun buildVersionHistory(detail: ExerciseDetail): List<ScrimVersionSummary> =
    detail.versions.sortedByDescending { it.versionNum }.map { v ->
      ScrimVersionSummary(v.id, v.versionNum, v.systemicCostFactor, v.majorSubregionRatios, v.measurementProfile, v.createdAtUtc)
    }

  fun buildTodaySetItems(
    exAgg: DraftExerciseAggregate,
    detail: ExerciseDetail,
    tupleHistory: List<CommitSet>,
    ke: Double,
    bwEffKg: Double?,
    chips: Map<String, LiveAdjustmentChip>,
  ): List<ActiveDraftSetItem> {
    val unitClass = detail.activeVersion.measurementProfile.anchorUnitClass
    val completedBefore = ArrayList<PrBaselineRecord>()
    return exAgg.sets.sortedBy { it.sequenceIndex }.map { dSet ->
      val anchor = if (dSet.isCompleted) (dSet.actualAnchor ?: dSet.plannedAnchor ?: 0.0) else (dSet.plannedAnchor ?: 0.0)
      val dual = WorkoutAnalyticsHelpers.resolveDualEffectiveLoadSi(
        rawAnchor = anchor,
        station = dSet.stationSnapshot,
        anchorUnitClass = unitClass,
        bodyweightFraction = detail.exercise.bodyweightFraction,
        bwEffKg = bwEffKg,
      )
      val effSi = dual.totalEffectiveLoadSi
      val baselines = PrEvaluationHelper.toHistoryBaselineRecords(tupleHistory) + completedBefore
      val prTypes = PrEvaluationHelper.evaluateDraftSetPrTypes(
        set = dSet,
        effectiveSi = effSi,
        anchorUnitClass = unitClass,
        bodyweightFraction = detail.exercise.bodyweightFraction,
        priorBaselines = baselines,
        ke = ke,
        isCutShort = exAgg.exercise.isCutShort,
      )
      if (dSet.isCompleted && dSet.attributes.isEligibleForPr && !exAgg.exercise.isCutShort) {
        val effR = if (dSet.isUnilateralSplit && dSet.actualReactiveLeft != null && dSet.actualReactiveRight != null) {
          min(dSet.actualReactiveLeft!!, dSet.actualReactiveRight!!)
        } else {
          dSet.actualReactive ?: 0
        }
        if (effR > 0) completedBefore.add(PrBaselineRecord(effSi, effR))
      }
      ActiveDraftSetItem(
        setId = dSet.id,
        draftExerciseId = dSet.draftExerciseId,
        exerciseId = detail.exercise.uuid,
        exerciseCanonicalName = detail.exercise.canonicalName,
        exerciseVersionId = dSet.exerciseVersionId,
        sequenceIndex = dSet.sequenceIndex,
        isCompleted = dSet.isCompleted,
        completedAtUtc = dSet.completedAtUtc,
        plannedAnchor = dSet.plannedAnchor,
        plannedReactive = dSet.plannedReactive,
        actualAnchor = dSet.actualAnchor,
        actualReactive = dSet.actualReactive,
        isUnilateralSplit = dSet.isUnilateralSplit,
        actualReactiveLeft = dSet.actualReactiveLeft,
        actualReactiveRight = dSet.actualReactiveRight,
        pinnedTupleKey = dSet.pinnedTupleKey,
        pinnedValues = dSet.pinnedValues,
        stationSnapshot = dSet.stationSnapshot,
        effectiveLoadPreviewSi = effSi,
        perSideEffectiveLoadPreviewSi = dual.perSideEffectiveLoadSi,
        targetZone = dSet.targetZone ?: exAgg.exercise.targetZone,
        largeIncrementStep = dSet.stationSnapshot.largeIncrementStep,
        attributes = dSet.attributes,
        autoFailureTriggered = dSet.autoFailureTriggered,
        wasSwapped = dSet.wasSwapped,
        prTypes = prTypes,
        isPrFlagged = prTypes.isNotEmpty(),
        predictionTier = dSet.predictionTier,
        liveAdjustmentChip = if (!dSet.isCompleted) chips[dSet.id] else null,
        isAnchorPinned = dSet.isAnchorPinned,
        isReactivePinned = dSet.isReactivePinned,
        plannedReactiveLeft = dSet.plannedReactiveLeft,
        plannedReactiveRight = dSet.plannedReactiveRight,
        targetReactiveMin = dSet.targetReactiveMin,
        targetReactiveMax = dSet.targetReactiveMax,
      )
    }
  }

  fun availableTuples(history: List<CommitSet>, todaySets: List<DraftSet>): List<String> {
    val set = LinkedHashSet<String>()
    set.add("")
    history.forEach { set.add(it.pinnedTupleKey) }
    todaySets.forEach { set.add(it.pinnedTupleKey) }
    return set.toList()
  }
}
