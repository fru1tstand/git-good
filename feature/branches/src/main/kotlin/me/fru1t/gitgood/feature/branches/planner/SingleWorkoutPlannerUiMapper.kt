package me.fru1t.gitgood.feature.branches.planner

import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.workout.PlannedExerciseItem
import me.fru1t.gitgood.core.contracts.workout.WorkoutPlanProposal
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters

internal object SingleWorkoutPlannerUiMapper {

  const val MIN_DURATION_MINUTES = 15
  const val MAX_DURATION_MINUTES = 180
  const val DEFAULT_DURATION_MINUTES = 45

  fun mapProposal(
    proposal: WorkoutPlanProposal,
    source: PlanSource,
    lockedExerciseIds: Set<String>,
    unitSystem: UnitSystem,
  ): WorkoutPlanProposalUi = WorkoutPlanProposalUi(
    source = source,
    title = proposal.title,
    estimatedDurationMinutes = proposal.estimatedDurationMinutes,
    targetedMuscles = proposal.targetedMuscles.sortedBy { it.ordinal },
    rationale = proposal.rationale,
    exercises = proposal.exercises.map { item ->
      mapExerciseRow(item = item, isLocked = item.exerciseId in lockedExerciseIds, unitSystem = unitSystem)
    },
  )

  private fun mapExerciseRow(
    item: PlannedExerciseItem,
    isLocked: Boolean,
    unitSystem: UnitSystem,
  ): PlannedExerciseRowUi {
    val warmupSuffix = if (item.warmupSetCount > 0) " (+${item.warmupSetCount}W)" else ""
    val rangeLabel = if (item.reactiveGoalMin == item.reactiveGoalMax) {
      "${item.reactiveGoalMin}"
    } else {
      "${item.reactiveGoalMin}–${item.reactiveGoalMax}"
    }
    val setsAndRepRange = "${item.targetSetCount}×$rangeLabel$warmupSuffix"

    val predictedTarget = when {
      item.predictedAnchor != null && item.predictedReactive != null -> {
        val anchorKg = item.predictedAnchor ?: 0.0
        "${UnitFormatters.formatWeight(anchorKg, unitSystem)} × ${item.predictedReactive}"
      }
      item.predictedReactive != null -> "Target: ${item.predictedReactive}"
      else -> null
    }

    return PlannedExerciseRowUi(
      exerciseId = item.exerciseId,
      canonicalName = item.canonicalName,
      setsAndRepRangeLabel = setsAndRepRange,
      predictedTargetLabel = predictedTarget,
      restLabel = "Rest ${UnitFormatters.formatDuration(item.restSeconds)}",
      rationale = item.rationale,
      isLocked = isLocked,
      isSupersetPartner = item.isSupersetPartner,
      supersetGroupIndex = item.supersetGroupIndex,
    )
  }

  /**
   * Ensures any locked exercises from [previousProposal] remain present in [regeneratedProposal]
   * even when a stubbed/remote generator omits a locked item.
   */
  fun mergePreservingLocked(
    previousProposal: WorkoutPlanProposal?,
    regeneratedProposal: WorkoutPlanProposal,
    lockedExerciseIds: Set<String>,
  ): WorkoutPlanProposal {
    if (previousProposal == null || lockedExerciseIds.isEmpty()) return regeneratedProposal
    val returnedIds = regeneratedProposal.exercises.map { it.exerciseId }.toSet()
    val missingLocked = previousProposal.exercises.filter {
      it.exerciseId in lockedExerciseIds && it.exerciseId !in returnedIds
    }
    if (missingLocked.isEmpty()) return regeneratedProposal
    return regeneratedProposal.copy(
      exercises = missingLocked + regeneratedProposal.exercises,
    )
  }

  fun toTemplateDraft(
    name: String,
    proposal: WorkoutPlanProposal,
  ): TemplateDraft = TemplateDraft(
    name = name.trim().ifBlank { proposal.title },
    items = proposal.exercises.map { item ->
      val minGoal = item.reactiveGoalMin.coerceAtLeast(1)
      val maxGoal = item.reactiveGoalMax.coerceAtLeast(minGoal)
      TemplateItemDraft(
        itemType = TemplateItemType.EXACT_EXERCISE,
        exerciseId = item.exerciseId,
        targetSetCount = item.targetSetCount.coerceAtLeast(1),
        reactiveGoalMin = minGoal,
        reactiveGoalMax = maxGoal,
        warmupSetCount = item.warmupSetCount.coerceAtLeast(0),
        restSecondsOverride = item.restSeconds,
        supersetGroupId = item.supersetGroupIndex?.let { "ss_$it" },
      )
    },
  )

  fun mapGeminiError(error: AppError): GeminiPlanPanelState.Error = when (error) {
    AppError.AuthUnconfigured -> GeminiPlanPanelState.Error(
      message = "Gemini API key is not configured. Configure it in Settings to generate AI plans; Local Deterministic planning remains 100% available.",
      isAuthError = true,
      isOfflineOrTimeout = false,
      isSchemaInvalid = false,
      error = error,
    )

    AppError.AuthInvalid -> GeminiPlanPanelState.Error(
      message = "Configured Gemini API key was rejected. Verify your key in Settings.",
      isAuthError = true,
      isOfflineOrTimeout = false,
      isSchemaInvalid = false,
      error = error,
    )

    AppError.Offline -> GeminiPlanPanelState.Error(
      message = "You appear to be offline. Local Deterministic plan remains ready to start or customize.",
      isAuthError = false,
      isOfflineOrTimeout = true,
      isSchemaInvalid = false,
      error = error,
    )

    AppError.Timeout20s -> GeminiPlanPanelState.Error(
      message = "Gemini request timed out after 20 seconds. You can Retry or use the Local Deterministic plan.",
      isAuthError = false,
      isOfflineOrTimeout = true,
      isSchemaInvalid = false,
      error = error,
    )

    AppError.RateLimited -> GeminiPlanPanelState.Error(
      message = "Gemini rate limit reached. Wait a moment and Retry, or use the Local Deterministic plan.",
      isAuthError = false,
      isOfflineOrTimeout = true,
      isSchemaInvalid = false,
      error = error,
    )

    is AppError.SchemaInvalid -> GeminiPlanPanelState.Error(
      message = "AI response failed schema validation (${error.details}). Local Deterministic plan remains usable.",
      isAuthError = false,
      isOfflineOrTimeout = false,
      isSchemaInvalid = true,
      error = error,
    )

    else -> GeminiPlanPanelState.Error(
      message = formatActionError(error),
      isAuthError = false,
      isOfflineOrTimeout = false,
      isSchemaInvalid = false,
      error = error,
    )
  }

  fun formatActionError(error: AppError): String = when (error) {
    is AppError.ValidationError -> error.reason
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} not found."
    AppError.Offline -> "Device is offline."
    AppError.AuthUnconfigured -> "Gemini API key is not configured."
    AppError.AuthInvalid -> "Gemini API key is invalid."
    AppError.RateLimited -> "Gemini rate limit reached."
    AppError.Timeout20s -> "Gemini request timed out after 20s."
    is AppError.SchemaInvalid -> "Invalid AI payload: ${error.details}"
    is AppError.StorageCorrupt -> error.details
    is AppError.UnsupportedSchemaVersion ->
      "Unsupported schema version ${error.found} (max ${error.maxSupported})."
  }
}
