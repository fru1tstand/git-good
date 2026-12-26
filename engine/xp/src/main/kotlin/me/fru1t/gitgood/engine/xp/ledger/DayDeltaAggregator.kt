package me.fru1t.gitgood.engine.xp.ledger

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.character.DayAggregationDeltaResult
import me.fru1t.gitgood.core.contracts.character.DaySegmentXpInput
import me.fru1t.gitgood.core.contracts.character.MultiplierInputs
import me.fru1t.gitgood.core.contracts.character.StreakState
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.xp.bucketa.BucketACalculator
import me.fru1t.gitgood.engine.xp.bucketa.MultiplierCalculator
import me.fru1t.gitgood.engine.xp.bucketb.BucketBBonusCalculator
import me.fru1t.gitgood.engine.xp.bucketb.StreakCalculator

/**
 * Pure same-day delta-XP aggregator (`ADR-004`, `PRD.md` §4, `DATA_MODEL.md` §2E).
 * Recomputes full-day target Bucket A per-muscle XP and Bucket B workout XP across all
 * finalized segments on [localDate], subtracts prior `COMMIT`/`AMEND_DELTA` workout rows on that
 * date (leaving `BODYWEIGHT_CHECKIN`, `WEEKLY_CLOSE`, and `ACHIEVEMENT` rows untouched), and emits
 * exact delta [LedgerEntry] rows.
 */
object DayDeltaAggregator {

  /** Aggregates [dayFinalizedSegments] on [localDate] and emits commit delta entries. */
  fun computeDayAggregationDelta(
    localDate: LocalDate,
    seasonId: SeasonId,
    countsTowardSeasonal: Boolean,
    dayFinalizedSegments: List<DaySegmentXpInput>,
    priorDayLedger: List<LedgerEntry>,
    streakState: StreakState,
    multipliers: MultiplierInputs,
    nowUtcMillis: Long,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): DayAggregationDeltaResult {
    val latestSegment = dayFinalizedSegments.lastOrNull()?.segment
    val sourceType = if (dayFinalizedSegments.isEmpty()) {
      LedgerSourceType.AMEND_DELTA
    } else {
      LedgerSourceType.COMMIT
    }
    return computeDelta(
      localDate = localDate,
      seasonId = seasonId,
      countsTowardSeasonal = countsTowardSeasonal,
      dayFinalizedSegments = dayFinalizedSegments,
      priorDayLedger = priorDayLedger,
      streakState = streakState,
      multipliers = multipliers,
      nowUtcMillis = nowUtcMillis,
      sourceType = sourceType,
      attributedCommitId = latestSegment?.commitId,
      attributedSegmentId = latestSegment?.id,
      config = config,
    )
  }

  /**
   * Recomputes day XP after an Amend or Hard Delete and emits [LedgerSourceType.AMEND_DELTA]
   * reversing/adjusting entries (producing negative deltas when day XP drops or segments become empty).
   */
  fun computeAmendOrDeleteDelta(
    localDate: LocalDate,
    seasonId: SeasonId,
    countsTowardSeasonal: Boolean,
    remainingDayFinalizedSegments: List<DaySegmentXpInput>,
    priorDayLedger: List<LedgerEntry>,
    streakState: StreakState,
    multipliers: MultiplierInputs,
    nowUtcMillis: Long,
    attributedCommitId: String? = remainingDayFinalizedSegments.lastOrNull()?.segment?.commitId,
    attributedSegmentId: String? = remainingDayFinalizedSegments.lastOrNull()?.segment?.id,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): DayAggregationDeltaResult = computeDelta(
    localDate = localDate,
    seasonId = seasonId,
    countsTowardSeasonal = countsTowardSeasonal,
    dayFinalizedSegments = remainingDayFinalizedSegments,
    priorDayLedger = priorDayLedger,
    streakState = streakState,
    multipliers = multipliers,
    nowUtcMillis = nowUtcMillis,
    sourceType = LedgerSourceType.AMEND_DELTA,
    attributedCommitId = attributedCommitId,
    attributedSegmentId = attributedSegmentId,
    config = config,
  )

  private fun computeDelta(
    localDate: LocalDate,
    seasonId: SeasonId,
    countsTowardSeasonal: Boolean,
    dayFinalizedSegments: List<DaySegmentXpInput>,
    priorDayLedger: List<LedgerEntry>,
    streakState: StreakState,
    multipliers: MultiplierInputs,
    nowUtcMillis: Long,
    sourceType: LedgerSourceType,
    attributedCommitId: String?,
    attributedSegmentId: String?,
    config: XpEconomyConfig,
  ): DayAggregationDeltaResult {
    val targetPerMuscleA: Map<MajorMuscleGroup, Int>
    val targetRepeatableB: Int
    val targetCycleB: Int
    val updatedStreakState: StreakState
    val combinedMultiplier: Double

    if (dayFinalizedSegments.isEmpty()) {
      targetPerMuscleA = MajorMuscleGroup.entries.associateWith { 0 }
      targetRepeatableB = 0
      targetCycleB = 0
      updatedStreakState = streakState
      combinedMultiplier = MultiplierCalculator.computeFromInputs(
        inputs = multipliers,
        config = config,
      ).combinedMultiplier
    } else {
      val bucketAResult = BucketACalculator.computeDayBucketA(
        daySegments = dayFinalizedSegments,
        multiplierInputs = multipliers,
        config = config,
      )
      val allSets = dayFinalizedSegments.flatMap { it.setsByExerciseId.values.flatten() }
      val isQualifyingStreak = StreakCalculator.isQualifyingStreakDay(allSets)
      val streakXp: Int
      if (isQualifyingStreak) {
        val rolled = StreakCalculator.rollDailyStreak(
          date = localDate,
          hadWorkoutCommit = true,
          recoveryWindows = emptyList(),
          priorState = streakState,
          config = config,
        )
        updatedStreakState = rolled.updatedState
        streakXp = StreakCalculator.computeDailyStreakXp(
          effectiveStreakAfterCommit = updatedStreakState.effectiveStreak,
          isQualifyingCommitDay = true,
          config = config,
        )
      } else {
        updatedStreakState = streakState
        streakXp = 0
      }

      val bucketBResult = BucketBBonusCalculator.computeDayBucketB(
        daySegments = dayFinalizedSegments,
        streakXp = streakXp,
        dayCapacityRatio = bucketAResult.capacityRatioR,
        config = config,
      )

      targetPerMuscleA = bucketAResult.perMuscleXp
      targetRepeatableB = bucketBResult.repeatableDayXp
      targetCycleB = bucketBResult.cycleBonusesXp
      combinedMultiplier = bucketAResult.multiplierBreakdown.combinedMultiplier
    }

    val priorWorkoutEntries = priorDayLedger.filter { entry ->
      entry.localDate == localDate &&
        (entry.sourceType == LedgerSourceType.COMMIT || entry.sourceType == LedgerSourceType.AMEND_DELTA)
    }
    val priorAByMuscle = MajorMuscleGroup.entries.associateWith { muscle ->
      priorWorkoutEntries
        .filter { it.bucket == XpBucket.A && it.muscleId == muscle }
        .sumOf { it.xpDelta }
    }
    val priorRepeatableB = priorWorkoutEntries
      .filter { it.bucket == XpBucket.B && !it.id.contains("_b_cycle_") }
      .sumOf { it.xpDelta }
    val priorAllB = priorWorkoutEntries
      .filter { it.bucket == XpBucket.B }
      .sumOf { it.xpDelta }

    val existingIds = priorDayLedger.mapTo(mutableSetOf()) { it.id }
    val emitted = mutableListOf<LedgerEntry>()
    val labelPrefix = if (sourceType == LedgerSourceType.AMEND_DELTA) "Amend" else "Workout"

    fun emit(tag: String, bucket: XpBucket, delta: Int, muscle: MajorMuscleGroup?, desc: String) {
      emitted += LedgerEntry(
        id = uniqueEntryId(existingIds, sourceType, localDate, attributedSegmentId, attributedCommitId, tag, nowUtcMillis),
        localDate = localDate,
        createdAtUtc = nowUtcMillis,
        seasonId = seasonId,
        countsTowardSeasonal = countsTowardSeasonal,
        sourceType = sourceType,
        bucket = bucket,
        xpDelta = delta,
        muscleId = muscle,
        commitId = attributedCommitId,
        segmentId = attributedSegmentId,
        description = desc,
      )
    }

    var bucketADeltaTotal = 0
    for (muscle in MajorMuscleGroup.entries) {
      val rawDelta = targetPerMuscleA.getValue(muscle) - priorAByMuscle.getValue(muscle)
      val delta = if (sourceType == LedgerSourceType.COMMIT) rawDelta.coerceAtLeast(0) else rawDelta
      if (delta != 0) {
        bucketADeltaTotal += delta
        emit("a_${muscle.name.lowercase()}", XpBucket.A, delta, muscle, "$labelPrefix Bucket A (${muscle.name})")
      }
    }

    var bucketBDeltaTotal = 0
    if (sourceType == LedgerSourceType.COMMIT) {
      val repeatableBDelta = (targetRepeatableB - priorRepeatableB).coerceAtLeast(0)
      if (repeatableBDelta > 0) {
        bucketBDeltaTotal += repeatableBDelta
        emit("b", XpBucket.B, repeatableBDelta, null, "$labelPrefix Bucket B (Nominal & Consistency)")
      }
      val hasPriorCycle = attributedSegmentId != null && priorWorkoutEntries.any {
        it.bucket == XpBucket.B && it.id.contains("_b_cycle_") && it.segmentId == attributedSegmentId
      }
      val cycleBDelta = if (hasPriorCycle) 0 else targetCycleB.coerceAtLeast(0)
      if (cycleBDelta > 0) {
        bucketBDeltaTotal += cycleBDelta
        emit("b_cycle", XpBucket.B, cycleBDelta, null, "Workout Bucket B (Cycle Completion Bonus)")
      }
    } else {
      val amendBDelta = if (dayFinalizedSegments.isEmpty()) -priorAllB else targetRepeatableB - priorRepeatableB
      if (amendBDelta != 0) {
        bucketBDeltaTotal = amendBDelta
        emit("b", XpBucket.B, amendBDelta, null, "$labelPrefix Bucket B (Nominal & Consistency)")
      }
    }

    return DayAggregationDeltaResult(
      newLedgerEntries = emitted,
      totalDeltaXp = bucketADeltaTotal + bucketBDeltaTotal,
      bucketADeltaXp = bucketADeltaTotal,
      bucketBDeltaXp = bucketBDeltaTotal,
      updatedStreakState = updatedStreakState,
      combinedMultiplier = combinedMultiplier,
    )
  }

  private fun uniqueEntryId(
    existingIds: MutableSet<String>,
    sourceType: LedgerSourceType,
    localDate: LocalDate,
    attributedSegmentId: String?,
    attributedCommitId: String?,
    bucketTag: String,
    nowUtcMillis: Long,
  ): String {
    val sourceTag = if (sourceType == LedgerSourceType.AMEND_DELTA) "amend" else "commit"
    val scopeTag = attributedSegmentId ?: attributedCommitId ?: "day"
    val base = "xp_${sourceTag}_${localDate}_${scopeTag}_${bucketTag}_$nowUtcMillis"
    if (existingIds.add(base)) return base
    var suffix = 1
    while (true) {
      val candidate = "${base}_$suffix"
      if (existingIds.add(candidate)) return candidate
      suffix += 1
    }
  }
}
