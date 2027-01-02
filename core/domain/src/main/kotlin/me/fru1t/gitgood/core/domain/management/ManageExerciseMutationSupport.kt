package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import java.util.UUID
import kotlin.math.abs
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseEditDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseSaveReceipt
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorSubregionRatios

/** Extracted transactional execution helpers for [ManageExerciseUseCaseImpl]. */
internal object ManageExerciseMutationSupport {

  suspend fun executeMerge(
    sourceExerciseId: String,
    targetExerciseId: String,
    exerciseStore: ExerciseStore,
    commitStore: CommitStore,
    draftStore: DraftStore,
    branchTemplateStore: BranchTemplateStore,
    calibrationStore: CalibrationStore,
    recomputeDerivedCacheUseCase: RecomputeDerivedCacheUseCase,
    allTemplates: List<WorkoutTemplateWithItems>,
    nowUtc: Long,
    today: LocalDate,
  ): AppResult<Unit> {
    if (sourceExerciseId == targetExerciseId) {
      return AppResult.Err(
        AppError.InvariantBlocked("MERGE_SELF", "Cannot merge an exercise into itself."),
      )
    }
    val source = exerciseStore.getExerciseWithVersions(sourceExerciseId)
      ?: return AppResult.Err(AppError.NotFound("Exercise", sourceExerciseId))
    val target = exerciseStore.getExerciseWithVersions(targetExerciseId)
      ?: return AppResult.Err(AppError.NotFound("Exercise", targetExerciseId))

    val srcProfile = source.activeVersion.measurementProfile
    val tgtProfile = target.activeVersion.measurementProfile
    if (srcProfile.reactiveDimension != tgtProfile.reactiveDimension ||
      source.family.reactiveDimension != target.family.reactiveDimension
    ) {
      return AppResult.Err(
        AppError.InvariantBlocked(
          code = "INCOMPATIBLE_REACTIVE_DIMENSION",
          reason = "Cannot merge incompatible reactive metrics: ${srcProfile.reactiveDimension} vs ${tgtProfile.reactiveDimension}.",
        ),
      )
    }

    exerciseStore.migrateExerciseReferences(sourceExerciseId, targetExerciseId, target.activeVersion.id)
    val earliestCommitDate = ManageExerciseReferenceHelper.migrateStoreReferences(
      sourceId = sourceExerciseId,
      targetId = targetExerciseId,
      targetVersionId = target.activeVersion.id,
      targetName = target.exercise.canonicalName,
      commitStore = commitStore,
      draftStore = draftStore,
      branchTemplateStore = branchTemplateStore,
      allTemplates = allTemplates,
    )

    val mergedSynonyms = (target.exercise.synonyms + source.exercise.canonicalName + source.exercise.synonyms)
      .map { it.trim() }
      .filter { it.isNotEmpty() && !it.equals(target.exercise.canonicalName, ignoreCase = true) }
      .distinctBy { it.lowercase() }
    exerciseStore.upsertExerciseAndVersion(
      exercise = target.exercise.copy(synonyms = mergedSynonyms),
      version = target.activeVersion,
    )
    exerciseStore.deleteExercise(sourceExerciseId)

    val anchorIncompatible = srcProfile.anchorUnitClass != tgtProfile.anchorUnitClass ||
      source.activeVersion.familyId != target.activeVersion.familyId
    if (anchorIncompatible) {
      ManageExerciseReferenceHelper.resetExerciseCalibration(targetExerciseId, calibrationStore, nowUtc)
    }
    recomputeDerivedCacheUseCase.recomputeFrom(earliestCommitDate ?: today)
    return AppResult.Ok(Unit)
  }

  suspend fun executeSave(
    draft: ExerciseEditDraft,
    isMidWorkout: Boolean,
    exerciseStore: ExerciseStore,
    commitStore: CommitStore,
    draftStore: DraftStore,
    calibrationStore: CalibrationStore,
    nowUtc: Long,
  ): AppResult<ExerciseSaveReceipt> {
    val trimmedName = draft.canonicalName.trim()
    val existingExerciseId = draft.exerciseId
    if (existingExerciseId == null) {
      val exId = "ex_${nowUtc}_${UUID.randomUUID().toString().take(8)}"
      val verId = "${exId}_v1"
      val exercise = Exercise(
        uuid = exId,
        canonicalName = trimmedName,
        synonyms = draft.synonyms,
        activeVersionId = verId,
        movementVerb = draft.movementVerb,
        equipmentType = draft.equipmentType,
        defaultLoadMode = draft.defaultLoadMode,
        bodyweightFraction = draft.bodyweightFraction,
        fixtures = draft.fixtures,
        isHidden = draft.isHidden,
        isUserEdited = true,
        setupNotes = draft.setupNotes,
        defaultRestSeconds = draft.defaultRestSeconds,
        defaultStationPresetId = draft.defaultStationPresetId,
        createdAtUtc = nowUtc,
        preferredSpeedUnit = draft.preferredSpeedUnit,
        defaultImplementCount = draft.defaultImplementCount,
        needsStationDefaultPrompt = false,
      )
      val version = ExerciseVersion(
        id = verId,
        exerciseId = exId,
        versionNum = 1,
        majorSubregionRatios = draft.majorSubregionRatios,
        measurementProfile = draft.measurementProfile,
        familyId = draft.familyId,
        systemicCostFactor = draft.systemicCostFactor,
        createdAtUtc = nowUtc,
      )
      exerciseStore.upsertExerciseAndVersion(exercise, version)
      return AppResult.Ok(
        ExerciseSaveReceipt(
          exerciseId = exId,
          versionId = verId,
          versionNum = 1,
          createdNewVersion = false,
          calibrationCarriedOver = true,
          appliedMidWorkoutFutureOnly = false,
        ),
      )
    }

    val detail = exerciseStore.getExerciseWithVersions(existingExerciseId)
      ?: return AppResult.Err(AppError.NotFound("Exercise", existingExerciseId))
    val active = detail.activeVersion
    val hasCommits = detail.totalCommitsCount > 0 ||
      commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1)).any { agg ->
        agg.segments.any { seg ->
          seg.sections.any { sec -> sec.exercises.any { it.exercise.exerciseId == detail.exercise.uuid } }
        }
      }

    val ratiosChanged = !ratiosEquivalent(active.majorSubregionRatios, draft.majorSubregionRatios)
    val profileChanged = active.measurementProfile != draft.measurementProfile
    val familyChanged = active.familyId != draft.familyId
    val systemicChanged = abs(active.systemicCostFactor - draft.systemicCostFactor) > 1e-6
    val loadModeChanged = detail.exercise.defaultLoadMode != draft.defaultLoadMode
    val bwFractionChanged = abs(detail.exercise.bodyweightFraction - draft.bodyweightFraction) > 1e-6
    val implementCountChanged = detail.exercise.defaultImplementCount != draft.defaultImplementCount
    val structuralChanged = ratiosChanged ||
      profileChanged ||
      familyChanged ||
      systemicChanged ||
      loadModeChanged ||
      bwFractionChanged ||
      implementCountChanged

    if (!hasCommits || !structuralChanged) {
      val updatedVersion = if (!hasCommits && structuralChanged) {
        active.copy(
          majorSubregionRatios = draft.majorSubregionRatios,
          measurementProfile = draft.measurementProfile,
          familyId = draft.familyId,
          systemicCostFactor = draft.systemicCostFactor,
        )
      } else {
        active
      }
      val updatedExercise = detail.exercise.copy(
        canonicalName = trimmedName,
        synonyms = draft.synonyms,
        movementVerb = draft.movementVerb,
        equipmentType = draft.equipmentType,
        defaultLoadMode = draft.defaultLoadMode,
        bodyweightFraction = draft.bodyweightFraction,
        fixtures = draft.fixtures,
        isHidden = draft.isHidden,
        isUserEdited = true,
        setupNotes = draft.setupNotes,
        defaultRestSeconds = draft.defaultRestSeconds,
        defaultStationPresetId = draft.defaultStationPresetId,
        preferredSpeedUnit = draft.preferredSpeedUnit,
        defaultImplementCount = draft.defaultImplementCount,
        needsStationDefaultPrompt = if (draft.defaultStationPresetId != null) {
          false
        } else {
          detail.exercise.needsStationDefaultPrompt
        },
      )
      exerciseStore.upsertExerciseAndVersion(updatedExercise, updatedVersion)
      return AppResult.Ok(
        ExerciseSaveReceipt(
          exerciseId = detail.exercise.uuid,
          versionId = updatedVersion.id,
          versionNum = updatedVersion.versionNum,
          createdNewVersion = false,
          calibrationCarriedOver = true,
          appliedMidWorkoutFutureOnly = false,
        ),
      )
    }

    val nextNum = (detail.versions.maxOfOrNull { it.versionNum } ?: active.versionNum) + 1
    val newVerId = "${detail.exercise.uuid}_v$nextNum"
    val newVersion = ExerciseVersion(
      id = newVerId,
      exerciseId = detail.exercise.uuid,
      versionNum = nextNum,
      majorSubregionRatios = draft.majorSubregionRatios,
      measurementProfile = draft.measurementProfile,
      familyId = draft.familyId,
      systemicCostFactor = draft.systemicCostFactor,
      createdAtUtc = nowUtc,
    )
    val updatedExercise = detail.exercise.copy(
      canonicalName = trimmedName,
      synonyms = draft.synonyms,
      activeVersionId = newVerId,
      movementVerb = draft.movementVerb,
      equipmentType = draft.equipmentType,
      defaultLoadMode = draft.defaultLoadMode,
      bodyweightFraction = draft.bodyweightFraction,
      fixtures = draft.fixtures,
      isHidden = draft.isHidden,
      isUserEdited = true,
      setupNotes = draft.setupNotes,
      defaultRestSeconds = draft.defaultRestSeconds,
      defaultStationPresetId = draft.defaultStationPresetId,
      preferredSpeedUnit = draft.preferredSpeedUnit,
      defaultImplementCount = draft.defaultImplementCount,
      needsStationDefaultPrompt = if (draft.defaultStationPresetId != null) {
        false
      } else {
        detail.exercise.needsStationDefaultPrompt
      },
    )
    exerciseStore.upsertExerciseAndVersion(updatedExercise, newVersion)

    val anchorUnitClassChanged =
      active.measurementProfile.anchorUnitClass != draft.measurementProfile.anchorUnitClass
    val oldLoadScale =
      detail.exercise.defaultImplementCount.toDouble() / detail.exercise.defaultLoadMode.activeLimbDivisor
    val newLoadScale =
      draft.defaultImplementCount.toDouble() / draft.defaultLoadMode.activeLimbDivisor
    val loadScaleChanged = abs(oldLoadScale - newLoadScale) > 1e-6
    val calibrationCarriedOver = !anchorUnitClassChanged &&
      !familyChanged &&
      !loadScaleChanged &&
      !bwFractionChanged
    if (!calibrationCarriedOver) {
      ManageExerciseReferenceHelper.resetExerciseCalibration(detail.exercise.uuid, calibrationStore, nowUtc)
    }
    if (isMidWorkout) {
      ManageExerciseHelpers.applyVersionToUncompletedDraftSets(draftStore, detail.exercise.uuid, newVerId)
    }

    return AppResult.Ok(
      ExerciseSaveReceipt(
        exerciseId = detail.exercise.uuid,
        versionId = newVerId,
        versionNum = nextNum,
        createdNewVersion = true,
        calibrationCarriedOver = calibrationCarriedOver,
        appliedMidWorkoutFutureOnly = isMidWorkout,
      ),
    )
  }

  private fun ratiosEquivalent(
    a: MajorSubregionRatios,
    b: MajorSubregionRatios,
  ): Boolean {
    if (a.majorWeights.keys != b.majorWeights.keys) return false
    for (muscle in a.majorWeights.keys) {
      if (abs((a.majorWeights[muscle] ?: 0.0) - (b.majorWeights[muscle] ?: 0.0)) > 1e-6) return false
      val aSub = a.effectiveSubRegionShares(muscle)
      val bSub = b.effectiveSubRegionShares(muscle)
      if (aSub.keys != bSub.keys) return false
      for (sub in aSub.keys) {
        if (abs((aSub[sub] ?: 0.0) - (bSub[sub] ?: 0.0)) > 1e-6) return false
      }
    }
    return true
  }
}
