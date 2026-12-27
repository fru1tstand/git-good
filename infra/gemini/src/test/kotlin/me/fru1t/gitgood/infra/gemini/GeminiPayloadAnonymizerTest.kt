package me.fru1t.gitgood.infra.gemini

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import me.fru1t.gitgood.core.contracts.branches.AnonymizedCatalogExercise
import me.fru1t.gitgood.core.contracts.branches.AnonymizedTrainingState
import me.fru1t.gitgood.core.contracts.branches.BranchOutputMode
import me.fru1t.gitgood.core.contracts.branches.BranchPrompt
import me.fru1t.gitgood.core.contracts.branches.CatalogBenchmarkRef
import me.fru1t.gitgood.core.contracts.branches.ExerciseSeedFields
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiPayloadAnonymizerTest {

  @Test
  fun sanitizeUserText_stripsPiiCredentialsAndTimestamps() {
    val raw = "User jane.doe@example.com phone (555) 123-4567 key AIzaSyFakeTestKey1234567890 " +
      "Bearer tok_abc123 https://x.test?key=secret123 on 2026-04-01T14:30:00Z wants hypertrophy"
    val sanitized = GeminiPayloadAnonymizer.sanitizeUserText(raw, redactSecret = "custom_secret_val")

    assertFalse(sanitized.contains("jane.doe@example.com"))
    assertFalse(sanitized.contains("555"))
    assertFalse(sanitized.contains("AIzaSyFakeTestKey"))
    assertFalse(sanitized.contains("tok_abc123"))
    assertFalse(sanitized.contains("secret123"))
    assertFalse(sanitized.contains("2026-04-01"))
    assertTrue(sanitized.contains("wants hypertrophy"))
  }

  @Test
  fun sanitizeJsonObject_stripsRawLogsNotesTimestampsAndCredentialsRecursively() {
    val dirty: JsonObject = buildJsonObject {
      put("exerciseId", "ex_bench")
      put("email", "athlete@example.com")
      put("userName", "Synthetic Athlete")
      put("apiKey", "AIzaFakeKey0000000000000000")
      put("x-goog-api-key", "secret-key")
      put("timestampUtc", 1711929600000L)
      put("localDate", "2026-04-01")
      put("debriefNote", "Left shoulder felt tight")
      put("bodyweightKg", 82.5)
      put(
        "sets",
        buildJsonArray {
          add(buildJsonObject { put("rawAnchor", 100.0); put("rawReactive", 5) })
        },
      )
      put(
        "nested",
        buildJsonObject {
          put("note", "private workout note")
          put("rawAnchor", 135.0)
          put("equipmentType", "BARBELL")
        },
      )
    }

    val cleaned = GeminiPayloadAnonymizer.sanitizeJsonObject(dirty, redactSecret = "secret-key")

    assertEquals("ex_bench", (cleaned["exerciseId"] as JsonPrimitive).content)
    assertFalse("email" in cleaned)
    assertFalse("userName" in cleaned)
    assertFalse("apiKey" in cleaned)
    assertFalse("x-goog-api-key" in cleaned)
    assertFalse("timestampUtc" in cleaned)
    assertFalse("localDate" in cleaned)
    assertFalse("debriefNote" in cleaned)
    assertFalse("bodyweightKg" in cleaned)
    assertFalse("sets" in cleaned)

    val nested = cleaned["nested"]!!.jsonObject
    assertFalse("note" in nested)
    assertFalse("rawAnchor" in nested)
    assertEquals("BARBELL", (nested["equipmentType"] as JsonPrimitive).content)
  }

  @Test
  fun buildWorkoutPlanPayload_respectsCatalogScopeAndSanitizesRefinement() {
    val state = AnonymizedTrainingState(
      muscleFreshness = mapOf(MajorMuscleGroup.CHEST to 0.87654),
      muscleNeglectRatios = mapOf(MajorMuscleGroup.BACK to 1.23456),
      injuredMuscles = setOf(MajorMuscleGroup.SHOULDERS),
      deloadActive = false,
      catalogExercises = listOf(
        AnonymizedCatalogExercise(
          exerciseId = "ex_visible",
          canonicalName = "Synthetic Barbell Bench",
          movementVerb = MovementVerb.PRESS,
          equipmentType = EquipmentType.BARBELL,
          primaryMuscles = setOf(MajorMuscleGroup.CHEST),
          reactiveDimension = ReactiveDimension.REPS,
          isHidden = false,
        ),
        AnonymizedCatalogExercise(
          exerciseId = "ex_hidden",
          canonicalName = "Synthetic Hidden Fly",
          movementVerb = MovementVerb.FLY,
          equipmentType = EquipmentType.DUMBBELL,
          primaryMuscles = setOf(MajorMuscleGroup.CHEST),
          reactiveDimension = ReactiveDimension.REPS,
          isHidden = true,
        ),
      ),
    )

    val enabledOnlyPayload = GeminiPayloadAnonymizer.buildWorkoutPlanPayload(
      constraints = PlannerConstraints(
        targetDurationMinutes = 45,
        targetMuscles = setOf(MajorMuscleGroup.CHEST),
        availableEquipment = setOf(EquipmentType.BARBELL),
        catalogScope = CatalogScope.ENABLED_ONLY,
      ),
      anonymizedState = state,
      scope = CatalogScope.ENABLED_ONLY,
      refinement = "Focus on chest, contact me@test.org",
      redactSecret = "my-secret",
    )

    assertEquals(listOf("ex_visible"), enabledOnlyPayload.catalogExercises.map { it.exerciseId })
    assertEquals(0.877, enabledOnlyPayload.muscleFreshness[MajorMuscleGroup.CHEST]!!, 1e-6)
    assertFalse(enabledOnlyPayload.refinement!!.contains("me@test.org"))

    val fullPayload = GeminiPayloadAnonymizer.buildWorkoutPlanPayload(
      constraints = PlannerConstraints(targetDurationMinutes = 45, catalogScope = CatalogScope.FULL_CATALOG_AND_WEB),
      anonymizedState = state,
      scope = CatalogScope.FULL_CATALOG_AND_WEB,
      refinement = null,
    )
    assertEquals(2, fullPayload.catalogExercises.size)
  }

  @Test
  fun buildBranchAndAssistPayloads_sanitizePromptTexts() {
    val state = AnonymizedTrainingState(
      muscleFreshness = mapOf(MajorMuscleGroup.LEGS to 0.9),
      muscleNeglectRatios = mapOf(MajorMuscleGroup.LEGS to 1.0),
    )
    val branchPayload = GeminiPayloadAnonymizer.buildBranchProposalPayload(
      prompt = BranchPrompt(
        outputMode = BranchOutputMode.BRANCH_SKELETON,
        templateCount = 4,
        goalPrompt = "Upper/lower split for 2026-05-01 key AIzaFakeKey999999999999999",
      ),
      anonymizedState = state,
      refinement = "Swap day 2 email user@domain.com",
    )
    assertFalse(branchPayload.goalPrompt.contains("AIzaFakeKey"))
    assertFalse(branchPayload.goalPrompt.contains("2026-05-01"))
    assertFalse(branchPayload.refinement!!.contains("user@domain.com"))

    val assistPayload = GeminiPayloadAnonymizer.buildExerciseAssistPayload(
      seedFields = ExerciseSeedFields(name = "Cable Curl user@domain.com"),
      freeformDescription = "Single-arm cable curl with key secret_tok",
      benchmarks = listOf(
        CatalogBenchmarkRef(
          exerciseId = "ex_curl",
          canonicalName = "Barbell Curl",
          movementVerb = MovementVerb.CURL,
          equipmentType = EquipmentType.BARBELL,
          majorSubregionRatios = MajorSubregionRatios(mapOf(MajorMuscleGroup.BICEPS to 1.0)),
          measurementProfile = MeasurementProfile(
            anchorDimension = AnchorDimension.WEIGHT,
            anchorUnitClass = AnchorUnitClass.MASS_KG,
            reactiveDimension = ReactiveDimension.REPS,
          ),
          systemicCostFactor = 0.8555,
        ),
      ),
      redactSecret = "secret_tok",
    )
    assertFalse(assistPayload.seedName!!.contains("user@domain.com"))
    assertFalse(assistPayload.freeformDescription.contains("secret_tok"))
    assertEquals(0.856, assistPayload.benchmarks.single().systemicCostFactor, 1e-6)
  }
}
