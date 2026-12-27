package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion

/** Extracted EWMA rolling & load-resolution helpers for [DebriefStaminaCalculator]. */
internal object DebriefStaminaHelpers {

  private const val DAYS_PER_WEEK = 7.0
  private const val MIN_BASELINE_CAPACITY = 6.0
  private const val ZERO_EPSILON = 1e-6

  fun <K> rollEwmaBeforeState(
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
          for ((k, load) in segmentLoadExtractor(seg)) {
            if (load > 0.0) dayMap[k] = (dayMap[k] ?: 0.0) + load
          }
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

  fun isEarlierOnSameDate(
    otherCommit: CommitAggregate,
    otherSeg: CommitSegmentAggregate,
    targetCommit: CommitAggregate,
    targetSeg: CommitSegmentAggregate,
  ): Boolean {
    if (otherSeg.segment.id == targetSeg.segment.id || otherSeg.segment.finalizationStatus != FinalizationStatus.FINALIZED) {
      return false
    }
    return if (otherCommit.commit.id == targetCommit.commit.id) {
      otherSeg.segment.segmentIndex < targetSeg.segment.segmentIndex
    } else {
      otherCommit.commit.createdAtUtc < targetCommit.commit.createdAtUtc
    }
  }

  fun resolveMajorLoads(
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
      for ((m, w) in v.majorSubregionRatios.majorWeights) {
        if (w > 0.0) map[m] = (map[m] ?: 0.0) + stim * w
      }
    }
    return map
  }

  fun resolveSubRegionLoads(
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
          val explicitZone = set.targetZone
          if (explicitZone != null) {
            map[explicitZone.subRegion] = (map[explicitZone.subRegion] ?: 0.0) + credit
          } else {
            for ((sr, share) in v.majorSubregionRatios.effectiveSubRegionShares(MajorMuscleGroup.CARDIO)) {
              if (share > 0.0) map[sr] = (map[sr] ?: 0.0) + credit * share
            }
          }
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

  fun workingSetsWithVersions(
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

  fun computeSubRegionReadiness(subRegion: MuscleSubRegion, cap: Double, acute: Double): Float {
    val safeAcute = acute.coerceAtLeast(0.0)
    if (safeAcute <= ZERO_EPSILON) return 100f
    val minFloor = MIN_BASELINE_CAPACITY * subRegion.defaultShare.coerceAtLeast(0.10)
    val baseline = maxOf(cap.coerceAtLeast(0.0), minFloor)
    return ((1.0 - safeAcute / (2.0 * baseline)) * 100.0).coerceIn(0.0, 100.0).toFloat()
  }
}
