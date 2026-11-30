package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale

/** Reference migration and calibration reset helpers for Exercise merge & versioning. */
internal object ManageExerciseReferenceHelper {

  private const val COLD_KE = 0.075

  suspend fun migrateStoreReferences(
    sourceId: String,
    targetId: String,
    targetVersionId: String,
    targetName: String,
    commitStore: CommitStore,
    draftStore: DraftStore,
    branchTemplateStore: BranchTemplateStore,
    allTemplates: List<WorkoutTemplateWithItems>,
  ): LocalDate? {
    var earliestDate: LocalDate? = null
    for (agg in commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))) {
      var changed = false
      val updatedSegs = agg.segments.map { seg ->
        val updatedSecs = seg.sections.map { sec ->
          val updatedExs = sec.exercises.map { exAgg ->
            if (exAgg.exercise.exerciseId == sourceId) {
              changed = true
              exAgg.copy(
                exercise = exAgg.exercise.copy(
                  exerciseId = targetId,
                  exerciseVersionId = targetVersionId,
                  canonicalNameSnapshot = targetName,
                ),
                sets = exAgg.sets.map { it.copy(exerciseVersionId = targetVersionId) },
              )
            } else {
              exAgg
            }
          }
          sec.copy(exercises = updatedExs)
        }
        seg.copy(sections = updatedSecs)
      }
      if (changed) {
        if (earliestDate == null || agg.commit.localDate.isBefore(earliestDate)) {
          earliestDate = agg.commit.localDate
        }
        commitStore.upsertCommitAggregate(agg.copy(segments = updatedSegs))
      }
    }

    val activeDraft = draftStore.getActiveDraft()
    if (activeDraft != null) {
      var draftChanged = false
      val updatedSecs = activeDraft.sections.map { sec ->
        val updatedExs = sec.exercises.map { exAgg ->
          if (exAgg.exercise.exerciseId == sourceId) {
            draftChanged = true
            exAgg.copy(
              exercise = exAgg.exercise.copy(
                exerciseId = targetId,
                exerciseVersionId = targetVersionId,
              ),
              sets = exAgg.sets.map { it.copy(exerciseVersionId = targetVersionId) },
            )
          } else {
            exAgg
          }
        }
        sec.copy(exercises = updatedExs)
      }
      if (draftChanged) draftStore.upsertDraft(activeDraft.copy(sections = updatedSecs))
    }

    for (tpl in allTemplates) {
      if (tpl.items.any { it.exerciseId == sourceId }) {
        branchTemplateStore.upsertTemplate(
          tpl.copy(
            items = tpl.items.map { item ->
              if (item.exerciseId == sourceId) item.copy(exerciseId = targetId) else item
            },
          ),
        )
      }
    }
    return earliestDate
  }

  suspend fun resetExerciseCalibration(
    exerciseId: String,
    calibrationStore: CalibrationStore,
    nowUtc: Long,
  ) {
    val current = calibrationStore.getAllCalibrationState()
    val resetCalibs = current.exerciseCalibrations
      .filter { it.exerciseId == exerciseId }
      .map { it.copy(ke = COLD_KE, sessionCount = 0, updatedAtUtc = nowUtc) }
      .ifEmpty {
        listOf(
          ExerciseCalibration(
            exerciseId = exerciseId,
            pinnedTupleKey = "",
            ke = COLD_KE,
            sessionCount = 0,
            updatedAtUtc = nowUtc,
          ),
        )
      }
    val resetScales = current.muscleScales
      .filter { it.exerciseId == exerciseId }
      .map {
        ExerciseMuscleScale(
          exerciseId = it.exerciseId,
          pinnedTupleKey = it.pinnedTupleKey,
          muscleId = it.muscleId,
          sem = 1.0,
          updatedAtUtc = nowUtc,
        )
      }
    calibrationStore.upsertCalibrationState(
      CalibrationSnapshot(
        exerciseCalibrations = resetCalibs,
        muscleScales = resetScales,
      ),
    )
  }
}
