package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import kotlin.math.pow
import me.fru1t.gitgood.core.contracts.character.AchievementEvalContext
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.ReferenceContender
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpEconomyConfig

internal data class ActiveRecoveryContext(
  val isDeloadActive: Boolean,
  val injuredMuscles: Set<MajorMuscleGroup>,
  val injuredExercises: Set<String>,
)

/**
 * Pure evaluators for PR flags (`0.25 kg` SI epsilon), 90d Capacity Highs (`+5%`),
 * Recovery precedence, and delegated 13-week Reference / Achievement builders.
 */
internal object FinalizationEvaluators {

  private const val DEFAULT_KE = 0.075
  private const val EPSILON = 1e-9
  private const val NON_MASS_PR_EPSILON = 1e-6

  fun resolveActiveRecovery(
    localDate: LocalDate,
    windows: List<RecoveryWindow>,
  ): ActiveRecoveryContext {
    val active = windows.filter { it.isActiveOn(localDate) }
    val mode = EffectiveRecoveryMode.resolvePrecedence(
      active.map { EffectiveRecoveryMode.fromWindowType(it.type) },
    )
    val injuredMuscles = active
      .filter { it.type == RecoveryWindowType.INJURY }
      .flatMapTo(LinkedHashSet()) { it.targetMuscleIds }
    val injuredExercises = active
      .filter { it.type == RecoveryWindowType.INJURY }
      .flatMapTo(LinkedHashSet()) { it.targetExerciseIds }
    return ActiveRecoveryContext(
      isDeloadActive = mode == EffectiveRecoveryMode.DELOAD,
      injuredMuscles = injuredMuscles,
      injuredExercises = injuredExercises,
    )
  }

  fun evaluateSetPrFlags(
    exerciseId: String,
    version: ExerciseVersion,
    sets: List<CommitSet>,
    allCommits: List<CommitAggregate>,
    targetSegmentId: String,
    targetLocalDate: LocalDate,
    targetFinishedAtUtc: Long,
    preFinalizationCalib: CalibrationSnapshot,
    config: XpEconomyConfig,
  ): Map<String, PrFlags> {
    val unitClass = version.measurementProfile.anchorUnitClass
    val epsilon = if (unitClass == AnchorUnitClass.MASS_KG) config.prEpsilonKg else NON_MASS_PR_EPSILON

    val priorSetsByTuple = LinkedHashMap<String, MutableList<CommitSet>>()
    for (commitAgg in allCommits) {
      if (commitAgg.commit.localDate.isAfter(targetLocalDate)) continue
      for (segAgg in commitAgg.segments) {
        if (segAgg.segment.id == targetSegmentId) continue
        if (segAgg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        val isPrior = commitAgg.commit.localDate.isBefore(targetLocalDate) ||
          segAgg.segment.finishedAtUtc < targetFinishedAtUtc
        if (!isPrior) continue

        for (secAgg in segAgg.sections) {
          for (exAgg in secAgg.exercises) {
            if (exAgg.exercise.exerciseId != exerciseId) continue
            for (s in exAgg.sets) {
              if (s.attributes.isEligibleForPr && effectiveReactiveForPr(s) > 0) {
                priorSetsByTuple.getOrPut(s.pinnedTupleKey) { mutableListOf() }.add(s)
              }
            }
          }
        }
      }
    }

    val result = LinkedHashMap<String, PrFlags>(sets.size)
    for (set in sets.sortedBy { it.sequenceIndex }) {
      val currentR = effectiveReactiveForPr(set)
      if (!set.attributes.isEligibleForPr || currentR <= 0) {
        result[set.id] = PrFlags()
        continue
      }

      val tupleHistory = priorSetsByTuple.getOrPut(set.pinnedTupleKey) { mutableListOf() }
      if (tupleHistory.isEmpty()) {
        result[set.id] = PrFlags()
        tupleHistory.add(set)
        continue
      }

      val anchorSi = resolveAnchorSi(set, unitClass)
      val ke = preFinalizationCalib.exerciseCalibrations
        .firstOrNull { it.exerciseId == exerciseId && it.pinnedTupleKey == set.pinnedTupleKey }
        ?.ke ?: DEFAULT_KE

      val prTypes = LinkedHashSet<PrType>()
      val priorAtOrAboveR = tupleHistory.filter { effectiveReactiveForPr(it) >= currentR }
      if (priorAtOrAboveR.isNotEmpty()) {
        val maxAnchor = priorAtOrAboveR.maxOf { resolveAnchorSi(it, unitClass) }
        if (anchorSi > maxAnchor + epsilon) {
          prTypes += PrType.ANCHOR_AT_REACTIVE
        }
      }

      val priorAtOrAboveAnchor = tupleHistory.filter {
        resolveAnchorSi(it, unitClass) >= anchorSi - epsilon
      }
      if (priorAtOrAboveAnchor.isNotEmpty()) {
        val maxR = priorAtOrAboveAnchor.maxOf { effectiveReactiveForPr(it) }
        if (currentR > maxR) {
          prTypes += PrType.REACTIVE_AT_ANCHOR
        }
      }

      if (anchorSi > 0.0) {
        val rClamped = currentR.coerceIn(1, config.maxEffectiveReps).toDouble()
        val currA1 = anchorSi * rClamped.pow(ke)
        val bestPriorA1 = tupleHistory.maxOf { prior ->
          val priorR = effectiveReactiveForPr(prior).coerceIn(1, config.maxEffectiveReps).toDouble()
          resolveAnchorSi(prior, unitClass) * priorR.pow(ke)
        }
        if (currA1 > bestPriorA1 + epsilon * rClamped.pow(ke)) {
          prTypes += PrType.ESTIMATED_MAX
        }
      }

      result[set.id] = PrFlags(prTypes)
      tupleHistory.add(set)
    }
    return result
  }

  fun evaluateCapacityHighMuscles(
    sessionMuscleLoads: Map<MajorMuscleGroup, Double>,
    allCommits: List<CommitAggregate>,
    targetSegmentId: String,
    localDate: LocalDate,
    config: XpEconomyConfig,
  ): Set<MajorMuscleGroup> {
    val windowStart = localDate.minusDays(config.capacityHighLookbackDays.toLong())
    val priorMaxByMuscle = LinkedHashMap<MajorMuscleGroup, Double>()

    for (commitAgg in allCommits) {
      val date = commitAgg.commit.localDate
      if (date.isBefore(windowStart) || date.isAfter(localDate)) continue
      for (segAgg in commitAgg.segments) {
        if (segAgg.segment.id == targetSegmentId) continue
        if (segAgg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        for (load in segAgg.segment.frozenLoads?.muscleLoads.orEmpty()) {
          val prev = priorMaxByMuscle[load.muscleId] ?: 0.0
          if (load.sessionLoad > prev) {
            priorMaxByMuscle[load.muscleId] = load.sessionLoad
          }
        }
      }
    }

    return sessionMuscleLoads.entries
      .filter { (muscle, sessionLoad) ->
        val priorMax = priorMaxByMuscle[muscle]
        sessionLoad > 0.0 &&
          priorMax != null &&
          priorMax > 0.0 &&
          sessionLoad >= priorMax * (1.0 + config.capacityHighMinMargin) - EPSILON
      }
      .mapTo(LinkedHashSet()) { it.key }
  }

  fun buildReferenceContenders13w(
    allCommits: List<CommitAggregate>,
    currentSegment: CommitSegmentAggregate,
    localDate: LocalDate,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    priorCalib: CalibrationSnapshot,
    config: XpEconomyConfig,
  ): List<ReferenceContender> = ReferenceAndAchievementBuilders.buildReferenceContenders13w(
    allCommits, currentSegment, localDate, exercisesById, priorCalib, config,
  )

  fun buildAchievementEvalContext(
    allCommits: List<CommitAggregate>,
    currentSeasonId: SeasonId,
    completedCyclesCount: Int,
    totalBodyweightLogs: Int,
    nowUtcMillis: Long,
    versionsById: Map<String, ExerciseVersion> = emptyMap(),
  ): AchievementEvalContext = ReferenceAndAchievementBuilders.buildAchievementEvalContext(
    allCommits, currentSeasonId, completedCyclesCount, totalBodyweightLogs, nowUtcMillis, versionsById,
  )

  fun effectiveReactiveForPr(set: CommitSet): Int =
    if (set.isUnilateralSplit && set.actualReactiveLeft != null && set.actualReactiveRight != null) {
      minOf(set.actualReactiveLeft!!, set.actualReactiveRight!!)
    } else {
      set.rawReactive
    }

  private fun resolveAnchorSi(set: CommitSet, unitClass: AnchorUnitClass): Double = when (unitClass) {
    AnchorUnitClass.MASS_KG -> set.effectiveLoadSi.coerceAtLeast(0.0)
    else -> (if (set.rawAnchor > 0.0) set.rawAnchor else set.effectiveLoadSi).coerceAtLeast(0.0)
  }
}
