package me.fru1t.gitgood.engine.xp.bucketa

import me.fru1t.gitgood.core.contracts.character.DaySegmentXpInput
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Stateful single-day accumulator aggregating Working-Set Base XP, Exercise Outcome Bonuses,
 * PR Crits (capped per exercise per `localDate`), and Capacity High Crits (capped per muscle per
 * `localDate`) across all finalized segments on one calendar day.
 */
internal class DayBucketAAccumulator(
  private val config: XpEconomyConfig,
  private val dampenerContext: CapacityHighDampenerContext,
) {
  val baseSetXpRaw = MajorMuscleGroup.entries.associateWith { 0.0 }.toMutableMap()
  val outcomeBonusXpRaw = MajorMuscleGroup.entries.associateWith { 0.0 }.toMutableMap()
  val prCritXpRaw = MajorMuscleGroup.entries.associateWith { 0.0 }.toMutableMap()
  val capacityHighCritXpRaw = MajorMuscleGroup.entries.associateWith { 0.0 }.toMutableMap()

  val prCritExercisesAwarded = mutableSetOf<String>()
  val capacityHighMusclesAwarded = mutableSetOf<MajorMuscleGroup>()

  private val prCritCountByExercise = mutableMapOf<String, Int>()
  private val capacityHighCountByMuscle = mutableMapOf<MajorMuscleGroup, Int>()
  private var failedExerciseCount = 0

  fun accumulateSegment(segmentInput: DaySegmentXpInput) {
    for (exercise in segmentInput.exercises) {
      accumulateExercise(segmentInput, exercise)
    }
    for (muscle in segmentInput.capacityHighMuscles) {
      accumulateCapacityHighCrit(muscle)
    }
  }

  private fun accumulateExercise(
    segmentInput: DaySegmentXpInput,
    exercise: CommitExercise,
  ) {
    val sets = segmentInput.setsByExerciseId[exercise.id].orEmpty()
    val workingSets = sets.filter(::isEffectiveWorkingSet)

    var exerciseStimulus = 0.0
    for (set in workingSets) {
      exerciseStimulus += set.setStimulus
      val weights = resolveWeightsForSet(segmentInput, exercise, set)
      creditBaseWorkingSet(set.setStimulus, weights)
    }

    val exerciseWeights = resolveWeightsForExercise(segmentInput, exercise, workingSets)
    if (exerciseStimulus > 0.0 && exerciseWeights.isNotEmpty()) {
      val outcomeBonus = computeExerciseOutcomeBonus(exercise, workingSets, exerciseStimulus)
      if (outcomeBonus > 0.0) {
        distributeProportionally(outcomeBonusXpRaw, outcomeBonus, exerciseWeights)
      }
    }

    if (exerciseWeights.isNotEmpty()) {
      accumulatePrCrits(exercise.exerciseId, workingSets, exerciseWeights)
    }
  }

  private fun creditBaseWorkingSet(
    setStimulus: Double,
    weights: Map<MajorMuscleGroup, Double>,
  ) {
    for ((muscle, weight) in weights) {
      if (weight > 0.0) {
        baseSetXpRaw[muscle] =
          baseSetXpRaw.getValue(muscle) + config.baseStimulusXpPerUnit * setStimulus * weight
      }
    }
  }

  private fun computeExerciseOutcomeBonus(
    exercise: CommitExercise,
    workingSets: List<CommitSet>,
    exerciseStimulus: Double,
  ): Double {
    val sExNorm = minOf(
      exerciseStimulus / config.exerciseOutcomeStimulusDivisor,
      config.exerciseOutcomeStimulusCap,
    )
    val hasFailure = workingSets.any { it.attributes.failure }
    return if (hasFailure) {
      failedExerciseCount += 1
      val rate = if (failedExerciseCount == 1) {
        config.exerciseFailureFirstBonusXp
      } else {
        config.exerciseFailureSubsequentBonusXp
      }
      rate * sExNorm
    } else if (!exercise.isCutShort) {
      config.exerciseSuccessBonusXp * sExNorm
    } else {
      0.0
    }
  }

  private fun accumulatePrCrits(
    exerciseId: String,
    workingSets: List<CommitSet>,
    exerciseWeights: Map<MajorMuscleGroup, Double>,
  ) {
    val prSetsCount = workingSets.count { it.attributes.isEligibleForPr && it.prFlags.hasAnyPr }
    if (prSetsCount <= 0) return

    val used = prCritCountByExercise[exerciseId] ?: 0
    val remaining = (config.maxPrCritsPerExercisePerDay - used).coerceAtLeast(0)
    val awarded = minOf(prSetsCount, remaining)
    if (awarded <= 0) return

    prCritCountByExercise[exerciseId] = used + awarded
    prCritExercisesAwarded += exerciseId
    val totalPrXp = config.prCritXp.toDouble() * awarded
    distributeProportionally(prCritXpRaw, totalPrXp, exerciseWeights)
  }

  private fun accumulateCapacityHighCrit(muscle: MajorMuscleGroup) {
    val used = capacityHighCountByMuscle[muscle] ?: 0
    if (used >= config.maxCapacityHighCritsPerMusclePerDay) return

    capacityHighCountByMuscle[muscle] = used + 1
    capacityHighMusclesAwarded += muscle

    val coldStart = BucketACalculator.computeColdStartFactor(
      dampenerContext.qualifyingSessionsByMuscle[muscle],
      config,
    )
    val layoff = BucketACalculator.computeLayoffRampFactor(dampenerContext.layoffReentryDay, config)
    val xp = config.capacityHighCritXp.toDouble() * coldStart * layoff
    capacityHighCritXpRaw[muscle] = capacityHighCritXpRaw.getValue(muscle) + xp
  }

  private fun isEffectiveWorkingSet(set: CommitSet): Boolean =
    !set.attributes.warmup && set.rawReactive > 0 && set.setStimulus > 0.0

  private fun resolveWeightsForSet(
    segmentInput: DaySegmentXpInput,
    exercise: CommitExercise,
    set: CommitSet,
  ): Map<MajorMuscleGroup, Double> {
    val version = segmentInput.versionsById[set.exerciseVersionId]
      ?: segmentInput.versionsById[exercise.exerciseVersionId]
    return version?.majorSubregionRatios?.majorWeights.orEmpty()
  }

  private fun resolveWeightsForExercise(
    segmentInput: DaySegmentXpInput,
    exercise: CommitExercise,
    workingSets: List<CommitSet>,
  ): Map<MajorMuscleGroup, Double> {
    val version = segmentInput.versionsById[exercise.exerciseVersionId]
      ?: workingSets.firstNotNullOfOrNull { segmentInput.versionsById[it.exerciseVersionId] }
    return version?.majorSubregionRatios?.majorWeights.orEmpty()
  }

  private fun distributeProportionally(
    target: MutableMap<MajorMuscleGroup, Double>,
    amount: Double,
    weights: Map<MajorMuscleGroup, Double>,
  ) {
    val weightSum = weights.values.filter { it > 0.0 }.sum()
    if (weightSum <= 0.0) return
    for ((muscle, weight) in weights) {
      if (weight > 0.0) {
        target[muscle] = target.getValue(muscle) + amount * (weight / weightSum)
      }
    }
  }
}
