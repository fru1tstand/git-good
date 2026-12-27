package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.character.AchievementEvalContext
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.ReferenceContender
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Builders for 13-week rolling Reference Anchor contenders and SI Achievement contexts. */
internal object ReferenceAndAchievementBuilders {

  fun buildReferenceContenders13w(
    allCommits: List<CommitAggregate>,
    currentSegment: CommitSegmentAggregate,
    localDate: LocalDate,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    priorCalib: CalibrationSnapshot,
    config: XpEconomyConfig,
  ): List<ReferenceContender> {
    val windowStart = localDate.minusDays(config.referenceRollingWindowDays.toLong())
    val sessionIdsByKey = LinkedHashMap<Triple<MajorMuscleGroup, AnchorUnitClass, String>, MutableSet<String>>()
    val setsCountByKey = LinkedHashMap<Triple<MajorMuscleGroup, AnchorUnitClass, String>, Int>()

    fun recordSegment(segAgg: CommitSegmentAggregate) {
      for (sec in segAgg.sections) {
        for (ex in sec.exercises) {
          if (ex.exercise.isCutShort) continue
          val catalog = exercisesById[ex.exercise.exerciseId] ?: continue
          val version = catalog.activeVersion
          val unitClass = version.measurementProfile.anchorUnitClass
          val eligibleSets = ex.sets.count {
            it.attributes.isEligibleForTopSetCalibration &&
              it.effectiveLoadSi > 0.0 &&
              FinalizationEvaluators.effectiveReactiveForPr(it) in 0..config.maxEffectiveReps
          }
          if (eligibleSets <= 0) continue
          for (muscle in version.majorSubregionRatios.primaryMuscles()) {
            val key = Triple(muscle, unitClass, ex.exercise.exerciseId)
            sessionIdsByKey.getOrPut(key) { LinkedHashSet() }.add(segAgg.segment.id)
            setsCountByKey[key] = (setsCountByKey[key] ?: 0) + eligibleSets
          }
        }
      }
    }

    for (commitAgg in allCommits) {
      val date = commitAgg.commit.localDate
      if (date.isBefore(windowStart) || date.isAfter(localDate)) continue
      for (seg in commitAgg.segments) {
        if (seg.segment.id == currentSegment.segment.id) continue
        if (seg.segment.finalizationStatus == FinalizationStatus.FINALIZED) {
          recordSegment(seg)
        }
      }
    }
    recordSegment(currentSegment)

    return sessionIdsByKey.entries.map { (key, segIds) ->
      val (muscle, unitClass, exerciseId) = key
      val msi = priorCalib.muscleStrengthIndices.firstOrNull {
        it.muscleId == muscle && it.anchorUnitClass == unitClass
      }
      ReferenceContender(
        muscleId = muscle,
        anchorUnitClass = unitClass,
        exerciseId = exerciseId,
        canonicalName = exercisesById[exerciseId]?.exercise?.canonicalName ?: exerciseId,
        qualifyingSessionCount = segIds.size,
        totalWorkingSets = setsCountByKey[key] ?: 0,
        isCurrentReference = msi?.referenceExerciseId == exerciseId,
        isManualOverride = msi?.isManualOverride == true,
        hysteresisMarginNeeded = config.referenceHysteresisMargin,
      )
    }
  }

  fun buildAchievementEvalContext(
    allCommits: List<CommitAggregate>,
    currentSeasonId: SeasonId,
    completedCyclesCount: Int,
    totalBodyweightLogs: Int,
    nowUtcMillis: Long,
    versionsById: Map<String, ExerciseVersion> = emptyMap(),
  ): AchievementEvalContext {
    var totalCommits = 0
    var totalPrs = 0
    var quarterlyTonnage = 0.0
    var totalCardioDistance = 0.0

    for (commitAgg in allCommits) {
      val finalizedSegs = commitAgg.segments.filter {
        it.segment.finalizationStatus == FinalizationStatus.FINALIZED
      }
      if (finalizedSegs.isEmpty()) continue
      val hasQualifyingWork = finalizedSegs.any { seg ->
        seg.sections.any { sec ->
          sec.exercises.any { ex ->
            ex.sets.any { set ->
              set.attributes.isWorkingSet && FinalizationEvaluators.effectiveReactiveForPr(set) > 0
            }
          }
        }
      }
      if (hasQualifyingWork) totalCommits += 1
      for (seg in finalizedSegs) {
        for (sec in seg.sections) {
          for (ex in sec.exercises) {
            val v = versionsById[ex.exercise.exerciseVersionId]
            for (set in ex.sets) {
              if (set.attributes.isWorkingSet) {
                if (set.prFlags.hasAnyPr) totalPrs += 1
                if (commitAgg.commit.seasonId == currentSeasonId) {
                  quarterlyTonnage += set.effectiveLoadSi.coerceAtLeast(0.0) *
                    set.rawReactive.coerceAtLeast(0)
                }
                val setV = versionsById[set.exerciseVersionId] ?: v
                if (setV != null) {
                  totalCardioDistance += computeSetCardioDistanceSi(set, setV)
                }
              }
            }
          }
        }
      }
    }

    return AchievementEvalContext(
      totalCommits = totalCommits,
      totalPrCount = totalPrs,
      completedBranchCycles = completedCyclesCount,
      totalBodyweightLogs = totalBodyweightLogs,
      totalCardioDistanceMeters = totalCardioDistance,
      quarterlyEffectiveTonnageKg = quarterlyTonnage,
      nowUtcMillis = nowUtcMillis,
    )
  }

  fun computeSetCardioDistanceSi(
    set: CommitSet,
    version: ExerciseVersion,
  ): Double {
    val profile = version.measurementProfile
    val rawReactive = if (set.isUnilateralSplit && set.actualReactiveLeft != null && set.actualReactiveRight != null) {
      (set.actualReactiveLeft!! + set.actualReactiveRight!!) / 2.0
    } else {
      set.rawReactive.toDouble()
    }
    return when {
      profile.anchorUnitClass == AnchorUnitClass.DISTANCE_M -> set.rawAnchor.coerceAtLeast(0.0)
      profile.anchorUnitClass == AnchorUnitClass.SPEED_MPS &&
        profile.reactiveDimension == ReactiveDimension.DURATION -> {
        if (set.rawAnchor > 0.0 && rawReactive > 0.0) {
          set.rawAnchor * rawReactive
        } else {
          (set.pinnedValues[MetricDimension.DISTANCE] ?: 0.0).coerceAtLeast(0.0)
        }
      }
      profile.reactiveDimension == ReactiveDimension.DISTANCE -> rawReactive.coerceAtLeast(0.0)
      MajorMuscleGroup.CARDIO in version.majorSubregionRatios.majorWeights &&
        MetricDimension.DISTANCE in set.pinnedValues -> {
        val dist = (set.pinnedValues[MetricDimension.DISTANCE] ?: 0.0).coerceAtLeast(0.0)
        if (profile.reactiveDimension == ReactiveDimension.CYCLES) {
          dist * rawReactive.coerceAtLeast(0.0)
        } else {
          dist
        }
      }
      else -> 0.0
    }
  }
}
