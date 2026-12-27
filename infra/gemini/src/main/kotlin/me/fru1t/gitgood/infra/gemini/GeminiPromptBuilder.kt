package me.fru1t.gitgood.infra.gemini

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.BODYWEIGHT_FRACTION_TIERS
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItemType

/** Builds structured-JSON [GeminiGenerateContentRequest] payloads for Gemini `v1beta`. */
internal object GeminiPromptBuilder {

  private val TAXONOMY_SPEC: String by lazy {
    """
    |Allowed enum literals (EXACT uppercase strings):
    |- MovementVerb: ${MovementVerb.entries.joinToString()}
    |- EquipmentType: ${EquipmentType.entries.joinToString()}
    |- LoadMode: ${LoadMode.entries.joinToString()}
    |- FixtureTag: ${FixtureTag.entries.joinToString()}
    |- MajorMuscleGroup: ${MajorMuscleGroup.entries.joinToString()}
    |- MuscleSubRegion: ${MuscleSubRegion.entries.joinToString { "${it.name}(${it.parentGroup.name})" }}
    |- CardioZone: ${CardioZone.entries.joinToString()}
    |- AnchorDimension: ${AnchorDimension.entries.joinToString()}
    |- AnchorUnitClass: ${AnchorUnitClass.entries.joinToString()}
    |- ReactiveDimension: ${ReactiveDimension.entries.joinToString()}
    |- MetricDimension: ${MetricDimension.entries.joinToString()}
    |- FocusPriority: ${FocusPriority.entries.joinToString()}
    |- TemplateItemType: ${TemplateItemType.entries.joinToString()}
    |- BranchOutputMode: BRANCH_SKELETON, COMPLETE_BRANCH
    """.trimMargin()
  }

  private val EXERCISE_ASSIST_SCHEMA = """
    |Return ONLY a single JSON object matching ExerciseAssistDto:
    |{
    |  "canonicalName": string (non-blank),
    |  "synonyms": string[],
    |  "movementVerb": MovementVerb,
    |  "equipmentType": EquipmentType,
    |  "defaultLoadMode": LoadMode,
    |  "bodyweightFraction": number (strictly one of: ${BODYWEIGHT_FRACTION_TIERS.joinToString(" | ")}),
    |  "fixtures": FixtureTag[],
    |  "majorSubregionRatios": {
    |    "majorWeights": { MajorMuscleGroup: number (strictly 1 primary=1.0; secondary strictly 0.5 synergist or 0.25 stabilizer) },
    |    "subRegionShares": { MajorMuscleGroup: { MuscleSubRegion: number (per-group values sum to 1.0) } }
    |  },
    |  "measurementProfile": {
    |    "anchorDimension": AnchorDimension,
    |    "anchorUnitClass": AnchorUnitClass,
    |    "reactiveDimension": ReactiveDimension,
    |    "pinnedTrackedDimensions": MetricDimension[]
    |  },
    |  "systemicCostFactor": number (in 0.5..2.0),
    |  "setupNotes": string | null,
    |  "defaultRestSeconds": int | null (positive if set),
    |  "rationale": string
    |}
    """.trimMargin()

  fun buildExerciseAssistRequest(
    payload: AnonymizedExerciseAssistPayload,
    json: Json,
    redactSecret: String? = null,
  ): GeminiGenerateContentRequest {
    val sanitizedPayload = GeminiPayloadAnonymizer.sanitizeJsonObject(
      json.encodeToJsonElement(payload).jsonObject,
      redactSecret = redactSecret,
    )
    val systemPrompt = """
      |You are an exercise taxonomy assistant. Output strictly valid JSON with no markdown fences.
      |$TAXONOMY_SPEC
      |$EXERCISE_ASSIST_SCHEMA
      """.trimMargin()
    val userPrompt = "Input (anonymized):\n${json.encodeToString(sanitizedPayload)}"
    return buildRequest(systemPrompt, userPrompt, maxOutputTokens = 2_048)
  }

  fun buildWorkoutPlanRequest(
    payload: AnonymizedWorkoutPlanPayload,
    json: Json,
    redactSecret: String? = null,
  ): GeminiGenerateContentRequest {
    val sanitizedPayload = GeminiPayloadAnonymizer.sanitizeJsonObject(
      json.encodeToJsonElement(payload).jsonObject,
      redactSecret = redactSecret,
    )
    val systemPrompt = """
      |You are a workout planning assistant. Output strictly valid JSON with no markdown fences.
      |Respect injuredMuscles, availableEquipment, lockedExerciseIds, excludedExerciseIds, and catalogScope.
      |If catalogScope is ENABLED_ONLY, use ONLY exerciseId values from catalogExercises (proposedNewExercise must be null).
      |$TAXONOMY_SPEC
      |Return ONLY a single JSON object matching WorkoutPlanDto:
      |{
      |  "title": string (non-blank),
      |  "estimatedDurationMinutes": int (> 0),
      |  "exercises": [
      |    {
      |      "exerciseId": string | null,
      |      "proposedNewExercise": ExerciseAssistDto | null,
      |      "displayName": string (non-blank),
      |      "targetSetCount": int (>= 1),
      |      "warmupSetCount": int (>= 0),
      |      "reactiveGoalMin": int (>= 1),
      |      "reactiveGoalMax": int (>= reactiveGoalMin),
      |      "restSeconds": int (>= 0),
      |      "supersetGroupIndex": int | null,
      |      "rationale": string | null
      |    }
      |  ],
      |  "targetedMuscles": MajorMuscleGroup[] (non-empty),
      |  "rationale": string (non-blank)
      |}
      """.trimMargin()
    val userPrompt = "Constraints & anonymized state:\n${json.encodeToString(sanitizedPayload)}"
    return buildRequest(systemPrompt, userPrompt, maxOutputTokens = 4_096)
  }

  fun buildBranchProposalRequest(
    payload: AnonymizedBranchProposalPayload,
    json: Json,
    redactSecret: String? = null,
  ): GeminiGenerateContentRequest {
    val sanitizedPayload = GeminiPayloadAnonymizer.sanitizeJsonObject(
      json.encodeToJsonElement(payload).jsonObject,
      redactSecret = redactSecret,
    )
    val systemPrompt = """
      |You are a multi-day training split architect. Output strictly valid JSON with no markdown fences.
      |You MUST return exactly ${payload.templateCount} templates (strictly between 2 and 7 templates).
      |If outputMode is BRANCH_SKELETON, prefer MUSCLE_SLOT (with slotMajorMuscleId and optional slotSubRegionId / slotMovementVerb) or FAMILY_SLOT (with slotFamilyId).
      |If outputMode is COMPLETE_BRANCH, use EXACT_EXERCISE items referencing catalogExercises (or proposedNewExercise only when catalogScope is FULL_CATALOG_AND_WEB).
      |$TAXONOMY_SPEC
      |Return ONLY a single JSON object matching BranchProposalDto:
      |{
      |  "branchName": string (non-blank),
      |  "outputMode": "${payload.outputMode.name}",
      |  "templates": [
      |    {
      |      "name": string (non-blank),
      |      "estimatedDurationMinutes": int (> 0),
      |      "targetedMuscles": MajorMuscleGroup[] (non-empty),
      |      "items": [
      |        {
      |          "itemType": "EXACT_EXERCISE" | "MUSCLE_SLOT" | "FAMILY_SLOT",
      |          "exerciseId": string | null,
      |          "proposedNewExercise": ExerciseAssistDto | null,
      |          "slotFamilyId": string | null,
      |          "slotMajorMuscleId": MajorMuscleGroup | null,
      |          "slotSubRegionId": MuscleSubRegion | null,
      |          "slotMovementVerb": MovementVerb | null,
      |          "customSectionTitle": string | null,
      |          "targetSetCount": int (>= 1),
      |          "reactiveGoalMin": int (>= 1),
      |          "reactiveGoalMax": int (>= reactiveGoalMin),
      |          "warmupSetCount": int (>= 0),
      |          "restSecondsOverride": int | null,
      |          "supersetGroupIndex": int | null,
      |          "targetZone": CardioZone | null
      |        }
      |      ],
      |      "rationale": string | null
      |    }
      |  ],
      |  "focusOverrides": { MajorMuscleGroup: FocusPriority },
      |  "rationale": string (non-blank)
      |}
      """.trimMargin()
    val userPrompt = "Branch prompt & anonymized state:\n${json.encodeToString(sanitizedPayload)}"
    return buildRequest(systemPrompt, userPrompt, maxOutputTokens = 8_192)
  }

  fun buildTestConnectionRequest(): GeminiGenerateContentRequest = buildRequest(
    systemPrompt = "Output strictly valid JSON.",
    userPrompt = """Return {"ok": true}.""",
    maxOutputTokens = 32,
  )

  private fun buildRequest(
    systemPrompt: String,
    userPrompt: String,
    maxOutputTokens: Int,
  ): GeminiGenerateContentRequest = GeminiGenerateContentRequest(
    systemInstruction = GeminiContent(parts = listOf(GeminiPart(text = systemPrompt))),
    contents = listOf(GeminiContent(role = "user", parts = listOf(GeminiPart(text = userPrompt)))),
    generationConfig = GeminiGenerationConfig(
      responseMimeType = "application/json",
      temperature = 0.2,
      maxOutputTokens = maxOutputTokens,
    ),
  )
}
