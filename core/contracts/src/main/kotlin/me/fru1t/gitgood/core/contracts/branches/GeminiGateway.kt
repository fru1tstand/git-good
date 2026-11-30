package me.fru1t.gitgood.core.contracts.branches

import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints

/**
 * API-key-only, unary structured JSON gateway to Gemini (`:infra:gemini`, 20s timeout).
 * All outbound payloads pass through `GeminiPayloadAnonymizer` and never carry raw logs or PII.
 */
interface GeminiGateway {
  suspend fun assistExerciseCreation(
    seedFields: ExerciseSeedFields,
    freeformDescription: String,
    benchmarks: List<CatalogBenchmarkRef>,
  ): AppResult<ExerciseAssistDto>

  suspend fun generateSingleWorkoutPlan(
    constraints: PlannerConstraints,
    anonymizedState: AnonymizedTrainingState,
    scope: CatalogScope,
    refinement: String? = null,
  ): AppResult<WorkoutPlanDto>

  suspend fun generateBranchProposal(
    prompt: BranchPrompt,
    anonymizedState: AnonymizedTrainingState,
    refinement: String? = null,
  ): AppResult<BranchProposalDto>

  suspend fun testConnection(): AppResult<Unit>
}
