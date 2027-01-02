package me.fru1t.gitgood.infra.gemini

import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.branches.AnonymizedTrainingState
import me.fru1t.gitgood.core.contracts.branches.BranchOutputMode
import me.fru1t.gitgood.core.contracts.branches.BranchPrompt
import me.fru1t.gitgood.core.contracts.branches.ExerciseSeedFields
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiPromptBuilderTest {

  private val json = Json { ignoreUnknownKeys = true }

  @Test
  fun promptBuilder_includes3TierCreditsBodyweightFractionAndFamilySlot() {
    val assistPayload = GeminiPayloadAnonymizer.buildExerciseAssistPayload(
      seedFields = ExerciseSeedFields(name = "Synthetic Press"),
      freeformDescription = "Chest press",
      benchmarks = emptyList(),
    )
    val assistReq = GeminiPromptBuilder.buildExerciseAssistRequest(assistPayload, json)
    val assistSystem = assistReq.systemInstruction?.parts?.single()?.text.orEmpty()
    assertTrue(assistSystem.contains("bodyweightFraction"))
    assertTrue(assistSystem.contains("defaultLoadMode"))
    assertTrue(assistSystem.contains("0.5 synergist or 0.25 stabilizer"))
    assertFalse(assistSystem.contains("isBodyweightRelative"))

    val branchPayload = GeminiPayloadAnonymizer.buildBranchProposalPayload(
      prompt = BranchPrompt(
        outputMode = BranchOutputMode.BRANCH_SKELETON,
        templateCount = 2,
        goalPrompt = "Balanced split",
      ),
      anonymizedState = AnonymizedTrainingState(emptyMap(), emptyMap()),
      refinement = null,
    )
    val branchReq = GeminiPromptBuilder.buildBranchProposalRequest(branchPayload, json)
    val branchSystem = branchReq.systemInstruction?.parts?.single()?.text.orEmpty()
    assertTrue(branchSystem.contains("FAMILY_SLOT"))
    assertTrue(branchSystem.contains("slotFamilyId"))
    assertTrue(branchSystem.contains("targetZone"))
    assertFalse(branchSystem.contains("supersetGroupIndex"))

    val workoutPayload = GeminiPayloadAnonymizer.buildWorkoutPlanPayload(
      constraints = PlannerConstraints(targetDurationMinutes = 45),
      anonymizedState = AnonymizedTrainingState(emptyMap(), emptyMap()),
      scope = CatalogScope.ENABLED_ONLY,
      refinement = null,
    )
    val workoutReq = GeminiPromptBuilder.buildWorkoutPlanRequest(workoutPayload, json)
    val workoutSystem = workoutReq.systemInstruction?.parts?.single()?.text.orEmpty()
    assertFalse(workoutSystem.contains("supersetGroupIndex"))
  }
}
