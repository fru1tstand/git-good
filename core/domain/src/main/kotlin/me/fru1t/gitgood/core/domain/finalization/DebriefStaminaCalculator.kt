package me.fru1t.gitgood.core.domain.finalization

import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.SubRegionSetInput
import me.fru1t.gitgood.core.contracts.debrief.MuscleStaminaUsageItem
import me.fru1t.gitgood.core.contracts.debrief.SubRegionShiftItem
import me.fru1t.gitgood.core.contracts.debrief.SubRegionShiftSummary
import me.fru1t.gitgood.core.contracts.debrief.SubRegionStaminaItem
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.domain.analytics.ReadinessCalculator
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.XpEconomyConfig
import java.time.LocalDate

/**
 * Computes true on-the-fly 42d/7d EWMA pre- and post-workout readiness percentages per trained
 * major muscle & sub-region plus 42d sub-region balance shifts (`Debrief` Items 1 & 9).
 */
internal object DebriefStaminaCalculator {

  private const val DAYS_PER_WEEK = 7.0
  private const val ZERO_EPSILON = 1e-6

  suspend fun computeStaminaAndSubRegionShift(
    commitAgg: CommitAggregate,
    segAgg: CommitSegmentAggregate,
    allCommits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    derivedCacheStore: DerivedCacheStore,
    capacityEngine: CapacityEngine,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Pair<List<MuscleStaminaUsageItem>, SubRegionShiftSummary?> {
    val commitDate = commitAgg.commit.localDate
    val fromDate = commitDate.minusDays(41)
    val priorDay = commitDate.minusDays(1)
    val alphaCap = config.ewmaAlpha(config.capacityTauDays)
    val alphaAcute = config.ewmaAlpha(config.acuteTauDays)

    val targetMuscleLoads = DebriefStaminaHelpers.resolveMajorLoads(segAgg, versionsById, exercisesById)
    val frozenByMuscle = segAgg.segment.frozenLoads?.muscleLoads?.associateBy { it.muscleId }.orEmpty()
    val trainedMuscles = targetMuscleLoads.filterValues { it > 0.0 }.keys.toList()
    if (trainedMuscles.isEmpty()) return emptyList<MuscleStaminaUsageItem>() to null

    val earlierToday = allCommits
      .filter { it.commit.localDate == commitDate }
      .flatMap { agg -> agg.segments.map { agg to it } }
      .filter { (agg, seg) -> DebriefStaminaHelpers.isEarlierOnSameDate(agg, seg, commitAgg, segAgg) }
      .sortedWith(
        compareBy<Pair<CommitAggregate, CommitSegmentAggregate>> { it.first.commit.createdAtUtc }
          .thenBy { it.second.segment.segmentIndex },
      )
      .map { it.second }

    val priorSnaps = derivedCacheStore.observeDailySnapshots(priorDay, priorDay).first()
    val hasPriorSnaps = priorSnaps.isNotEmpty()
    val (majorBeforeCap, majorBeforeAcute) = DebriefStaminaHelpers.rollEwmaBeforeState(
      MajorMuscleGroup.entries, fromDate, priorDay, allCommits, earlierToday, alphaCap, alphaAcute,
      seededCap = priorSnaps.takeIf { hasPriorSnaps }?.associate { it.muscleId to it.capacity42d.coerceAtLeast(0.0) },
      seededAcute = priorSnaps.takeIf { hasPriorSnaps }?.associate { it.muscleId to it.acute7d.coerceAtLeast(0.0) },
      segmentLoadExtractor = { DebriefStaminaHelpers.resolveMajorLoads(it, versionsById, exercisesById) },
    )

    val targetSubLoads = DebriefStaminaHelpers.resolveSubRegionLoads(segAgg, targetMuscleLoads, versionsById, exercisesById)
    val (subBeforeCap, subBeforeAcute) = DebriefStaminaHelpers.rollEwmaBeforeState(
      MuscleSubRegion.entries, fromDate, priorDay, allCommits, earlierToday, alphaCap, alphaAcute,
      seededCap = null,
      seededAcute = null,
      segmentLoadExtractor = {
        val major = DebriefStaminaHelpers.resolveMajorLoads(it, versionsById, exercisesById)
        DebriefStaminaHelpers.resolveSubRegionLoads(it, major, versionsById, exercisesById)
      },
    )

    val staminaItems = trainedMuscles.sortedByDescending { targetMuscleLoads[it] ?: 0.0 }.map { muscle ->
      val sessionLoad = targetMuscleLoads.getValue(muscle)
      val bCap = majorBeforeCap[muscle] ?: 0.0
      val bAcute = majorBeforeAcute[muscle] ?: 0.0
      val beforePct = ReadinessCalculator.computeReadinessPercent(bCap, bAcute)
      val afterPct = minOf(
        ReadinessCalculator.computeReadinessPercent(
          bCap + alphaCap * DAYS_PER_WEEK * sessionLoad,
          bAcute + alphaAcute * DAYS_PER_WEEK * sessionLoad,
        ),
        beforePct,
      )
      val subRegions = MuscleSubRegion.forGroup(muscle).mapNotNull { sr ->
        val srLoad = targetSubLoads[sr] ?: 0.0
        if (srLoad <= 0.0) return@mapNotNull null
        val srBCap = subBeforeCap[sr] ?: 0.0
        val srBAcute = subBeforeAcute[sr] ?: 0.0
        val srBefore = DebriefStaminaHelpers.computeSubRegionReadiness(sr, srBCap, srBAcute)
        val srAfter = minOf(
          DebriefStaminaHelpers.computeSubRegionReadiness(
            sr,
            srBCap + alphaCap * DAYS_PER_WEEK * srLoad,
            srBAcute + alphaAcute * DAYS_PER_WEEK * srLoad,
          ),
          srBefore,
        )
        SubRegionStaminaItem(sr, srBefore, srAfter, srLoad)
      }.sortedWith(compareByDescending<SubRegionStaminaItem> { it.sessionLoad }.thenBy { it.subRegion.ordinal })

      val frozen = frozenByMuscle[muscle]
      MuscleStaminaUsageItem(
        muscle, beforePct, afterPct, sessionLoad,
        frozen?.expectedLoad, frozen?.isCapacityHigh == true, subRegions,
      )
    }

    val shiftSummary = computeSubRegionShiftSummary(
      commitAgg, segAgg, trainedMuscles, fromDate, commitDate,
      allCommits, versionsById, exercisesById, capacityEngine, config,
    )
    return staminaItems to shiftSummary
  }

  private fun computeSubRegionShiftSummary(
    commitAgg: CommitAggregate,
    segAgg: CommitSegmentAggregate,
    trainedMuscles: List<MajorMuscleGroup>,
    fromDate: LocalDate,
    commitDate: LocalDate,
    allCommits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    capacityEngine: CapacityEngine,
    config: XpEconomyConfig,
  ): SubRegionShiftSummary? {
    val beforeSets = mutableListOf<SubRegionSetInput>()
    val afterSets = mutableListOf<SubRegionSetInput>()
    for (agg in allCommits) {
      val d = agg.commit.localDate
      if (d.isBefore(fromDate) || d.isAfter(commitDate)) continue
      for (seg in agg.segments) {
        if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        val isTarget = seg.segment.id == segAgg.segment.id
        if (!isTarget && d == commitDate && !DebriefStaminaHelpers.isEarlierOnSameDate(agg, seg, commitAgg, segAgg)) {
          continue
        }
        val inputs = DebriefStaminaHelpers.workingSetsWithVersions(seg, versionsById, exercisesById)
          .map { (set, v) -> SubRegionSetInput(d, set, v) }
        afterSets += inputs
        if (!isTarget) beforeSets += inputs
      }
    }
    if (afterSets.isEmpty()) return null

    val shiftItems = mutableListOf<SubRegionShiftItem>()
    val beforeL1s = mutableListOf<Double>()
    val afterL1s = mutableListOf<Double>()
    for (muscle in trainedMuscles) {
      if (afterSets.none { (it.version.majorSubregionRatios.majorWeights[muscle] ?: 0.0) > 0.0 }) continue
      val targets = MuscleSubRegion.defaultSharesForGroup(muscle)
      val beforeView = capacityEngine.computeSubRegionBalance(
        muscle, beforeSets, SubRegionWindow.DAYS_42, commitDate, targets, config = config,
      )
      val afterView = capacityEngine.computeSubRegionBalance(
        muscle, afterSets, SubRegionWindow.DAYS_42, commitDate, targets, config = config,
      )
      beforeL1s += beforeView.l1Error
      afterL1s += afterView.l1Error
      val beforeBySub = beforeView.rows.associateBy { it.subRegion }
      for (afterRow in afterView.rows) {
        val beforeShare = beforeBySub[afterRow.subRegion]?.actualShare ?: 0.0
        if (beforeShare > ZERO_EPSILON || afterRow.actualShare > ZERO_EPSILON) {
          shiftItems += SubRegionShiftItem(
            afterRow.subRegion, beforeShare, afterRow.actualShare, afterRow.targetShare,
          )
        }
      }
    }
    if (shiftItems.isEmpty()) return null
    return SubRegionShiftSummary(SubRegionWindow.DAYS_42, beforeL1s.average(), afterL1s.average(), shiftItems)
  }
}
