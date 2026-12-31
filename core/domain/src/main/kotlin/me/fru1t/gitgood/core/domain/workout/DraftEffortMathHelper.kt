package me.fru1t.gitgood.core.domain.workout

import java.util.UUID
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.PredictedSetTarget
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.prediction.PredictionMath

/**
 * Pure effort-slider cross-metric pinning math and working-set count scaling helpers
 * (`FIXED_3` vs `AUTO`) for active workout drafts.
 */
internal object DraftEffortMathHelper {

  private const val NEUTRAL_EFFORT: Int = EffortLevelSpec.NEUTRAL
  private const val DEFAULT_TARGET_REACTIVE: Int = 10

  fun applyDeloadToSetCount(
    baseCount: Int,
    deloadActive: Boolean,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int {
    val safeBase = baseCount.coerceAtLeast(1)
    return if (deloadActive) {
      max(1, (safeBase * (1.0 - config.deloadSetReductionFraction)).roundToInt())
    } else {
      safeBase
    }
  }

  fun resolveTargetWorkingSetCount(
    mode: DraftSetCountMode,
    effortSlider: Int,
    defaultWorkingSets: Int,
    deloadActive: Boolean,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int {
    val rawCount = when (mode) {
      DraftSetCountMode.FIXED_3 -> defaultWorkingSets.coerceAtLeast(1)
      DraftSetCountMode.AUTO -> when (EffortLevelSpec.clamp(effortSlider)) {
        in 0..1 -> 2
        in 2..4 -> 3
        else -> 4
      }
    }
    return applyDeloadToSetCount(rawCount, deloadActive, config)
  }

  /**
   * Recomputes an uncompleted working [DraftSet] for [newEffort] while respecting field-level pins:
   * - Both pinned: returns [set] untouched.
   * - Neither pinned: recomputes both anchor and reactive via [predictionEngine].
   * - Reactive pinned only: holds `plannedReactive` fixed and updates `plannedAnchor`.
   * - Anchor pinned only: holds `plannedAnchor` fixed and scales `plannedReactive` along `A(R)`.
   */
  fun recomputeSetForEffort(
    set: DraftSet,
    info: ExerciseWithActiveVersion,
    history: List<CommitSet>,
    exCalib: ExerciseCalibration?,
    scales: List<ExerciseMuscleScale>,
    muscleStrengthIndices: List<MuscleStrengthIndex>,
    freshness: Map<MajorMuscleGroup, Double>,
    intraFatigue: Double,
    newEffort: Int,
    deloadActive: Boolean,
    bwEffKg: Double?,
    predictionEngine: PredictionEngine,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): DraftSet {
    if (set.isCompleted || set.attributes.warmup) return set
    if (set.isAnchorPinned && set.isReactivePinned) return set

    val (defaultMin, defaultMax) = PredictionMath.defaultReactiveRange(info.activeVersion.measurementProfile)
    val effMin = if (set.isReactivePinned) {
      (set.plannedReactive ?: DEFAULT_TARGET_REACTIVE).coerceAtLeast(1)
    } else {
      (set.targetReactiveMin ?: defaultMin).coerceAtLeast(1)
    }
    val effMax = if (set.isReactivePinned) {
      effMin
    } else {
      (set.targetReactiveMax ?: defaultMax).coerceAtLeast(effMin)
    }

    val pred = predictionEngine.predictSetTargets(
      exercise = info.exercise,
      activeVersion = info.activeVersion,
      pinnedTupleKey = set.pinnedTupleKey,
      history = history,
      exerciseCalibration = exCalib,
      muscleScales = scales,
      muscleStrengthIndices = muscleStrengthIndices,
      muscleFreshness = freshness,
      intraSessionFatigue = intraFatigue,
      effortSlider = newEffort,
      deloadActive = deloadActive,
      targetReactiveMin = effMin,
      targetReactiveMax = effMax,
      stationSnapshot = set.stationSnapshot,
      bwEffKg = bwEffKg,
    )

    if (!set.isAnchorPinned && !set.isReactivePinned) {
      val nextReactive = pred.predictedReactive ?: set.plannedReactive
      return set.copy(
        plannedAnchor = pred.predictedAnchor ?: set.plannedAnchor,
        plannedReactive = nextReactive,
        plannedReactiveLeft = if (set.isUnilateralSplit) nextReactive else set.plannedReactiveLeft,
        plannedReactiveRight = if (set.isUnilateralSplit) nextReactive else set.plannedReactiveRight,
        predictionTier = pred.predictionTier,
      )
    }

    if (!set.isAnchorPinned && set.isReactivePinned) {
      val nextAnchor = when {
        pred.predictedAnchor != null -> pred.predictedAnchor
        pred.predictionTier == 0 -> set.plannedAnchor
        else -> scaleAnchorFallback(
          baseAnchor = set.basePlannedAnchor ?: set.plannedAnchor,
          newEffort = newEffort,
          station = set.stationSnapshot,
          config = config,
        )
      }
      return set.copy(
        plannedAnchor = nextAnchor,
        predictionTier = pred.predictionTier,
      )
    }

    // isAnchorPinned && !isReactivePinned: hold plannedAnchor strictly fixed and adjust plannedReactive.
    val nextReactive = computeReactiveForPinnedAnchor(
      set = set,
      info = info,
      exCalib = exCalib,
      pred = pred,
      freshness = freshness,
      intraFatigue = intraFatigue,
      newEffort = newEffort,
      deloadActive = deloadActive,
      bwEffKg = bwEffKg,
      config = config,
    )
    return set.copy(
      plannedReactive = nextReactive,
      plannedReactiveLeft = if (set.isUnilateralSplit) nextReactive else set.plannedReactiveLeft,
      plannedReactiveRight = if (set.isUnilateralSplit) nextReactive else set.plannedReactiveRight,
      predictionTier = pred.predictionTier,
    )
  }

  /**
   * Adjusts uncompleted working set count on [exAgg] when `isSetCountManuallyEdited == false`
   * and the exercise has 0 completed sets, never deleting completed, warmup, or pinned sets.
   */
  fun adjustWorkingSetCountForExercise(
    exAgg: DraftExerciseAggregate,
    desiredWorkingCount: Int,
    fallbackTarget: PredictedSetTarget,
  ): DraftExerciseAggregate {
    if (exAgg.exercise.isSetCountManuallyEdited) return exAgg
    if (exAgg.sets.any { it.isCompleted }) return exAgg

    val safeDesired = desiredWorkingCount.coerceAtLeast(1)
    val workingSets = exAgg.sets.filter { it.attributes.isWorkingSet }
    val diff = safeDesired - workingSets.size
    if (diff == 0) return exAgg

    if (diff > 0) {
      val templateSet = workingSets.lastOrNull()
      val anchor = fallbackTarget.predictedAnchor ?: templateSet?.plannedAnchor
      val reactive = fallbackTarget.predictedReactive ?: templateSet?.plannedReactive ?: DEFAULT_TARGET_REACTIVE
      val tier = if (fallbackTarget.predictionTier > 0) fallbackTarget.predictionTier else (templateSet?.predictionTier ?: 0)
      val startIndex = (exAgg.sets.maxOfOrNull { it.sequenceIndex } ?: -1) + 1
      val isUni = exAgg.exercise.stationSnapshot.loadMode == LoadMode.INDEPENDENT_PER_SIDE
      val extra = (0 until diff).map { offset ->
        DraftSet(
          id = "dset_${UUID.randomUUID()}",
          draftExerciseId = exAgg.exercise.id,
          sequenceIndex = startIndex + offset,
          exerciseVersionId = exAgg.exercise.exerciseVersionId,
          plannedAnchor = anchor,
          plannedReactive = reactive,
          isUnilateralSplit = isUni,
          plannedReactiveLeft = if (isUni) reactive else null,
          plannedReactiveRight = if (isUni) reactive else null,
          stationSnapshot = exAgg.exercise.stationSnapshot,
          targetZone = exAgg.exercise.targetZone,
          attributes = SetAttributes(),
          predictionTier = tier,
          targetReactiveMin = templateSet?.targetReactiveMin,
          targetReactiveMax = templateSet?.targetReactiveMax,
        )
      }
      return exAgg.copy(sets = exAgg.sets + extra)
    }

    val removableIds = exAgg.sets
      .asReversed()
      .asSequence()
      .filter { !it.isCompleted && it.attributes.isWorkingSet && !it.isAnchorPinned && !it.isReactivePinned }
      .take(-diff)
      .mapTo(HashSet()) { it.id }

    return if (removableIds.isEmpty()) {
      exAgg
    } else {
      exAgg.copy(sets = exAgg.sets.filterNot { it.id in removableIds })
    }
  }

  private fun scaleAnchorFallback(
    baseAnchor: Double?,
    newEffort: Int,
    station: StationSnapshot,
    config: XpEconomyConfig,
  ): Double? {
    if (baseAnchor == null || baseAnchor <= 0.0) return baseAnchor
    val ratio = (1.0 + PredictionMath.effortOverloadFraction(newEffort, config)) /
      (1.0 + PredictionMath.effortOverloadFraction(NEUTRAL_EFFORT, config))
    return PredictionMath.roundToIncrement(baseAnchor * ratio, station.incrementStep)
  }

  private fun computeReactiveForPinnedAnchor(
    set: DraftSet,
    info: ExerciseWithActiveVersion,
    exCalib: ExerciseCalibration?,
    pred: PredictedSetTarget,
    freshness: Map<MajorMuscleGroup, Double>,
    intraFatigue: Double,
    newEffort: Int,
    deloadActive: Boolean,
    bwEffKg: Double?,
    config: XpEconomyConfig,
  ): Int {
    val ke = PredictionMath.safeDecayExponent(exCalib?.ke ?: PredictionMath.DEFAULT_DECAY_KE)
    val baseR = (set.basePlannedReactive ?: set.plannedReactive ?: DEFAULT_TARGET_REACTIVE).coerceAtLeast(1)
    val maxR = max(PredictionMath.MAX_REACTIVE, baseR)
    val pinnedAnchor = set.plannedAnchor

    val profile = info.activeVersion.measurementProfile
    if (ReactiveScaling.bypassesRepPowerLaw(profile)) return baseR
    val unitClass = profile.anchorUnitClass
    val baseA1 = pred.estimated1RmSi
    if (pred.predictionTier == 0 && baseA1 == null) return baseR
    if (baseA1 != null && baseA1 > 0.0 && pinnedAnchor != null) {
      val pinnedEffSi = PredictionMath.rawAnchorToEffectiveSi(
        rawAnchor = pinnedAnchor,
        unitClass = unitClass,
        station = set.stationSnapshot,
        bodyweightFraction = info.exercise.bodyweightFraction,
        bwEffKg = bwEffKg,
      ).perSideEffectiveLoadSi
      if (pinnedEffSi > 0.0) {
        val effortFactor = 1.0 + PredictionMath.effortOverloadFraction(newEffort, config)
        val freshnessFactor = PredictionMath.freshnessMultiplier(
          info.activeVersion.majorSubregionRatios.primaryMuscles(),
          freshness,
        )
        val fatigueFactor = intraFatigue.coerceIn(config.intraSessionFatigueFloor, 1.0)
        val deloadFactor = if (deloadActive) (1.0 - config.deloadAnchorReductionFraction) else 1.0
        val adjustedA1 = baseA1 * effortFactor * freshnessFactor * fatigueFactor * deloadFactor
        val impliedBlocks = PredictionMath.impliedReactive(adjustedA1, ke, pinnedEffSi)
        if (!impliedBlocks.isFinite()) return maxR
        val rawVal = ReactiveScaling.blocksToRaw(impliedBlocks, profile)
        return PredictionMath.clampRawReactiveForProfile(rawVal, profile)
      }
    }

    val effortRatio = (1.0 + PredictionMath.effortOverloadFraction(newEffort, config)) /
      (1.0 + PredictionMath.effortOverloadFraction(NEUTRAL_EFFORT, config))
    val baseAnchor = set.basePlannedAnchor
    val anchorRatio = if (baseAnchor != null && pinnedAnchor != null && baseAnchor > 0.0 && pinnedAnchor > 0.0) {
      baseAnchor / pinnedAnchor
    } else {
      1.0
    }
    val implied = baseR * (anchorRatio * effortRatio).pow(1.0 / ke)
    return if (!implied.isFinite()) maxR else implied.roundToInt().coerceIn(1, maxR)
  }
}
