package me.fru1t.gitgood.core.contracts.branches

import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.contracts.workout.WorkoutPlanProposal

/**
 * Generates competing single-workout plans (offline Local Deterministic vs. optional Gemini AI)
 * and full `2..7` template Gemini Branch proposals (`Views 16–17`).
 */
interface PlanWorkoutUseCase {
  suspend fun generateLocal(constraints: PlannerConstraints): WorkoutPlanProposal

  suspend fun generateGemini(
    constraints: PlannerConstraints,
    refinement: String? = null,
  ): AppResult<WorkoutPlanProposal>

  suspend fun generateBranchGemini(
    prompt: BranchPrompt,
    refinement: String? = null,
  ): AppResult<BranchProposal>
}
