package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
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
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Computes true on-the-fly 42d/7d EWMA pre- and post-workout readiness percentages per trained
 * major muscle & sub-region plus 42d sub-region balance shifts (`Debrief` Items 1 & 9).
 */
internal object DebriefStaminaCalculator {

  private const val DAYS_PER_WEEK = 7.0
  private const val MIN_BASELINE_CAPACITY = 6.0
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

    val targetMuscleLoads = resolveMajorLoads(segAgg, versionsById, exercisesById)
    val frozenByMuscle = segAgg.segment.frozenLoads?.muscleLoads?.associateBy { it.muscleId }.orEmpty()
    val trainedMuscles = targetMuscleLoads.filterValues { it > 0.0 }.keys.toList()
    if (trainedMuscles.isEmpty()) return emptyList<MuscleStaminaUsageItem>() to null

    val earlierToday = allCommits
      .filter { it.commit.localDate == commitDate }
      .flatMap { agg -> agg.segments.map { agg to it } }
      .filter { (agg, seg) -> isEarlierOnSameDate(agg, seg, commitAgg, segAgg) }
      .sortedWith(compareBy<Pair<CommitAggregate, CommitSegmentAggregate>> { it.first.commit.createdAtUtc }.thenBy { it.second.segment.segmentIndex })
      .map { it.second }

    val priorSnaps = derivedCacheStore.observeDailySnapshots(priorDay, priorDay).first()
    val hasPriorSnaps = priorSnaps.isNotEmpty()
    val (majorBeforeCap, majorBeforeAcute) = rollEwmaBeforeState(
      MajorMuscleGroup.entries, fromDate, priorDay, allCommits, earlierToday, alphaCap, alphaAcute,
      seededCap = priorSnaps.takeIf { hasPriorSnaps }?.associate { it.muscleId to it.capacity42d.coerceAtLeast(0.0) },
      seededAcute = priorSnaps.takeIf { hasPriorSnaps }?.associate { it.muscleId to it.acute7d.coerceAtLeast(0.0) },
      segmentLoadExtractor = { resolveMajorLoads(it, versionsById, exercisesById) },
    )

    val targetSubLoads = resolveSubRegionLoads(segAgg, targetMuscleLoads, versionsById, exercisesById)
    val (subBeforeCap, subBeforeAcute) = rollEwmaBeforeState(
      MuscleSubRegion.entries, fromDate, priorDay, allCommits, earlierToday, alphaCap, alphaAcute,
      seededCap = null,
      seededAcute = null,
      segmentLoadExtractor = { resolveSubRegionLoads(it, resolveMajorLoads(it, versionsById, exercisesById), versionsById, exercisesById) },
    )

    val staminaItems = trainedMuscles.sortedByDescending { targetMuscleLoads[it] ?: 0.0 }.map { muscle ->
      val sessionLoad = targetMuscleLoads.getValue(muscle)
      val bCap = majorBeforeCap[muscle] ?: 0.0
      val bAcute = majorBeforeAcute[muscle] ?: 0.0
      val beforePct = ReadinessCalculator.computeReadinessPercent(bCap, bAcute)
      val afterPct = minOf(
        ReadinessCalculator.computeReadinessPercent(bCap + alphaCap * DAYS_PER_WEEK * sessionLoad, bAcute + alphaAcute * DAYS_PER_WEEK * sessionLoad),
        beforePct,
      )
      val subRegions = MuscleSubRegion.forGroup(muscle).mapNotNull { sr ->
        val srLoad = targetSubLoads[sr] ?: 0.0
        if (srLoad <= 0.0) return@mapNotNull null
        val srBCap = subBeforeCap[sr] ?: 0.0
        val srBAcute = subBeforeAcute[sr] ?: 0.0
        val srBefore = computeSubRegionReadiness(sr, srBCap, srBAcute)
        val srAfter = minOf(computeSubRegionReadiness(sr, srBCap + alphaCap * DAYS_PER_WEEK * srLoad, srBAcute + alphaAcute * DAYS_PER_WEEK * srLoad), srBefore)
        SubRegionStaminaItem(sr, srBefore, srAfter, srLoad)
      }.sortedWith(compareByDescending<SubRegionStaminaItem> { it.sessionLoad }.thenBy { it.subRegion.ordinal })

      val frozen = frozenByMuscle[muscle]
      MuscleStaminaUsageItem(muscle, beforePct, afterPct, sessionLoad, frozen?.expectedLoad, frozen?.isCapacityHigh == true, subRegions)
    }

    val shiftSummary = computeSubRegionShiftSummary(
      commitAgg, segAgg, trainedMuscles, fromDate, commitDate, allCommits, versionsById, exercisesById, capacityEngine, config,
    )
    return staminaItems to shiftSummary
  }

  private fun <K> rollEwmaBeforeState(
    keys: Iterable<K>,
    fromDate: LocalDate,
    priorDay: LocalDate,
    allCommits: List<CommitAggregate>,
    earlierToday: List<CommitSegmentAggregate>,
    alphaCap: Double,
    alphaAcute: Double,
    seededCap: Map<K, Double>?,
    seededAcute: Map<K, Double>?,
    segmentLoadExtractor: (CommitSegmentAggregate) -> Map<K, Double>,
  ): Pair<MutableMap<K, Double>, MutableMap<K, Double>> {
    val cap = keys.associateWith { seededCap?.get(it) ?: 0.0 }.toMutableMap()
    val acute = keys.associateWith { seededAcute?.get(it) ?: 0.0 }.toMutableMap()

    if (seededCap == null || seededAcute == null) {
      val loadsByDate = HashMap<LocalDate, MutableMap<K, Double>>()
      for (agg in allCommits) {
        val d = agg.commit.localDate
        if (d.isBefore(fromDate) || d.isAfter(priorDay)) continue
        for (seg in agg.segments) {
          if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
          val dayMap = loadsByDate.getOrPut(d) { mutableMapOf() }
          for ((k, load) in segmentLoadExtractor(seg)) if (load > 0.0) dayMap[k] = (dayMap[k] ?: 0.0) + load
        }
      }
      var date = fromDate
      while (!date.isAfter(priorDay)) {
        val dayLoads = loadsByDate[date]
        for (k in keys) {
          val load = dayLoads?.get(k)?.coerceAtLeast(0.0) ?: 0.0
          cap[k] = (1.0 - alphaCap) * cap.getValue(k) + alphaCap * DAYS_PER_WEEK * load
          acute[k] = (1.0 - alphaAcute) * acute.getValue(k) + alphaAcute * DAYS_PER_WEEK * load
        }
        date = date.plusDays(1)
      }
    }

    for (k in keys) {
      cap[k] = (1.0 - alphaCap) * cap.getValue(k)
      acute[k] = (1.0 - alphaAcute) * acute.getValue(k)
    }
    for (earlySeg in earlierToday) {
      for ((k, load) in segmentLoadExtractor(earlySeg)) {
        if (load <= 0.0) continue
        cap[k] = cap.getValue(k) + alphaCap * DAYS_PER_WEEK * load
        acute[k] = acute.getValue(k) + alphaAcute * DAYS_PER_WEEK * load
      }
    }
    return cap to acute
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
        if (!isTarget && d == commitDate && !isEarlierOnSameDate(agg, seg, commitAgg, segAgg)) continue
        val inputs = workingSetsWithVersions(seg, versionsById, exercisesById).map { (set, v) -> SubRegionSetInput(d, set, v) }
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
      val beforeView = capacityEngine.computeSubRegionBalance(muscle, beforeSets, SubRegionWindow.DAYS_42, commitDate, targets, config = config)
      val afterView = capacityEngine.computeSubRegionBalance(muscle, afterSets, SubRegionWindow.DAYS_42, commitDate, targets, config = config)
      beforeL1s += beforeView.l1Error
      afterL1s += afterView.l1Error
      val beforeBySub = beforeView.rows.associateBy { it.subRegion }
      for (afterRow in afterView.rows) {
        val beforeShare = beforeBySub[afterRow.subRegion]?.actualShare ?: 0.0
        if (beforeShare > ZERO_EPSILON || afterRow.actualShare > ZERO_EPSILON) {
          shiftItems += SubRegionShiftItem(afterRow.subRegion, beforeShare, afterRow.actualShare, afterRow.targetShare)
        }
      }
    }
    if (shiftItems.isEmpty()) return null
    return SubRegionShiftSummary(SubRegionWindow.DAYS_42, beforeL1s.average(), afterL1s.average(), shiftItems)
  }

  private fun isEarlierOnSameDate(
    otherCommit: CommitAggregate,
    otherSeg: CommitSegmentAggregate,
    targetCommit: CommitAggregate,
    targetSeg: CommitSegmentAggregate,
  ): Boolean {
    if (otherSeg.segment.id == targetSeg.segment.id || otherSeg.segment.finalizationStatus != FinalizationStatus.FINALIZED) return false
    return if (otherCommit.commit.id == targetCommit.commit.id) otherSeg.segment.segmentIndex < targetSeg.segment.segmentIndex
    else otherCommit.commit.createdAtUtc < targetCommit.commit.createdAtUtc
  }

  private fun resolveMajorLoads(
    segAgg: CommitSegmentAggregate,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): Map<MajorMuscleGroup, Double> {
    segAgg.segment.frozenLoads?.muscleLoads?.takeIf { it.isNotEmpty() }?.let { frozen ->
      return frozen.associate { it.muscleId to it.sessionLoad.coerceAtLeast(0.0) }
    }
    val map = LinkedHashMap<MajorMuscleGroup, Double>()
    for ((set, v) in workingSetsWithVersions(segAgg, versionsById, exercisesById)) {
      val stim = set.setStimulus.takeIf { it > 0.0 } ?: 1.0
      for ((m, w) in v.majorSubregionRatios.majorWeights) if (w > 0.0) map[m] = (map[m] ?: 0.0) + stim * w
    }
    return map
  }

  private fun resolveSubRegionLoads(
    segAgg: CommitSegmentAggregate,
    majorLoads: Map<MajorMuscleGroup, Double>,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): Map<MuscleSubRegion, Double> {
    val map = LinkedHashMap<MuscleSubRegion, Double>()
    val hitMuscles = LinkedHashSet<MajorMuscleGroup>()
    for ((set, v) in workingSetsWithVersions(segAgg, versionsById, exercisesById)) {
      val stim = set.setStimulus.takeIf { it > 0.0 } ?: 1.0
      for ((muscle, weight) in v.majorSubregionRatios.majorWeights) {
        if (weight <= 0.0) continue
        hitMuscles += muscle
        val credit = stim * weight
        if (muscle == MajorMuscleGroup.CARDIO) {
          map[MuscleSubRegion.ZONE_3_4] = (map[MuscleSubRegion.ZONE_3_4] ?: 0.0) + credit
        } else {
          for ((sr, share) in v.majorSubregionRatios.effectiveSubRegionShares(muscle)) {
            if (share > 0.0) map[sr] = (map[sr] ?: 0.0) + credit * share
          }
        }
      }
    }
    for ((muscle, load) in majorLoads) {
      if (load > 0.0 && muscle !in hitMuscles) {
        for ((sr, share) in MuscleSubRegion.defaultSharesForGroup(muscle)) {
          if (share > 0.0) map[sr] = (map[sr] ?: 0.0) + load * share
        }
      }
    }
    return map
  }

  private fun workingSetsWithVersions(
    segAgg: CommitSegmentAggregate,
    versionsById: Map<String, ExerciseVersion>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): List<Pair<CommitSet, ExerciseVersion>> = segAgg.sections.flatMap { it.exercises }.flatMap { exAgg ->
    exAgg.sets.mapNotNull { set ->
      if (set.attributes.warmup || set.rawReactive <= 0) return@mapNotNull null
      val v = versionsById[set.exerciseVersionId] ?: versionsById[exAgg.exercise.exerciseVersionId]
        ?: exercisesById[exAgg.exercise.exerciseId]?.activeVersion ?: return@mapNotNull null
      set to v
    }
  }

  private fun computeSubRegionReadiness(subRegion: MuscleSubRegion, cap: Double, acute: Double): Float {
    val safeAcute = acute.coerceAtLeast(0.0)
    if (safeAcute <= ZERO_EPSILON) return 100f
    val minFloor = MIN_BASELINE_CAPACITY * subRegion.defaultShare.coerceAtLeast(0.10)
    val baseline = maxOf(cap.coerceAtLeast(0.0), minFloor)
    return ((1.0 - safeAcute / (2.0 * baseline)) * 100.0).coerceIn(0.0, 100.0).toFloat()
  }
}
