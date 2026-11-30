package me.fru1t.gitgood.infra.gemini

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.branches.BranchOutputMode
import me.fru1t.gitgood.core.contracts.branches.BranchProposalDto
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateDto
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateItemDto
import me.fru1t.gitgood.core.contracts.branches.ExerciseAssistDto
import me.fru1t.gitgood.core.contracts.branches.WorkoutPlanDto
import me.fru1t.gitgood.core.contracts.branches.WorkoutPlanItemDto
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.testing.gateway.FakeGeminiGateway
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiResponseValidatorTest {

  private val json = Json { ignoreUnknownKeys = true }
  private val validator = GeminiResponseValidator(json)

  private fun wrapCandidate(innerText: String): String = json.encodeToString(
    GeminiGenerateContentResponse(
      candidates = listOf(
        GeminiCandidate(
          content = GeminiContent(role = "model", parts = listOf(GeminiPart(text = innerText))),
          finishReason = "STOP",
        ),
      ),
    ),
  )

  @Test
  fun parseWorkoutPlan_rejectsMalformedJsonAndEmptyText() {
    val malformed = validator.parseAndValidateWorkoutPlan(wrapCandidate("{not valid json"))
    assertTrue((malformed as AppResult.Err).error is AppError.SchemaInvalid)

    val emptyText = validator.parseAndValidateWorkoutPlan(wrapCandidate("   "))
    assertTrue((emptyText as AppResult.Err).error is AppError.SchemaInvalid)

    val emptyBody = validator.parseAndValidateWorkoutPlan("")
    assertTrue((emptyBody as AppResult.Err).error is AppError.SchemaInvalid)
  }

  @Test
  fun parseExerciseAssist_rejectsBlankNameInvalidTaxonomyAndBadRatios() {
    val invalidEnumJson = """
      {
        "canonicalName": "Synthetic Press",
        "movementVerb": "INVALID_VERB",
        "equipmentType": "BARBELL",
        "majorSubregionRatios": {"majorWeights": {"CHEST": 1.0}},
        "measurementProfile": {"anchorDimension": "LOAD", "anchorUnitClass": "MASS_KG", "reactiveDimension": "REPS"},
        "systemicCostFactor": 1.0
      }
    """.trimIndent()
    val enumResult = validator.parseAndValidateExerciseAssist(wrapCandidate(invalidEnumJson))
    assertTrue((enumResult as AppResult.Err).error is AppError.SchemaInvalid)

    val blankName = FakeGeminiGateway.defaultExerciseAssistDto().copy(canonicalName = "   ")
    assertTrue((validator.validateExerciseAssist(blankName) as AppResult.Err).error is AppError.SchemaInvalid)

    val badRatios = FakeGeminiGateway.defaultExerciseAssistDto().copy(
      majorSubregionRatios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CHEST to 0.5)),
    )
    assertTrue((validator.validateExerciseAssist(badRatios) as AppResult.Err).error is AppError.SchemaInvalid)
  }

  @Test
  fun validateWorkoutPlan_rejectsBlankDisplayNameAndInvalidTargets() {
    val valid = FakeGeminiGateway.defaultWorkoutPlanDto()
    assertTrue(validator.validateWorkoutPlan(valid) is AppResult.Ok)

    val blankItemName = valid.copy(
      exercises = listOf(valid.exercises.first().copy(displayName = "")),
    )
    assertTrue((validator.validateWorkoutPlan(blankItemName) as AppResult.Err).error is AppError.SchemaInvalid)

    val invertedReps = valid.copy(
      exercises = listOf(valid.exercises.first().copy(reactiveGoalMin = 12, reactiveGoalMax = 8)),
    )
    assertTrue((validator.validateWorkoutPlan(invertedReps) as AppResult.Err).error is AppError.SchemaInvalid)
  }

  @Test
  fun validateBranchProposal_enforces2To7TemplatesAndValidSubRegions() {
    val sampleTemplate = FakeGeminiGateway.defaultBranchProposalDto().templates.first()

    val oneTemplate = BranchProposalDto(
      branchName = "Too Small",
      outputMode = BranchOutputMode.BRANCH_SKELETON,
      templates = listOf(sampleTemplate),
      rationale = "Synthetic",
    )
    assertTrue((validator.validateBranchProposal(oneTemplate) as AppResult.Err).error is AppError.SchemaInvalid)

    val eightTemplates = BranchProposalDto(
      branchName = "Too Big",
      outputMode = BranchOutputMode.BRANCH_SKELETON,
      templates = List(8) { idx -> sampleTemplate.copy(name = "Day ${idx + 1}") },
      rationale = "Synthetic",
    )
    assertTrue((validator.validateBranchProposal(eightTemplates) as AppResult.Err).error is AppError.SchemaInvalid)

    val twoTemplates = BranchProposalDto(
      branchName = "Valid 2",
      outputMode = BranchOutputMode.BRANCH_SKELETON,
      templates = List(2) { idx -> sampleTemplate.copy(name = "Day ${idx + 1}") },
      rationale = "Synthetic",
    )
    assertEquals(2, (validator.validateBranchProposal(twoTemplates) as AppResult.Ok).value.templates.size)

    val sevenTemplates = BranchProposalDto(
      branchName = "Valid 7",
      outputMode = BranchOutputMode.BRANCH_SKELETON,
      templates = List(7) { idx -> sampleTemplate.copy(name = "Day ${idx + 1}") },
      rationale = "Synthetic",
    )
    assertEquals(7, (validator.validateBranchProposal(sevenTemplates) as AppResult.Ok).value.templates.size)

    val blankTemplateName = twoTemplates.copy(
      templates = listOf(sampleTemplate.copy(name = " "), sampleTemplate),
    )
    assertTrue((validator.validateBranchProposal(blankTemplateName) as AppResult.Err).error is AppError.SchemaInvalid)

    val mismatchedSubRegion = twoTemplates.copy(
      templates = listOf(
        BranchTemplateDto(
          name = "Bad Slot",
          estimatedDurationMinutes = 40,
          targetedMuscles = setOf(MajorMuscleGroup.CHEST),
          items = listOf(
            BranchTemplateItemDto(
              itemType = TemplateItemType.MUSCLE_SLOT,
              slotMajorMuscleId = MajorMuscleGroup.CHEST,
              slotSubRegionId = MuscleSubRegion.QUADS,
              targetSetCount = 3,
              reactiveGoalMin = 8,
              reactiveGoalMax = 12,
            ),
          ),
        ),
        sampleTemplate,
      ),
    )
    assertTrue((validator.validateBranchProposal(mismatchedSubRegion) as AppResult.Err).error is AppError.SchemaInvalid)
  }

  @Test
  fun parseWorkoutPlan_acceptsValidEnvelopeAndIgnoresUnknownKeys() {
    val validDto: WorkoutPlanDto = FakeGeminiGateway.defaultWorkoutPlanDto().copy(
      exercises = listOf(
        WorkoutPlanItemDto(
          proposedNewExercise = ExerciseAssistDto(
            canonicalName = "Synthetic Incline Press",
            movementVerb = MovementVerb.PRESS,
            equipmentType = EquipmentType.DUMBBELL,
            majorSubregionRatios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CHEST to 1.0)),
            measurementProfile = MeasurementProfile(
              anchorDimension = AnchorDimension.LOAD,
              anchorUnitClass = AnchorUnitClass.MASS_KG,
              reactiveDimension = ReactiveDimension.REPS,
            ),
            systemicCostFactor = 1.0,
          ),
          displayName = "Synthetic Incline Press",
          targetSetCount = 3,
          reactiveGoalMin = 8,
          reactiveGoalMax = 12,
        ),
      ),
    )
    val payloadJson = json.encodeToString(validDto).dropLast(1) + """, "extraFieldFromGemini": 42}"""
    val result = validator.parseAndValidateWorkoutPlan(wrapCandidate(payloadJson))
    assertTrue(result is AppResult.Ok)
  }
}
