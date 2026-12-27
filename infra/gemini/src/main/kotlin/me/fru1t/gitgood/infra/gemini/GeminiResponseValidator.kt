package me.fru1t.gitgood.infra.gemini

import kotlin.math.abs
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import me.fru1t.gitgood.core.contracts.branches.BranchProposalDto
import me.fru1t.gitgood.core.contracts.branches.ExerciseAssistDto
import me.fru1t.gitgood.core.contracts.branches.WorkoutPlanDto
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.BODYWEIGHT_FRACTION_TIERS
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Strict post-response schema validator for Gemini `generateContent` JSON responses.
 * Extracts `candidates[0].content.parts[0].text` and rejects malformed JSON, blank names,
 * invalid taxonomy/enum values, or branch responses outside `2..7` templates with
 * [AppError.SchemaInvalid].
 */
internal class GeminiResponseValidator(
  private val json: Json,
) {

  fun parseAndValidateExerciseAssist(responseBody: String): AppResult<ExerciseAssistDto> =
    decodeCandidatePayload<ExerciseAssistDto>(responseBody).let { decoded ->
      when (decoded) {
        is AppResult.Err -> decoded
        is AppResult.Ok -> validateExerciseAssist(decoded.value)
      }
    }

  fun parseAndValidateWorkoutPlan(responseBody: String): AppResult<WorkoutPlanDto> =
    decodeCandidatePayload<WorkoutPlanDto>(responseBody).let { decoded ->
      when (decoded) {
        is AppResult.Err -> decoded
        is AppResult.Ok -> validateWorkoutPlan(decoded.value)
      }
    }

  fun parseAndValidateBranchProposal(responseBody: String): AppResult<BranchProposalDto> =
    decodeCandidatePayload<BranchProposalDto>(responseBody).let { decoded ->
      when (decoded) {
        is AppResult.Err -> decoded
        is AppResult.Ok -> validateBranchProposal(decoded.value)
      }
    }

  fun parseAndValidateConnectionProbe(responseBody: String): AppResult<Unit> =
    decodeCandidatePayload<JsonObject>(responseBody).let { decoded ->
      when (decoded) {
        is AppResult.Err -> decoded
        is AppResult.Ok -> AppResult.Ok(Unit)
      }
    }

  fun validateExerciseAssist(dto: ExerciseAssistDto): AppResult<ExerciseAssistDto> {
    if (dto.canonicalName.isBlank()) {
      return schemaError("Exercise canonicalName must not be blank.")
    }
    if (dto.synonyms.any { it.isBlank() }) {
      return schemaError("Exercise '${dto.canonicalName}' contains a blank synonym.")
    }
    if (!dto.majorSubregionRatios.isValid()) {
      return schemaError("Exercise '${dto.canonicalName}' has invalid majorSubregionRatios.")
    }
    if (!dto.bodyweightFraction.isFinite() ||
      BODYWEIGHT_FRACTION_TIERS.none { abs(dto.bodyweightFraction - it) <= 1e-6 }
    ) {
      return schemaError(
        "Exercise '${dto.canonicalName}' bodyweightFraction must be one of $BODYWEIGHT_FRACTION_TIERS.",
      )
    }
    val minCost = XpEconomyConfig.Default.minSystemicCostFactor
    val maxCost = XpEconomyConfig.Default.maxSystemicCostFactor
    if (!dto.systemicCostFactor.isFinite() || dto.systemicCostFactor !in minCost..maxCost) {
      return schemaError(
        "Exercise '${dto.canonicalName}' systemicCostFactor must be in $minCost..$maxCost.",
      )
    }
    val defaultRest = dto.defaultRestSeconds
    if (defaultRest != null && defaultRest <= 0) {
      return schemaError("Exercise '${dto.canonicalName}' defaultRestSeconds must be positive.")
    }
    return AppResult.Ok(dto)
  }

  fun validateWorkoutPlan(dto: WorkoutPlanDto): AppResult<WorkoutPlanDto> {
    if (dto.title.isBlank()) {
      return schemaError("Workout plan title must not be blank.")
    }
    if (dto.estimatedDurationMinutes <= 0) {
      return schemaError("Workout plan estimatedDurationMinutes must be positive.")
    }
    if (dto.exercises.isEmpty()) {
      return schemaError("Workout plan must contain at least one exercise.")
    }
    if (dto.targetedMuscles.isEmpty()) {
      return schemaError("Workout plan targetedMuscles must not be empty.")
    }
    if (dto.rationale.isBlank()) {
      return schemaError("Workout plan rationale must not be blank.")
    }
    for (item in dto.exercises) {
      if (item.displayName.isBlank()) {
        return schemaError("Workout plan item displayName must not be blank.")
      }
      if (item.targetSetCount < 1) {
        return schemaError("Workout plan item '${item.displayName}' targetSetCount must be >= 1.")
      }
      if (item.warmupSetCount < 0) {
        return schemaError("Workout plan item '${item.displayName}' warmupSetCount must be >= 0.")
      }
      if (item.reactiveGoalMin < 1 || item.reactiveGoalMin > item.reactiveGoalMax) {
        return schemaError("Workout plan item '${item.displayName}' has invalid reactiveGoal range.")
      }
      if (item.restSeconds < 0) {
        return schemaError("Workout plan item '${item.displayName}' restSeconds must be >= 0.")
      }
      if (item.exerciseId.isNullOrBlank() && item.proposedNewExercise == null) {
        return schemaError("Workout plan item '${item.displayName}' lacks exerciseId and proposedNewExercise.")
      }
      val proposed = item.proposedNewExercise
      if (proposed != null) {
        val nested = validateExerciseAssist(proposed)
        if (nested is AppResult.Err) return nested
      }
    }
    return AppResult.Ok(dto)
  }

  fun validateBranchProposal(dto: BranchProposalDto): AppResult<BranchProposalDto> {
    if (dto.branchName.isBlank()) {
      return schemaError("Branch proposal branchName must not be blank.")
    }
    if (dto.templates.size !in 2..7) {
      return schemaError("Branch proposal must contain 2..7 templates, got ${dto.templates.size}.")
    }
    if (dto.rationale.isBlank()) {
      return schemaError("Branch proposal rationale must not be blank.")
    }
    for (tpl in dto.templates) {
      if (tpl.name.isBlank()) {
        return schemaError("Branch template name must not be blank.")
      }
      if (tpl.estimatedDurationMinutes <= 0) {
        return schemaError("Branch template '${tpl.name}' estimatedDurationMinutes must be positive.")
      }
      if (tpl.targetedMuscles.isEmpty()) {
        return schemaError("Branch template '${tpl.name}' targetedMuscles must not be empty.")
      }
      if (tpl.items.isEmpty()) {
        return schemaError("Branch template '${tpl.name}' must contain at least one item.")
      }
      for (item in tpl.items) {
        if (item.targetSetCount < 1) {
          return schemaError("Branch template '${tpl.name}' item targetSetCount must be >= 1.")
        }
        if (item.warmupSetCount < 0) {
          return schemaError("Branch template '${tpl.name}' item warmupSetCount must be >= 0.")
        }
        if (item.reactiveGoalMin < 1 || item.reactiveGoalMin > item.reactiveGoalMax) {
          return schemaError("Branch template '${tpl.name}' item has invalid reactiveGoal range.")
        }
        val restOverride = item.restSecondsOverride
        if (restOverride != null && restOverride < 0) {
          return schemaError("Branch template '${tpl.name}' item restSecondsOverride must be >= 0.")
        }
        when (item.itemType) {
          TemplateItemType.MUSCLE_SLOT -> {
            val major = item.slotMajorMuscleId
              ?: return schemaError("Branch template '${tpl.name}' MUSCLE_SLOT item missing slotMajorMuscleId.")
            val sub = item.slotSubRegionId
            if (sub != null && sub.parentGroup != major) {
              return schemaError(
                "Branch template '${tpl.name}' sub-region ${sub.name} does not belong to ${major.name}.",
              )
            }
          }
          TemplateItemType.FAMILY_SLOT -> {
            if (item.slotFamilyId.isNullOrBlank()) {
              return schemaError("Branch template '${tpl.name}' FAMILY_SLOT item missing slotFamilyId.")
            }
          }
          TemplateItemType.EXACT_EXERCISE -> {
            if (item.exerciseId.isNullOrBlank() && item.proposedNewExercise == null) {
              return schemaError(
                "Branch template '${tpl.name}' EXACT_EXERCISE item lacks exerciseId and proposedNewExercise.",
              )
            }
          }
        }
        val proposed = item.proposedNewExercise
        if (proposed != null) {
          val nested = validateExerciseAssist(proposed)
          if (nested is AppResult.Err) return nested
        }
      }
    }
    return AppResult.Ok(dto)
  }

  private inline fun <reified T> decodeCandidatePayload(responseBody: String): AppResult<T> {
    if (responseBody.isBlank()) {
      return schemaError("Gemini returned an empty response body.")
    }
    val envelope = try {
      json.decodeFromString<GeminiGenerateContentResponse>(responseBody)
    } catch (e: SerializationException) {
      return schemaError("Malformed Gemini response envelope: ${e.message ?: "parse error"}")
    } catch (e: IllegalArgumentException) {
      return schemaError("Invalid Gemini response envelope: ${e.message ?: "parse error"}")
    }

    val blockReason = envelope.promptFeedback?.blockReason
    if (!blockReason.isNullOrBlank()) {
      return schemaError("Gemini blocked generation: $blockReason")
    }

    val firstCandidate = envelope.candidates.firstOrNull()
      ?: return schemaError("Gemini response contained no candidates.")
    val candidateText = firstCandidate.content?.parts?.firstOrNull()?.text?.trim()
    if (candidateText.isNullOrEmpty()) {
      return schemaError("Gemini candidate contained empty text at candidates[0].content.parts[0].text.")
    }

    return try {
      AppResult.Ok(json.decodeFromString<T>(candidateText))
    } catch (e: SerializationException) {
      schemaError("Malformed Gemini JSON payload: ${e.message ?: "schema mismatch"}")
    } catch (e: IllegalArgumentException) {
      schemaError("Invalid Gemini JSON payload: ${e.message ?: "schema mismatch"}")
    }
  }

  private fun schemaError(details: String): AppResult.Err =
    AppResult.Err(AppError.SchemaInvalid(details))
}
