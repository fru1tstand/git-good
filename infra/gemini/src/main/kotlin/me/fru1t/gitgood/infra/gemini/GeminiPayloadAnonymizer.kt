package me.fru1t.gitgood.infra.gemini

import kotlin.math.roundToInt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import me.fru1t.gitgood.core.contracts.branches.AnonymizedCatalogExercise
import me.fru1t.gitgood.core.contracts.branches.AnonymizedTrainingState
import me.fru1t.gitgood.core.contracts.branches.BranchPrompt
import me.fru1t.gitgood.core.contracts.branches.CatalogBenchmarkRef
import me.fru1t.gitgood.core.contracts.branches.ExerciseSeedFields
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.contracts.workout.PlannerConstraints
import me.fru1t.gitgood.core.model.EffortLevelSpec

/**
 * Pure helper ensuring outbound Gemini payloads never contain PII, raw workout/set logs,
 * free-text workout comments/notes, timestamps, or credentials.
 */
object GeminiPayloadAnonymizer {

  private const val MAX_USER_TEXT_CHARS = 1_200
  private const val MAX_BENCHMARKS = 12

  private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+\-]+@[A-Za-z0-9.\-]+\.[A-Za-z]{2,}""")
  private val PHONE_REGEX = Regex("""(?<!\d)(?:\+?\d{1,3}[\s.\-]?)?\(?\d{3}\)?[\s.\-]?\d{3}[\s.\-]?\d{4}(?!\d)""")
  private val GOOGLE_API_KEY_REGEX = Regex("""AIza[0-9A-Za-z_\-]{16,}""")
  private val BEARER_REGEX = Regex("""(?i)\bBearer\s+[A-Za-z0-9._\-+/=]+""")
  private val QUERY_SECRET_REGEX = Regex("""(?i)([?&](?:key|api_key|apikey|token|secret)=)[^&\s]+""")
  private val ISO_TIMESTAMP_REGEX = Regex(
    """\b\d{4}-\d{2}-\d{2}(?:[T ]\d{2}:\d{2}(?::\d{2})?(?:\.\d+)?(?:Z|[+-]\d{2}:?\d{2})?)?\b""",
  )
  private val CONTROL_CHARS_REGEX = Regex("""[\p{Cntrl}&&[^\n\t]]""")

  private val DISALLOWED_JSON_KEYS: Set<String> = setOf(
    "email",
    "username",
    "user_name",
    "fullname",
    "full_name",
    "firstname",
    "first_name",
    "lastname",
    "last_name",
    "athletename",
    "athlete_name",
    "phone",
    "phonenumber",
    "phone_number",
    "apikey",
    "api_key",
    "x-goog-api-key",
    "token",
    "accesstoken",
    "access_token",
    "refreshtoken",
    "refresh_token",
    "secret",
    "password",
    "authorization",
    "sets",
    "setlogs",
    "set_logs",
    "commitsets",
    "commit_sets",
    "draftsets",
    "draft_sets",
    "commits",
    "history",
    "rawanchor",
    "raw_anchor",
    "rawreactive",
    "raw_reactive",
    "actualanchor",
    "actual_anchor",
    "actualreactive",
    "actual_reactive",
    "effectiveloadsi",
    "effective_load_si",
    "bodyweight",
    "bodyweightkg",
    "bodyweightlb",
    "bodyweightrecords",
    "bodyweight_records",
    "note",
    "notes",
    "debriefnote",
    "debrief_note",
    "setupnotes",
    "setup_notes",
    "comment",
    "comments",
    "timestamputc",
    "timestamp_utc",
    "createdatutc",
    "created_at_utc",
    "updatedatutc",
    "updated_at_utc",
    "completedatutc",
    "completed_at_utc",
    "startedatutc",
    "started_at_utc",
    "finishedatutc",
    "finished_at_utc",
    "localdate",
    "local_date",
    "originlocaldate",
    "origin_local_date",
    "utcoffsetminutes",
    "utc_offset_minutes",
    "ianazoneid",
    "iana_zone_id",
  )

  internal fun buildExerciseAssistPayload(
    seedFields: ExerciseSeedFields,
    freeformDescription: String,
    benchmarks: List<CatalogBenchmarkRef>,
    redactSecret: String? = null,
  ): AnonymizedExerciseAssistPayload = AnonymizedExerciseAssistPayload(
    seedName = seedFields.name?.let { sanitizeUserText(it, redactSecret) }?.takeIf { it.isNotBlank() },
    movementVerb = seedFields.movementVerb,
    equipmentType = seedFields.equipmentType,
    primaryMuscle = seedFields.primaryMuscle,
    freeformDescription = sanitizeUserText(freeformDescription, redactSecret),
    benchmarks = benchmarks.take(MAX_BENCHMARKS).map { ref ->
      AnonymizedBenchmarkPayload(
        exerciseId = ref.exerciseId.trim(),
        canonicalName = sanitizeUserText(ref.canonicalName, redactSecret),
        movementVerb = ref.movementVerb,
        equipmentType = ref.equipmentType,
        majorSubregionRatios = ref.majorSubregionRatios,
        measurementProfile = ref.measurementProfile,
        systemicCostFactor = roundRatio(ref.systemicCostFactor),
      )
    },
  )

  internal fun buildWorkoutPlanPayload(
    constraints: PlannerConstraints,
    anonymizedState: AnonymizedTrainingState,
    scope: CatalogScope,
    refinement: String?,
    redactSecret: String? = null,
  ): AnonymizedWorkoutPlanPayload = AnonymizedWorkoutPlanPayload(
    targetDurationMinutes = constraints.targetDurationMinutes.coerceIn(10, 240),
    targetMuscles = constraints.targetMuscles,
    availableEquipment = constraints.availableEquipment,
    effortSlider = EffortLevelSpec.clamp(constraints.effortSlider),
    catalogScope = scope,
    lockedExerciseIds = constraints.lockedExerciseIds,
    excludedExerciseIds = constraints.excludedExerciseIds,
    muscleFreshness = anonymizedState.muscleFreshness.mapValues { (_, v) -> roundRatio(v) },
    muscleNeglectRatios = anonymizedState.muscleNeglectRatios.mapValues { (_, v) -> roundRatio(v) },
    injuredMuscles = anonymizedState.injuredMuscles,
    deloadActive = anonymizedState.deloadActive,
    catalogExercises = filterAndAnonymizeCatalog(anonymizedState.catalogExercises, scope, redactSecret),
    refinement = refinement?.let { sanitizeUserText(it, redactSecret) }?.takeIf { it.isNotBlank() },
  )

  internal fun buildBranchProposalPayload(
    prompt: BranchPrompt,
    anonymizedState: AnonymizedTrainingState,
    refinement: String?,
    redactSecret: String? = null,
  ): AnonymizedBranchProposalPayload = AnonymizedBranchProposalPayload(
    outputMode = prompt.outputMode,
    templateCount = prompt.templateCount.coerceIn(2, 7),
    catalogScope = prompt.catalogScope,
    goalPrompt = sanitizeUserText(prompt.goalPrompt, redactSecret),
    focusOverrides = prompt.focusOverrides,
    muscleFreshness = anonymizedState.muscleFreshness.mapValues { (_, v) -> roundRatio(v) },
    muscleNeglectRatios = anonymizedState.muscleNeglectRatios.mapValues { (_, v) -> roundRatio(v) },
    injuredMuscles = anonymizedState.injuredMuscles,
    deloadActive = anonymizedState.deloadActive,
    catalogExercises = filterAndAnonymizeCatalog(
      anonymizedState.catalogExercises,
      prompt.catalogScope,
      redactSecret,
    ),
    refinement = refinement?.let { sanitizeUserText(it, redactSecret) }?.takeIf { it.isNotBlank() },
  )

  /** Scrubs PII, credentials, timestamps, and control characters from user-entered prompt text. */
  fun sanitizeUserText(
    raw: String,
    redactSecret: String? = null,
  ): String {
    var cleaned = CONTROL_CHARS_REGEX.replace(raw, " ")
    if (!redactSecret.isNullOrBlank()) {
      cleaned = cleaned.replace(redactSecret.trim(), "[REDACTED]")
    }
    cleaned = GOOGLE_API_KEY_REGEX.replace(cleaned, "[REDACTED]")
    cleaned = BEARER_REGEX.replace(cleaned, "[REDACTED]")
    cleaned = QUERY_SECRET_REGEX.replace(cleaned, "$1[REDACTED]")
    cleaned = EMAIL_REGEX.replace(cleaned, "[REDACTED]")
    cleaned = PHONE_REGEX.replace(cleaned, "[REDACTED]")
    cleaned = ISO_TIMESTAMP_REGEX.replace(cleaned, "[REDACTED]")
    return cleaned.trim().take(MAX_USER_TEXT_CHARS)
  }

  /**
   * Defense-in-depth JSON scrubber removing any disallowed PII, raw log, note, timestamp,
   * or credential keys recursively from an outbound [JsonObject].
   */
  fun sanitizeJsonObject(
    obj: JsonObject,
    redactSecret: String? = null,
  ): JsonObject {
    val sanitizedEntries = buildMap {
      for ((key, value) in obj) {
        if (key.lowercase() in DISALLOWED_JSON_KEYS) continue
        put(key, sanitizeJsonElement(value, redactSecret))
      }
    }
    return JsonObject(sanitizedEntries)
  }

  private fun sanitizeJsonElement(
    element: JsonElement,
    redactSecret: String?,
  ): JsonElement = when (element) {
    is JsonObject -> sanitizeJsonObject(element, redactSecret)
    is JsonArray -> JsonArray(element.map { sanitizeJsonElement(it, redactSecret) })
    is JsonPrimitive -> if (element.isString) {
      JsonPrimitive(sanitizeUserText(element.content, redactSecret))
    } else {
      element
    }
  }

  private fun filterAndAnonymizeCatalog(
    catalog: List<AnonymizedCatalogExercise>,
    scope: CatalogScope,
    redactSecret: String?,
  ): List<AnonymizedCatalogItemPayload> = catalog
    .asSequence()
    .filter { scope == CatalogScope.FULL_CATALOG_AND_WEB || !it.isHidden }
    .map { entry ->
      AnonymizedCatalogItemPayload(
        exerciseId = entry.exerciseId.trim(),
        canonicalName = sanitizeUserText(entry.canonicalName, redactSecret),
        movementVerb = entry.movementVerb,
        equipmentType = entry.equipmentType,
        primaryMuscles = entry.primaryMuscles,
        secondaryMuscles = entry.secondaryMuscles,
        reactiveDimension = entry.reactiveDimension,
      )
    }
    .toList()

  private fun roundRatio(value: Double): Double =
    if (value.isFinite()) (value * 1_000.0).roundToInt() / 1_000.0 else 0.0
}
