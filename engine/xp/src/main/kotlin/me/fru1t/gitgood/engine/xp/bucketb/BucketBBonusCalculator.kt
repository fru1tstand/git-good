package me.fru1t.gitgood.engine.xp.bucketb

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.max
import me.fru1t.gitgood.core.contracts.character.DaySegmentXpInput
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Itemized Bucket B breakdown for a single finalized calendar day (`localDate`). */
data class DayBucketBBreakdown(
  val streakXp: Int,
  val sessionFeedbackXp: Int,
  val multiMuscleXp: Int,
  val sequentialTemplateXp: Int,
  val branchCompletionXp: Int,
  val sequentialBranchXp: Int,
  val subRegionBalanceXp: Int,
  val shakeOffRustXp: Int,
  val highDensitySupersetXp: Int,
  val smartImproviserXp: Int,
  val firstCommitOfWeekXp: Int,
) {
  val cycleBonusesXp: Int
    get() = sequentialTemplateXp + branchCompletionXp + sequentialBranchXp

  val repeatableDayXp: Int
    get() = totalXp - cycleBonusesXp

  val totalXp: Int
    get() = streakXp +
      sessionFeedbackXp +
      multiMuscleXp +
      sequentialTemplateXp +
      branchCompletionXp +
      sequentialBranchXp +
      subRegionBalanceXp +
      shakeOffRustXp +
      highDensitySupersetXp +
      smartImproviserXp +
      firstCommitOfWeekXp
}

/**
 * Pure calculators for session-level & day-aggregated Bucket B bonuses (`XP_ECONOMY.md` §4).
 * Bucket B XP credits Overall Athlete XP ONLY and is NEVER multiplied by Bucket A `1.20x` multipliers.
 */
object BucketBBonusCalculator {

  /**
   * Multi-Muscle Session Bonus: primary muscles reaching `>= 25%` of expected session load:
   * `1 -> 0 XP`, `2 -> +20 XP`, `3+ (capped at 3) -> +40 XP`.
   */
  fun computeMultiMuscleSessionXp(
    primaryMusclesInSession: Set<MajorMuscleGroup>,
    muscleLoads: Map<MajorMuscleGroup, Double>,
    expectedMuscleLoads: Map<MajorMuscleGroup, Double>,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int {
    val qualifyingCount = primaryMusclesInSession.count { muscle ->
      val expected = expectedMuscleLoads[muscle] ?: 0.0
      val actual = muscleLoads[muscle] ?: 0.0
      expected > 0.0 && (actual / expected) + EPSILON >= config.multiMuscleMinExpectedFraction
    }.coerceAtMost(config.multiMuscleMaxGroups)
    return scoreMultiMuscleCount(qualifyingCount, config)
  }

  private fun computeDayMultiMuscleXp(
    daySegments: List<DaySegmentXpInput>,
    combinedPrimaryMuscles: Set<MajorMuscleGroup>,
    combinedLoads: Map<MajorMuscleGroup, Double>,
    combinedExpectedLoads: Map<MajorMuscleGroup, Double>,
    config: XpEconomyConfig,
  ): Int {
    val qualifyingCount = combinedPrimaryMuscles.count { muscle ->
      val expected = combinedExpectedLoads[muscle] ?: 0.0
      val actual = combinedLoads[muscle] ?: 0.0
      val combinedMet = expected > 0.0 && (actual / expected) + EPSILON >= config.multiMuscleMinExpectedFraction
      val anySegmentMet = daySegments.any { seg ->
        val segPrimaries = seg.exercises.flatMapTo(mutableSetOf()) { ex ->
          seg.versionsById[ex.exerciseVersionId]?.majorSubregionRatios?.primaryMuscles().orEmpty()
        }
        val segExpected = seg.expectedMuscleLoads[muscle] ?: 0.0
        val segActual = seg.muscleLoads[muscle] ?: 0.0
        muscle in segPrimaries &&
          segExpected > 0.0 &&
          (segActual / segExpected) + EPSILON >= config.multiMuscleMinExpectedFraction
      }
      combinedMet || anySegmentMet
    }.coerceAtMost(config.multiMuscleMaxGroups)
    return scoreMultiMuscleCount(qualifyingCount, config)
  }

  private fun scoreMultiMuscleCount(qualifyingCount: Int, config: XpEconomyConfig): Int = when {
    qualifyingCount >= 3 -> config.multiMuscleThirdGroupXp
    qualifyingCount == 2 -> config.multiMuscleSecondGroupXp
    else -> 0
  }

  /** Checks eligibility for Shake Off the Rust (`1x`/muscle/`14d`). */
  fun isShakeOffRustEligible(
    evalDate: LocalDate,
    priorNeglectRatio: Double,
    sessionCountForMuscle: Int,
    sessionLoad: Double,
    expectedSessionLoad: Double,
    lastAwardedLocalDate: LocalDate?,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Boolean {
    if (sessionCountForMuscle < config.coldStartSessionThreshold) return false
    if (priorNeglectRatio >= config.neglectNeglectedRatio) return false
    if (expectedSessionLoad <= 0.0) return false
    if ((sessionLoad / expectedSessionLoad) + EPSILON < config.shakeOffRustMinExpectedFraction) return false
    return lastAwardedLocalDate == null ||
      ChronoUnit.DAYS.between(lastAwardedLocalDate, evalDate).toInt() >=
      config.shakeOffRustCooldownDays
  }

  /** Awards `+35 XP` per qualifying muscle for Shake Off the Rust. */
  fun computeShakeOffRustXp(
    qualifyingMuscles: Set<MajorMuscleGroup>,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int = qualifyingMuscles.size * config.shakeOffRustXp

  /** Checks High-Density Superset Efficiency (`>= 1` merged superset + density `>= +10%` vs 42d median). */
  fun isHighDensitySupersetMet(
    hasMergedSupersetGroup: Boolean,
    sessionDensity: Double,
    median42dDensity: Double,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Boolean =
    hasMergedSupersetGroup &&
      median42dDensity > 0.0 &&
      (sessionDensity / median42dDensity) + EPSILON >= 1.0 + config.highDensityMinLiftFraction

  fun computeHighDensitySupersetXp(
    supersetDensityLiftMet: Boolean,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int = if (supersetDensityLiftMet) config.highDensitySupersetXp else 0

  /** Checks Smart Improviser condition (`wasSwapped` and completed at `>= 80%` predicted load). */
  fun isSmartImproviserMet(
    wasSwapped: Boolean,
    actualLoad: Double,
    predictedLoad: Double,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Boolean =
    wasSwapped &&
      predictedLoad > 0.0 &&
      (actualLoad / predictedLoad) + EPSILON >= config.smartImproviserMinTargetFraction

  fun computeSmartImproviserXp(
    smartImproviserMet: Boolean,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int = if (smartImproviserMet) config.smartImproviserXp else 0

  /** Determines whether [commitDate] is the first qualifying commit in the week starting on [weekStartDay]. */
  fun isFirstQualifyingCommitOfWeek(
    commitDate: LocalDate,
    weekStartDay: DayOfWeek,
    priorQualifyingCommitDates: Collection<LocalDate>,
    hasQualifyingWorkingSet: Boolean,
  ): Boolean {
    if (!hasQualifyingWorkingSet) return false
    val weekStart = commitDate.with(TemporalAdjusters.previousOrSame(weekStartDay))
    val weekEnd = weekStart.plusDays(6)
    return priorQualifyingCommitDates.none { date ->
      !date.isBefore(weekStart) && !date.isAfter(weekEnd)
    }
  }

  fun computeFirstCommitOfWeekXp(
    isFirstCommitOfWeek: Boolean,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int = if (isFirstCommitOfWeek) config.firstCommitOfWeekXp else 0

  /** Computes the full itemized Bucket B breakdown across all finalized segments on one `localDate`. */
  fun computeDayBucketB(
    daySegments: List<DaySegmentXpInput>,
    streakXp: Int,
    dayCapacityRatio: Double,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): DayBucketBBreakdown {
    if (daySegments.isEmpty()) {
      return DayBucketBBreakdown(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    val combinedPrimaryMuscles = collectPrimaryMuscles(daySegments)
    val combinedLoads = mutableMapOf<MajorMuscleGroup, Double>()
    daySegments.forEach { seg ->
      seg.muscleLoads.forEach { (muscle, load) ->
        combinedLoads[muscle] = (combinedLoads[muscle] ?: 0.0) + load
      }
    }
    val combinedExpectedLoads = aggregateDayExpectedMuscleLoads(daySegments)
    val subRegionMuscles = daySegments.flatMapTo(mutableSetOf()) { it.subRegionL1ImprovementMet }
    val rustMuscles = daySegments.flatMapTo(mutableSetOf()) { it.shookOffRustMuscles }

    return DayBucketBBreakdown(
      streakXp = streakXp,
      sessionFeedbackXp = SessionFeedbackCalculator.computeDayFeedbackXp(
        daySegments = daySegments,
        dayCapacityRatio = dayCapacityRatio,
        config = config,
      ),
      multiMuscleXp = computeDayMultiMuscleXp(
        daySegments = daySegments,
        combinedPrimaryMuscles = combinedPrimaryMuscles,
        combinedLoads = combinedLoads,
        combinedExpectedLoads = combinedExpectedLoads,
        config = config,
      ),
      sequentialTemplateXp = daySegments.sumOf {
        CycleAndWeeklyBonusCalculator.computeSequentialTemplateXp(it.sequentialTemplateEarned, config)
      },
      branchCompletionXp = daySegments.sumOf {
        CycleAndWeeklyBonusCalculator.computeBranchCompletionXp(it.branchCompletionBalanceScore, config)
      },
      sequentialBranchXp = daySegments.sumOf {
        CycleAndWeeklyBonusCalculator.computeSequentialBranchXp(it.sequentialBranchEarned, config)
      },
      subRegionBalanceXp = SubRegionBalanceEvaluator.computeSubRegionBalanceBonusXp(
        qualifyingMuscles = subRegionMuscles,
        config = config,
      ),
      shakeOffRustXp = computeShakeOffRustXp(rustMuscles, config),
      highDensitySupersetXp = computeHighDensitySupersetXp(
        supersetDensityLiftMet = daySegments.any { it.supersetDensityLiftMet },
        config = config,
      ),
      smartImproviserXp = computeSmartImproviserXp(
        smartImproviserMet = daySegments.any { it.wasSwappedWithHighLoad },
        config = config,
      ),
      firstCommitOfWeekXp = computeFirstCommitOfWeekXp(
        isFirstCommitOfWeek = daySegments.any { it.isFirstCommitOfWeek },
        config = config,
      ),
    )
  }

  private fun collectPrimaryMuscles(daySegments: List<DaySegmentXpInput>): Set<MajorMuscleGroup> {
    val primaries = mutableSetOf<MajorMuscleGroup>()
    for (seg in daySegments) {
      for (ex in seg.exercises) {
        val version: ExerciseVersion = seg.versionsById[ex.exerciseVersionId] ?: continue
        primaries.addAll(version.majorSubregionRatios.primaryMuscles())
      }
    }
    return primaries
  }

  private fun aggregateDayExpectedMuscleLoads(
    daySegments: List<DaySegmentXpInput>,
  ): Map<MajorMuscleGroup, Double> {
    val templateExpected = mutableMapOf<String, MutableMap<MajorMuscleGroup, Double>>()
    val untemplatedTotals = mutableMapOf<MajorMuscleGroup, Double>()

    for (seg in daySegments) {
      val templateId = seg.segment.workoutTemplateId
      if (templateId != null) {
        val perMuscle = templateExpected.getOrPut(templateId) { mutableMapOf() }
        seg.expectedMuscleLoads.forEach { (muscle, expected) ->
          perMuscle[muscle] = max(perMuscle[muscle] ?: 0.0, expected)
        }
      } else {
        seg.expectedMuscleLoads.forEach { (muscle, expected) ->
          untemplatedTotals[muscle] = (untemplatedTotals[muscle] ?: 0.0) + expected
        }
      }
    }

    val result = untemplatedTotals.toMutableMap()
    templateExpected.values.forEach { perMuscle ->
      perMuscle.forEach { (muscle, expected) ->
        result[muscle] = (result[muscle] ?: 0.0) + expected
      }
    }
    return result
  }

  private const val EPSILON = 1e-9
}
