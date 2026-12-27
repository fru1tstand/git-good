package me.fru1t.gitgood.core.testing.gateway

import javax.inject.Inject
import javax.inject.Singleton
import me.fru1t.gitgood.core.contracts.branches.AnonymizedTrainingState
import me.fru1t.gitgood.core.contracts.branches.BranchOutputMode
import me.fru1t.gitgood.core.contracts.branches.BranchPrompt
import me.fru1t.gitgood.core.contracts.branches.BranchProposalDto
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateDto
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateItemDto
import me.fru1t.gitgood.core.contracts.branches.CatalogBenchmarkRef
import me.fru1t.gitgood.core.contracts.branches.ExerciseAssistDto
import me.fru1t.gitgood.core.contracts.branches.ExerciseSeedFields
import me.fru1t.gitgood.core.contracts.branches.GeminiGateway
import me.fru1t.gitgood.core.contracts.branches.WorkoutPlanDto
import me.fru1t.gitgood.core.contracts.branches.WorkoutPlanItemDto
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItemType

/** Recorded invocation parameters for [FakeGeminiGateway.assistExerciseCreation]. */
data class GeminiAssistCall(
  val seedFields: ExerciseSeedFields,
  val freeformDescription: String,
  val benchmarks: List<CatalogBenchmarkRef>,
)

/** Recorded invocation parameters for [FakeGeminiGateway.generateSingleWorkoutPlan]. */
data class GeminiWorkoutPlanCall(
  val constraints: PlannerConstraints,
  val anonymizedState: AnonymizedTrainingState,
  val scope: CatalogScope,
  val refinement: String?,
)

/** Recorded invocation parameters for [FakeGeminiGateway.generateBranchProposal]. */
data class GeminiBranchProposalCall(
  val prompt: BranchPrompt,
  val anonymizedState: AnonymizedTrainingState,
  val refinement: String?,
)

/**
 * Configurable pure-JVM [GeminiGateway] fake supporting canned responses, [AppError] injection,
 * and call-argument recording.
 */
@Singleton
class FakeGeminiGateway(
  var assistResponse: AppResult<ExerciseAssistDto> = AppResult.Ok(defaultExerciseAssistDto()),
  var workoutPlanResponse: AppResult<WorkoutPlanDto> = AppResult.Ok(defaultWorkoutPlanDto()),
  var branchProposalResponse: AppResult<BranchProposalDto> = AppResult.Ok(defaultBranchProposalDto()),
  var testConnectionResponse: AppResult<Unit> = AppResult.Ok(Unit),
) : GeminiGateway {
  @Inject
  constructor() : this(
    assistResponse = AppResult.Ok(defaultExerciseAssistDto()),
  )

  var forcedError: AppError? = null

  val recordedAssistCalls = mutableListOf<GeminiAssistCall>()
  val recordedWorkoutPlanCalls = mutableListOf<GeminiWorkoutPlanCall>()
  val recordedBranchProposalCalls = mutableListOf<GeminiBranchProposalCall>()
  var testConnectionCallCount: Int = 0
    private set

  override suspend fun assistExerciseCreation(
    seedFields: ExerciseSeedFields,
    freeformDescription: String,
    benchmarks: List<CatalogBenchmarkRef>,
  ): AppResult<ExerciseAssistDto> {
    recordedAssistCalls.add(GeminiAssistCall(seedFields, freeformDescription, benchmarks))
    forcedError?.let { return AppResult.Err(it) }
    return assistResponse
  }

  override suspend fun generateSingleWorkoutPlan(
    constraints: PlannerConstraints,
    anonymizedState: AnonymizedTrainingState,
    scope: CatalogScope,
    refinement: String?,
  ): AppResult<WorkoutPlanDto> {
    recordedWorkoutPlanCalls.add(
      GeminiWorkoutPlanCall(constraints, anonymizedState, scope, refinement),
    )
    forcedError?.let { return AppResult.Err(it) }
    return workoutPlanResponse
  }

  override suspend fun generateBranchProposal(
    prompt: BranchPrompt,
    anonymizedState: AnonymizedTrainingState,
    refinement: String?,
  ): AppResult<BranchProposalDto> {
    recordedBranchProposalCalls.add(GeminiBranchProposalCall(prompt, anonymizedState, refinement))
    forcedError?.let { return AppResult.Err(it) }
    return branchProposalResponse
  }

  override suspend fun testConnection(): AppResult<Unit> {
    testConnectionCallCount += 1
    forcedError?.let { return AppResult.Err(it) }
    return testConnectionResponse
  }

  companion object {
    fun defaultExerciseAssistDto(): ExerciseAssistDto = ExerciseAssistDto(
      canonicalName = "Synthetic AI Press",
      synonyms = listOf("AI Bench"),
      movementVerb = MovementVerb.PRESS,
      equipmentType = EquipmentType.DUMBBELL,
      majorSubregionRatios = MajorSubregionRatios(
        majorWeights = mapOf(
          MajorMuscleGroup.CHEST to 1.0,
          MajorMuscleGroup.TRICEPS to 0.5,
        ),
      ),
      measurementProfile = MeasurementProfile(
        anchorDimension = AnchorDimension.WEIGHT,
        anchorUnitClass = AnchorUnitClass.MASS_KG,
        reactiveDimension = ReactiveDimension.REPS,
      ),
      systemicCostFactor = 1.0,
      rationale = "Synthetic canned Gemini exercise assist.",
    )

    fun defaultWorkoutPlanDto(): WorkoutPlanDto = WorkoutPlanDto(
      title = "Synthetic AI Push",
      estimatedDurationMinutes = 45,
      exercises = listOf(
        WorkoutPlanItemDto(
          exerciseId = "ex_press_1",
          displayName = "Synthetic Barbell Press",
          targetSetCount = 3,
          reactiveGoalMin = 8,
          reactiveGoalMax = 12,
        ),
      ),
      targetedMuscles = setOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.TRICEPS),
      rationale = "Synthetic canned Gemini workout plan.",
    )

    fun defaultBranchProposalDto(): BranchProposalDto = BranchProposalDto(
      branchName = "Synthetic AI Upper/Lower",
      outputMode = BranchOutputMode.BRANCH_SKELETON,
      templates = listOf(
        BranchTemplateDto(
          name = "Synthetic Upper A",
          estimatedDurationMinutes = 45,
          targetedMuscles = setOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.BACK),
          items = listOf(
            BranchTemplateItemDto(
              itemType = TemplateItemType.MUSCLE_SLOT,
              slotMajorMuscleId = MajorMuscleGroup.CHEST,
              targetSetCount = 3,
              reactiveGoalMin = 8,
              reactiveGoalMax = 12,
            ),
          ),
        ),
        BranchTemplateDto(
          name = "Synthetic Lower A",
          estimatedDurationMinutes = 45,
          targetedMuscles = setOf(MajorMuscleGroup.LEGS),
          items = listOf(
            BranchTemplateItemDto(
              itemType = TemplateItemType.MUSCLE_SLOT,
              slotMajorMuscleId = MajorMuscleGroup.LEGS,
              targetSetCount = 3,
              reactiveGoalMin = 8,
              reactiveGoalMax = 12,
            ),
          ),
        ),
      ),
      rationale = "Synthetic canned Gemini branch proposal.",
    )
  }
}
