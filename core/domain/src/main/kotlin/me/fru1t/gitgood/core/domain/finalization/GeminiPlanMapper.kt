package me.fru1t.gitgood.core.domain.finalization

import kotlin.math.max
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.branches.BranchProposal
import me.fru1t.gitgood.core.contracts.branches.BranchProposalDto
import me.fru1t.gitgood.core.contracts.branches.ExerciseAssistDto
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.branches.WorkoutPlanDto
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.PlannedExerciseItem
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.contracts.workout.WorkoutPlanProposal
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.TemplateItemType

/** Pure validation and mapping helpers for Gemini workout & `2..7` branch proposals. */
internal object GeminiPlanMapper {

  fun mapAndValidateWorkoutDto(
    dto: WorkoutPlanDto,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    calib: CalibrationSnapshot,
    freshness: Map<MajorMuscleGroup, Double>,
    deloadActive: Boolean,
    effortSlider: Int,
    predictionEngine: PredictionEngine,
  ): AppResult<WorkoutPlanProposal> {
    if (dto.title.isBlank() || dto.exercises.isEmpty()) {
      return AppResult.Err(AppError.SchemaInvalid("Gemini workout plan has empty title or exercises."))
    }
    for (item in dto.exercises) {
      if (item.targetSetCount < 1 || item.reactiveGoalMin < 1 || item.reactiveGoalMin > item.reactiveGoalMax) {
        return AppResult.Err(AppError.SchemaInvalid("Gemini workout item '${item.displayName}' has invalid set/rep targets."))
      }
      if (item.exerciseId.isNullOrBlank() && item.proposedNewExercise == null) {
        return AppResult.Err(AppError.SchemaInvalid("Gemini workout item '${item.displayName}' lacks exerciseId and proposedNewExercise."))
      }
    }

    val planned = dto.exercises.mapIndexed { idx, item ->
      val catalogEntry = item.exerciseId?.let { exercisesById[it] }
      val prediction = catalogEntry?.let { entry ->
        predictionEngine.predictSetTargets(
          exercise = entry.exercise,
          activeVersion = entry.activeVersion,
          pinnedTupleKey = "",
          history = emptyList(),
          exerciseCalibration = calib.exerciseCalibrations.firstOrNull {
            it.exerciseId == entry.exercise.uuid && it.pinnedTupleKey.isEmpty()
          },
          muscleScales = calib.muscleScales.filter { it.exerciseId == entry.exercise.uuid },
          muscleStrengthIndices = calib.muscleStrengthIndices,
          muscleFreshness = freshness,
          intraSessionFatigue = 1.0,
          effortSlider = effortSlider,
          deloadActive = deloadActive,
          targetReactiveMin = item.reactiveGoalMin,
          targetReactiveMax = item.reactiveGoalMax,
        )
      }
      val resolvedId = catalogEntry?.exercise?.uuid ?: item.exerciseId ?: "proposed_ex_$idx"
      val resolvedVersionId = catalogEntry?.activeVersion?.id ?: "${resolvedId}_v1"
      PlannedExerciseItem(
        exerciseId = resolvedId,
        exerciseVersionId = resolvedVersionId,
        canonicalName = catalogEntry?.exercise?.canonicalName ?: item.displayName,
        isSupersetPartner = item.supersetGroupIndex != null,
        supersetGroupIndex = item.supersetGroupIndex,
        targetSetCount = item.targetSetCount,
        warmupSetCount = item.warmupSetCount,
        reactiveGoalMin = item.reactiveGoalMin,
        reactiveGoalMax = item.reactiveGoalMax,
        restSeconds = item.restSeconds,
        predictedAnchor = prediction?.predictedAnchor,
        predictedReactive = prediction?.predictedReactive,
        predictionTier = prediction?.predictionTier ?: 0,
        rationale = item.rationale,
      )
    }

    val totalSeconds = planned.sumOf {
      val totalSets = max(0, it.targetSetCount) + max(0, it.warmupSetCount)
      val restIntervals = max(0, it.targetSetCount - 1)
      totalSets * 45 + restIntervals * max(0, it.restSeconds) + 120
    }

    return AppResult.Ok(
      WorkoutPlanProposal(
        title = dto.title.trim(),
        estimatedDurationMinutes = max(1, (totalSeconds / 60.0).roundToInt()),
        exercises = planned,
        targetedMuscles = dto.targetedMuscles,
        rationale = dto.rationale,
        isOfflineDeterministic = false,
      ),
    )
  }

  fun mapAndValidateBranchDto(
    dto: BranchProposalDto,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    baseNonagonShares: Map<MajorMuscleGroup, Double>,
    targetSubRegionShares: Map<MuscleSubRegion, Double>,
    familiesById: Map<String, ExerciseFamily> = emptyMap(),
  ): AppResult<BranchProposal> {
    if (dto.branchName.isBlank()) {
      return AppResult.Err(AppError.SchemaInvalid("Gemini branch proposal name cannot be blank."))
    }
    if (dto.templates.size !in 2..7) {
      return AppResult.Err(
        AppError.SchemaInvalid("Gemini branch proposal must contain 2..7 templates (got ${dto.templates.size})."),
      )
    }

    val proposedNew = mutableListOf<ExerciseAssistDto>()
    val templateDrafts = dto.templates.map { tplDto ->
      if (tplDto.name.isBlank() || tplDto.items.isEmpty()) {
        return AppResult.Err(AppError.SchemaInvalid("Gemini branch template '${tplDto.name}' is invalid."))
      }
      val itemDrafts = tplDto.items.map { item ->
        if (item.targetSetCount < 1 || item.reactiveGoalMin < 1 || item.reactiveGoalMin > item.reactiveGoalMax) {
          return AppResult.Err(AppError.SchemaInvalid("Gemini branch item has invalid set/rep range."))
        }
        if (item.itemType == TemplateItemType.MUSCLE_SLOT && item.slotMajorMuscleId == null) {
          return AppResult.Err(AppError.SchemaInvalid("MUSCLE_SLOT item missing slotMajorMuscleId."))
        }
        if (item.itemType == TemplateItemType.FAMILY_SLOT && item.slotFamilyId.isNullOrBlank()) {
          return AppResult.Err(AppError.SchemaInvalid("FAMILY_SLOT item missing slotFamilyId."))
        }
        if (item.itemType == TemplateItemType.EXACT_EXERCISE && item.exerciseId.isNullOrBlank() && item.proposedNewExercise == null) {
          return AppResult.Err(AppError.SchemaInvalid("EXACT_EXERCISE item missing exerciseId and proposedNewExercise."))
        }
        item.proposedNewExercise?.let { proposedNew += it }
        TemplateItemDraft(
          itemType = item.itemType,
          exerciseId = item.exerciseId,
          slotFamilyId = item.slotFamilyId,
          slotMajorMuscleId = item.slotMajorMuscleId,
          slotSubRegionId = item.slotSubRegionId,
          slotMovementVerb = item.slotMovementVerb,
          customSectionTitle = item.customSectionTitle,
          targetSetCount = item.targetSetCount,
          reactiveGoalMin = item.reactiveGoalMin,
          reactiveGoalMax = item.reactiveGoalMax,
          warmupSetCount = item.warmupSetCount,
          restSecondsOverride = item.restSecondsOverride,
          supersetGroupId = item.supersetGroupIndex?.let { "ss_$it" },
          targetZone = item.targetZone,
        )
      }
      TemplateDraft(name = tplDto.name.trim(), items = itemDrafts)
    }

    val preview = BranchBalanceCalculator.computeBalancePreview(
      templates = templateDrafts,
      focusOverrides = dto.focusOverrides,
      exercisesById = exercisesById,
      baseNonagonShares = baseNonagonShares,
      targetSubRegionShares = targetSubRegionShares,
      familiesById = familiesById,
    )

    return AppResult.Ok(
      BranchProposal(
        branchName = dto.branchName.trim(),
        outputMode = dto.outputMode,
        templates = templateDrafts,
        proposedNewExercises = proposedNew.distinctBy { it.canonicalName.lowercase() },
        perMuscleFocusOverrides = dto.focusOverrides,
        balancePreview = preview,
        rationale = dto.rationale,
      ),
    )
  }
}
