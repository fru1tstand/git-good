package me.fru1t.gitgood.core.domain.finalization

import kotlin.math.pow
import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.debrief.DebriefCurvePoint
import me.fru1t.gitgood.core.contracts.debrief.ExerciseDiffItem
import me.fru1t.gitgood.core.contracts.debrief.ExercisePredictionCurveData
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseCalibrationDelta
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.engine.prediction.PredictionMath

/**
 * Pure JVM builder constructing [ExerciseDiffItem] and [ExercisePredictionCurveData]
 * for finalized Debrief exercises (`View 12`).
 */
internal object DebriefPredictionCurveBuilder {

  private const val MAX_PRIOR_HISTORY_POINTS = 8
  private const val CARDIO_X_SPAN_MULTIPLIER = 1.15

  fun buildExerciseDiffItem(
    exAgg: CommitExerciseAggregate,
    priorCommits: List<CommitAggregate>,
    segAgg: CommitSegmentAggregate,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    currentCalib: CalibrationSnapshot,
    bwEffKg: Double?,
  ): ExerciseDiffItem {
    val working = exAgg.sets.filter { it.attributes.isWorkingSet }
    val currentVol = working.sumOf { it.effectiveLoadSi * DebriefSnapshotBuilders.effectiveReactive(it) }
    val priorVol = priorFinalizedExercises(priorCommits, exAgg.exercise.exerciseId)
      .firstOrNull()
      ?.sets?.filter { it.attributes.isWorkingSet }
      ?.sumOf { it.effectiveLoadSi * DebriefSnapshotBuilders.effectiveReactive(it) }
    val deltaPct = priorVol?.takeIf { it > 0.0 }?.let { ((currentVol - it) / it) * 100.0 }
    val bestSet = working.maxByOrNull { it.effectiveLoadSi * DebriefSnapshotBuilders.effectiveReactive(it) }
    val version = versionsById[exAgg.exercise.exerciseVersionId]
      ?: exAgg.sets.firstOrNull()?.let { versionsById[it.exerciseVersionId] }
      ?: exercisesById[exAgg.exercise.exerciseId]?.activeVersion
    val exercise = exercisesById[exAgg.exercise.exerciseId]?.exercise
    val profile = version?.measurementProfile ?: MeasurementProfile.P01
    val bwFrac = exercise?.bodyweightFraction
      ?: bestSet?.stationSnapshot?.bodyweightFraction
      ?: exAgg.sets.firstOrNull()?.stationSnapshot?.bodyweightFraction
      ?: 0.0
    val repTuple = working.lastOrNull()?.pinnedTupleKey
    val calibDelta = segAgg.segment.frozenCalibrationDiff?.exerciseDeltas?.let { deltas ->
      deltas.firstOrNull { it.exerciseId == exAgg.exercise.exerciseId && (repTuple == null || it.pinnedTupleKey == repTuple) }
        ?: deltas.firstOrNull { it.exerciseId == exAgg.exercise.exerciseId }
    }
    return ExerciseDiffItem(
      exerciseId = exAgg.exercise.exerciseId,
      canonicalName = exAgg.exercise.canonicalNameSnapshot,
      currentVolumeSi = currentVol,
      baselineVolumeSi = priorVol,
      volumeDeltaPct = deltaPct,
      bestSetSummary = bestSet?.let { "${it.effectiveLoadSi} kg x ${DebriefSnapshotBuilders.effectiveReactive(it)}" },
      prTypes = working.flatMapTo(LinkedHashSet()) { it.prFlags.types },
      bestSetRawAnchor = bestSet?.rawAnchor,
      bestSetEffectiveLoadSi = bestSet?.effectiveLoadSi,
      bestSetReactive = bestSet?.let { DebriefSnapshotBuilders.effectiveReactive(it) },
      bestSetStationSnapshot = bestSet?.stationSnapshot,
      measurementProfile = profile,
      bodyweightFraction = bwFrac,
      predictionCurve = buildForExercise(exAgg, exercise, version, priorCommits, calibDelta, currentCalib, bwEffKg),
      preferredSpeedUnit = exercise?.preferredSpeedUnit,
    )
  }

  fun buildForExercise(
    exAgg: CommitExerciseAggregate,
    exercise: Exercise?,
    version: ExerciseVersion?,
    priorCommits: List<CommitAggregate>,
    calibDelta: ExerciseCalibrationDelta?,
    currentCalib: CalibrationSnapshot,
    bwEffKg: Double?,
  ): ExercisePredictionCurveData? {
    val working = exAgg.sets.filter { it.attributes.isWorkingSet && DebriefSnapshotBuilders.effectiveReactive(it) > 0 }
    if (working.isEmpty()) return null

    val station = working.last().stationSnapshot
    val smoothStation = station.copy(incrementStep = 0.0)
    val profile = version?.measurementProfile ?: MeasurementProfile.P01
    val bwFrac = exercise?.bodyweightFraction ?: station.bodyweightFraction
    val pinnedTuple = working.last().pinnedTupleKey
    val isPowerLaw = !ReactiveScaling.bypassesRepPowerLaw(profile)
    val isEffectiveLoadBasis = bwFrac > 0.0 && profile.anchorUnitClass == AnchorUnitClass.MASS_KG

    fun perSideSiToPlotAnchor(perSideSi: Double): Double = when {
      isEffectiveLoadBasis -> perSideSi * station.loadMode.activeLimbDivisor
      profile.anchorUnitClass == AnchorUnitClass.MASS_KG ->
        PredictionMath.effectiveSiToStationAnchor(perSideSi, AnchorUnitClass.MASS_KG, smoothStation, bwFrac, bwEffKg)
      else -> perSideSi.coerceAtLeast(0.0)
    }

    fun setToPlotAnchor(set: CommitSet): Double = when {
      isEffectiveLoadBasis -> set.effectiveLoadSi
      profile.anchorUnitClass == AnchorUnitClass.MASS_KG && set.stationSnapshot.inputUnit != station.inputUnit ->
        SiConversions.siToInput(SiConversions.inputToSi(set.rawAnchor, set.stationSnapshot.inputUnit), station.inputUnit)
      else -> set.rawAnchor
    }

    val updatedKe = calibDelta?.newKe
      ?: currentCalib.exerciseCalibrations.firstOrNull {
        it.exerciseId == exAgg.exercise.exerciseId && it.pinnedTupleKey == pinnedTuple
      }?.ke
      ?: CalibrationEngine.DEFAULT_CALIBRATION_KE
    val currentMsis = currentCalib.muscleStrengthIndices
      .filter { it.anchorUnitClass == profile.anchorUnitClass }
      .associate { it.muscleId to it.msi }
    val currentScalesA1eSi = currentCalib.muscleScales
      .filter { it.exerciseId == exAgg.exercise.exerciseId && it.pinnedTupleKey == pinnedTuple }
      .mapNotNull { scale -> currentMsis[scale.muscleId]?.let { msi -> scale.sem * msi } }
      .minOrNull()
    val bestWorkingSet = working.maxByOrNull { it.effectiveLoadSi * DebriefSnapshotBuilders.effectiveReactive(it) }
      ?: working.last()
    val updatedA1eSi = calibDelta?.newA1eSi
      ?: currentScalesA1eSi
      ?: computeImpliedBestA1eSi(bestWorkingSet, profile, isPowerLaw, updatedKe)

    val priorKe = calibDelta?.previousKe
    val priorMsisMap = calibDelta?.muscleScaleDeltas.orEmpty()
      .mapNotNull { d -> d.previousMsi?.let { d.muscleId to it } }
      .toMap()
    val priorA1eSi = if (priorKe == null) {
      null
    } else {
      calibDelta.previousA1eSi ?: calibDelta.muscleScaleDeltas.mapNotNull { d ->
        d.previousSem?.let { sem -> (priorMsisMap[d.muscleId] ?: currentMsis[d.muscleId])?.let { sem * it } }
      }.minOrNull()
    }

    val hasPriorBaseline = priorKe != null && priorA1eSi != null && priorA1eSi > 0.0
    val priorA1ePlotAnchor = priorA1eSi?.takeIf { hasPriorBaseline && it > 0.0 }?.let(::perSideSiToPlotAnchor)
    val updatedA1ePlotAnchor = updatedA1eSi?.takeIf { it > 0.0 }?.let(::perSideSiToPlotAnchor)

    val todaySetPoints = working.map { s ->
      DebriefCurvePoint(DebriefSnapshotBuilders.effectiveReactive(s).toDouble(), setToPlotAnchor(s))
    }
    val rawPriorSets = priorFinalizedExercises(priorCommits, exAgg.exercise.exerciseId)
      .flatMap { it.sets.asSequence() }
      .filter { it.pinnedTupleKey == pinnedTuple && it.attributes.isWorkingSet && DebriefSnapshotBuilders.effectiveReactive(it) > 0 }

    val xMin: Double
    val xMax: Double
    if (isPowerLaw) {
      xMin = ReactiveScaling.blocksToRaw(1.0, profile).toDouble()
      xMax = ReactiveScaling.blocksToRaw(ReactiveScaling.MAX_POWER_LAW_REACTIVE_BLOCKS.toDouble(), profile).toDouble()
    } else {
      xMin = 0.0
      val todayMaxR = todaySetPoints.maxOfOrNull { it.reactive } ?: 0.0
      val priorMaxR = rawPriorSets.take(MAX_PRIOR_HISTORY_POINTS)
        .maxOfOrNull { DebriefSnapshotBuilders.effectiveReactive(it).toDouble() } ?: 0.0
      xMax = maxOf(todayMaxR, priorMaxR, defaultCardioMinSpan(profile)) * CARDIO_X_SPAN_MULTIPLIER
    }

    val priorHistoryPoints = rawPriorSets
      .map { s -> DebriefCurvePoint(DebriefSnapshotBuilders.effectiveReactive(s).toDouble(), setToPlotAnchor(s)) }
      .filter { !isPowerLaw || it.reactive <= xMax }
      .take(MAX_PRIOR_HISTORY_POINTS)
      .toList()

    fun sampleCurve(a1eSi: Double, ke: Double): List<DebriefCurvePoint> =
      if (isPowerLaw) {
        (1..ReactiveScaling.MAX_POWER_LAW_REACTIVE_BLOCKS).map { block ->
          val rawR = ReactiveScaling.blocksToRaw(block.toDouble(), profile)
          DebriefCurvePoint(rawR.toDouble(), perSideSiToPlotAnchor(PredictionMath.anchorAtReactive(a1eSi, ke, rawR, profile)))
        }
      } else {
        val flatAnchor = perSideSiToPlotAnchor(a1eSi)
        listOf(DebriefCurvePoint(xMin, flatAnchor), DebriefCurvePoint(xMax, flatAnchor))
      }

    return ExercisePredictionCurveData(
      measurementProfile = profile,
      stationSnapshot = station,
      bodyweightFraction = bwFrac,
      isPowerLaw = isPowerLaw,
      isEffectiveLoadBasis = isEffectiveLoadBasis,
      hasPriorBaseline = hasPriorBaseline,
      priorA1eSi = priorA1eSi,
      updatedA1eSi = updatedA1eSi,
      priorA1ePlotAnchor = priorA1ePlotAnchor,
      updatedA1ePlotAnchor = updatedA1ePlotAnchor,
      priorKe = priorKe,
      updatedKe = updatedKe,
      priorCurvePoints = if (hasPriorBaseline) sampleCurve(priorA1eSi, priorKe) else emptyList(),
      updatedCurvePoints = updatedA1eSi?.takeIf { it > 0.0 }?.let { sampleCurve(it, updatedKe) }.orEmpty(),
      todaySetPoints = todaySetPoints,
      priorHistoryPoints = priorHistoryPoints,
      xMin = xMin,
      xMax = xMax,
      preferredSpeedUnit = exercise?.preferredSpeedUnit,
    )
  }

  private fun priorFinalizedExercises(
    priorCommits: List<CommitAggregate>,
    exerciseId: String,
  ): Sequence<CommitExerciseAggregate> = priorCommits
    .asSequence()
    .flatMap { it.segments.asSequence() }
    .filter { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
    .flatMap { it.sections.asSequence() }
    .flatMap { it.exercises.asSequence() }
    .filter { it.exercise.exerciseId == exerciseId }

  private fun computeImpliedBestA1eSi(
    bestWorkingSet: CommitSet,
    profile: MeasurementProfile,
    isPowerLaw: Boolean,
    updatedKe: Double,
  ): Double? {
    val perSideEffSi = if (profile.anchorUnitClass == AnchorUnitClass.MASS_KG) {
      bestWorkingSet.perSideEffectiveLoadSi
    } else {
      bestWorkingSet.rawAnchor.coerceAtLeast(0.0)
    }
    if (perSideEffSi <= 0.0) return null
    if (!isPowerLaw) return perSideEffSi
    val reactive = DebriefSnapshotBuilders.effectiveReactive(bestWorkingSet)
    val blocks = ReactiveScaling.effectiveReactiveBlocks(reactive, profile) ?: 1.0
    val safeKe = PredictionMath.safeDecayExponent(updatedKe)
    return perSideEffSi * blocks.pow(safeKe)
  }

  private fun defaultCardioMinSpan(profile: MeasurementProfile): Double = when {
    profile.isCycleConditioning -> 5.0
    profile.reactiveDimension == ReactiveDimension.DISTANCE -> 1000.0
    else -> 600.0
  }
}
