package me.fru1t.gitgood.engine.xp.bucketa

import me.fru1t.gitgood.core.contracts.character.DaySegmentXpInput
import me.fru1t.gitgood.core.contracts.character.MultiplierInputs
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Pure calculator for Bucket A (Workout Effort XP) across all finalized segments sharing a
 * `localDate` (`v1 XP_ECONOMY.md` §§1, 4, 5, 7 #8, #12, #13).
 */
object BucketACalculator {

  /**
   * Computes day-level Bucket A XP and exact per-muscle allocations with zero Athlete/Muscle
   * integer rounding drift.
   */
  fun computeDayBucketA(
    daySegments: List<DaySegmentXpInput>,
    multiplierInputs: MultiplierInputs,
    dampenerContext: CapacityHighDampenerContext = CapacityHighDampenerContext(),
    allNonInjuredMusclesActive: Boolean = true,
    overrideCapacityRatioR: Double? = null,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): BucketACalculationResult {
    val capacityRatioR = overrideCapacityRatioR ?: MCapCalculator.computeDayCapacityRatio(daySegments)
    val mCapFactor = MCapCalculator.computeFactor(capacityRatioR, config)
    val multiplierBreakdown = MultiplierCalculator.computeFromInputs(
      inputs = multiplierInputs,
      allNonInjuredMusclesActive = allNonInjuredMusclesActive,
      config = config,
    )

    val accumulator = DayBucketAAccumulator(config, dampenerContext)
    for (segmentInput in daySegments) {
      accumulator.accumulateSegment(segmentInput)
    }

    return buildResult(
      accumulator = accumulator,
      capacityRatioR = capacityRatioR,
      mCapFactor = mCapFactor,
      multiplierBreakdown = multiplierBreakdown,
    )
  }

  /** Computes the Cold-Start linear dampener `min(1.0, qualifyingSessions / 6.0)`. */
  fun computeColdStartFactor(
    qualifyingSessions: Int?,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double {
    if (qualifyingSessions == null || config.coldStartSessionThreshold <= 0) return 1.0
    val clamped = qualifyingSessions.coerceAtLeast(0).toDouble()
    return minOf(1.0, clamped / config.coldStartSessionThreshold.toDouble())
  }

  /** Computes the Layoff 14-day re-entry dampener `min(1.0, reentryDay / 14.0)`. */
  fun computeLayoffRampFactor(
    layoffReentryDay: Int?,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double {
    if (layoffReentryDay == null || config.layoffRampDays <= 0) return 1.0
    val clamped = layoffReentryDay.coerceAtLeast(0).toDouble()
    return minOf(1.0, clamped / config.layoffRampDays.toDouble())
  }

  private fun buildResult(
    accumulator: DayBucketAAccumulator,
    capacityRatioR: Double,
    mCapFactor: Double,
    multiplierBreakdown: MultiplierBreakdown,
  ): BucketACalculationResult {
    val combinedMult = multiplierBreakdown.combinedMultiplier
    val exactByMuscle = MajorMuscleGroup.entries.associateWith { muscle ->
      val base = accumulator.baseSetXpRaw.getValue(muscle)
      val outcome = accumulator.outcomeBonusXpRaw.getValue(muscle)
      val pr = accumulator.prCritXpRaw.getValue(muscle)
      val capHigh = accumulator.capacityHighCritXpRaw.getValue(muscle)
      ((base + outcome) * mCapFactor + pr + capHigh) * combinedMult
    }

    val allocation = LargestRemainderAllocator.allocate(exactByMuscle)
    val breakdowns = MajorMuscleGroup.entries.associateWith { muscle ->
      BucketAMuscleBreakdown(
        muscle = muscle,
        baseSetXpRaw = accumulator.baseSetXpRaw.getValue(muscle),
        outcomeBonusXpRaw = accumulator.outcomeBonusXpRaw.getValue(muscle),
        prCritXpRaw = accumulator.prCritXpRaw.getValue(muscle),
        capacityHighCritXpRaw = accumulator.capacityHighCritXpRaw.getValue(muscle),
        exactTotalXp = exactByMuscle.getValue(muscle),
        allocatedXp = allocation.perMuscleIntXp.getValue(muscle),
      )
    }

    return BucketACalculationResult(
      totalBucketAXp = allocation.totalIntXp,
      exactTotalBucketAXp = allocation.exactTotalXp,
      capacityRatioR = capacityRatioR,
      mCapFactor = mCapFactor,
      multiplierBreakdown = multiplierBreakdown,
      perMuscleXp = allocation.perMuscleIntXp,
      muscleBreakdowns = breakdowns,
      prCritExercisesAwarded = accumulator.prCritExercisesAwarded.toSet(),
      capacityHighMusclesAwarded = accumulator.capacityHighMusclesAwarded.toSet(),
    )
  }
}
