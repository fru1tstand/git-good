package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.MergePreview

/** Preview-merge and guardrail-checked exercise deletion helpers for [ManageExerciseUseCaseImpl]. */
internal object ManageExerciseDeleteAndPreviewHelper {

  suspend fun buildMergePreview(
    sourceExerciseId: String,
    targetExerciseId: String,
    exerciseStore: ExerciseStore,
    commitStore: CommitStore,
    allTemplates: List<WorkoutTemplateWithItems>,
  ): MergePreview {
    val source = exerciseStore.getExerciseWithVersions(sourceExerciseId)
    val target = exerciseStore.getExerciseWithVersions(targetExerciseId)
    if (source == null || target == null) {
      return MergePreview(
        sourceExerciseId = sourceExerciseId,
        sourceName = source?.exercise?.canonicalName ?: sourceExerciseId,
        targetExerciseId = targetExerciseId,
        targetName = target?.exercise?.canonicalName ?: targetExerciseId,
        historicalSetCount = 0,
        affectedTemplateCount = 0,
        reactiveCompatible = false,
        anchorUnitClassCompatible = false,
        calibrationResetWarning = false,
        blockingReason = "Source or target exercise was not found.",
      )
    }

    val allCommits = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
    val setCount = allCommits.sumOf { agg ->
      agg.segments.sumOf { seg ->
        seg.sections.sumOf { sec ->
          sec.exercises.filter { it.exercise.exerciseId == sourceExerciseId }.sumOf { it.sets.size }
        }
      }
    }
    val templateIds = (source.referencedByTemplateIds +
      allTemplates.filter { tpl -> tpl.items.any { it.exerciseId == sourceExerciseId } }
        .map { it.template.id }).distinct()

    val srcProfile = source.activeVersion.measurementProfile
    val tgtProfile = target.activeVersion.measurementProfile
    val reactiveOk = srcProfile.reactiveDimension == tgtProfile.reactiveDimension &&
      source.family.reactiveDimension == target.family.reactiveDimension
    val anchorOk = srcProfile.anchorUnitClass == tgtProfile.anchorUnitClass
    val blockingReason = when {
      sourceExerciseId == targetExerciseId -> "Cannot merge an exercise into itself."
      !reactiveOk -> "Incompatible reactive dimensions: ${srcProfile.reactiveDimension} vs ${tgtProfile.reactiveDimension}."
      else -> null
    }

    return MergePreview(
      sourceExerciseId = sourceExerciseId,
      sourceName = source.exercise.canonicalName,
      targetExerciseId = targetExerciseId,
      targetName = target.exercise.canonicalName,
      historicalSetCount = setCount,
      affectedTemplateCount = templateIds.size,
      reactiveCompatible = reactiveOk,
      anchorUnitClassCompatible = anchorOk,
      calibrationResetWarning = reactiveOk && !anchorOk,
      blockingReason = blockingReason,
    )
  }

  suspend fun executeDelete(
    exerciseId: String,
    replacementForTemplatesId: String?,
    exerciseStore: ExerciseStore,
    commitStore: CommitStore,
    branchTemplateStore: BranchTemplateStore,
    allTemplates: List<WorkoutTemplateWithItems>,
  ): AppResult<Unit> {
    val detail = exerciseStore.getExerciseWithVersions(exerciseId)
      ?: return AppResult.Err(AppError.NotFound("Exercise", exerciseId))

    val hasCommitRefs = detail.totalCommitsCount > 0 ||
      commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1)).any { agg ->
        agg.segments.any { seg ->
          seg.sections.any { sec -> sec.exercises.any { it.exercise.exerciseId == exerciseId } }
        }
      }
    if (hasCommitRefs) {
      return AppResult.Err(
        AppError.InvariantBlocked(
          code = "EXERCISE_HAS_COMMITS",
          reason = "Cannot delete an exercise referenced by >= 1 commit — hide or merge it instead.",
        ),
      )
    }

    val referencingTemplates = allTemplates.filter { tpl ->
      tpl.items.any { it.exerciseId == exerciseId }
    }
    val hasTemplateRefs = referencingTemplates.isNotEmpty() || detail.referencedByTemplateIds.isNotEmpty()
    if (hasTemplateRefs) {
      if (replacementForTemplatesId == null) {
        return AppResult.Err(
          AppError.ValidationError(
            field = "replacementForTemplatesId",
            reason = "Exercise is referenced by template(s); provide a replacement exercise before deleting.",
          ),
        )
      }
      if (replacementForTemplatesId == exerciseId) {
        return AppResult.Err(
          AppError.ValidationError("replacementForTemplatesId", "Replacement cannot be the deleted exercise."),
        )
      }
      if (exerciseStore.getExerciseWithVersions(replacementForTemplatesId) == null) {
        return AppResult.Err(AppError.NotFound("Exercise", replacementForTemplatesId))
      }
      for (tpl in referencingTemplates) {
        branchTemplateStore.upsertTemplate(
          tpl.copy(
            items = tpl.items.map { item ->
              if (item.exerciseId == exerciseId) item.copy(exerciseId = replacementForTemplatesId) else item
            },
          ),
        )
      }
    }

    exerciseStore.deleteExercise(exerciseId)
    return AppResult.Ok(Unit)
  }
}
