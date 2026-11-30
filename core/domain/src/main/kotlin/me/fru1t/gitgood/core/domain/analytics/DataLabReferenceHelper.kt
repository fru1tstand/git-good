package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.ReferenceContender
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Reference override & automatic 13-week contender reselection helpers for [ObserveDataLabUseCaseImpl]. */
internal object DataLabReferenceHelper {

  fun ensureManualMsiEntry(
    snapshot: CalibrationSnapshot,
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
    referenceExerciseId: String?,
    manualOverride: Boolean,
    nowUtc: Long,
  ): CalibrationSnapshot {
    val existing = snapshot.muscleStrengthIndices.firstOrNull {
      it.muscleId == muscleId && it.anchorUnitClass == unitClass
    }
    val updatedList = if (existing != null) {
      snapshot.muscleStrengthIndices.map { msi ->
        if (msi.muscleId == muscleId && msi.anchorUnitClass == unitClass) {
          msi.copy(
            referenceExerciseId = if (manualOverride) referenceExerciseId else msi.referenceExerciseId,
            isManualOverride = manualOverride,
            updatedAtUtc = nowUtc,
          )
        } else {
          msi
        }
      }
    } else if (manualOverride && referenceExerciseId != null) {
      snapshot.muscleStrengthIndices + MuscleStrengthIndex(
        muscleId = muscleId,
        anchorUnitClass = unitClass,
        referenceExerciseId = referenceExerciseId,
        msi = 0.0,
        isManualOverride = true,
        updatedAtUtc = nowUtc,
      )
    } else {
      snapshot.muscleStrengthIndices
    }
    return snapshot.copy(muscleStrengthIndices = updatedList)
  }

  suspend fun autoReselectReference(
    snapshot: CalibrationSnapshot,
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
    today: LocalDate,
    nowUtc: Long,
    commitStore: CommitStore,
    exerciseStore: ExerciseStore,
    calibrationEngine: CalibrationEngine,
    config: XpEconomyConfig,
  ): CalibrationSnapshot {
    val commits = commitStore.getCommitsFromDate(today.minusDays(config.referenceRollingWindowDays.toLong()))
      .filter { agg -> agg.segments.any { it.segment.finalizationStatus == FinalizationStatus.FINALIZED } }
    val allExercises = exerciseStore.getAllExercises()
    val exercisesById = allExercises.associateBy { it.exercise.uuid }
    val versionsById = AnalyticsSharedHelpers.resolveVersionsById(exerciseStore, allExercises, commits)
    val sessionsByEx = LinkedHashMap<String, MutableSet<String>>()
    val setsByEx = LinkedHashMap<String, Int>()
    for (agg in commits) {
      for (seg in agg.segments) {
        if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        for (sec in seg.sections) {
          for (ex in sec.exercises) {
            val v = versionsById[ex.exercise.exerciseVersionId]
              ?: exercisesById[ex.exercise.exerciseId]?.activeVersion ?: continue
            if (v.measurementProfile.anchorUnitClass == unitClass &&
              muscleId in v.majorSubregionRatios.primaryMuscles()
            ) {
              val cnt = ex.sets.count {
                it.attributes.isEligibleForTopSetCalibration && it.rawReactive in 1..config.maxEffectiveReps
              }
              if (cnt > 0) {
                sessionsByEx.getOrPut(ex.exercise.exerciseId) { LinkedHashSet() }.add(seg.segment.id)
                setsByEx[ex.exercise.exerciseId] = (setsByEx[ex.exercise.exerciseId] ?: 0) + cnt
              }
            }
          }
        }
      }
    }
    val currentMsi = snapshot.muscleStrengthIndices.firstOrNull {
      it.muscleId == muscleId && it.anchorUnitClass == unitClass
    }
    val contenders = sessionsByEx.map { (exId, segs) ->
      ReferenceContender(
        muscleId, unitClass, exId, exercisesById[exId]?.exercise?.canonicalName ?: exId,
        segs.size, setsByEx[exId] ?: 0, exId == currentMsi?.referenceExerciseId, false,
        config.referenceHysteresisMargin,
      )
    }
    val selected = calibrationEngine.selectReferenceAnchor(
      muscleId, unitClass, currentMsi?.referenceExerciseId, false, contenders, config,
    ) ?: return snapshot
    return if (selected.exerciseId != currentMsi?.referenceExerciseId) {
      calibrationEngine.rescaleForReferenceChange(muscleId, unitClass, selected.exerciseId, snapshot, nowUtc)
    } else {
      snapshot
    }
  }
}
