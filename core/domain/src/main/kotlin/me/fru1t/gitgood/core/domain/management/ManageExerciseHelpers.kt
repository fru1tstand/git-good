package me.fru1t.gitgood.core.domain.management

import kotlin.math.abs
import me.fru1t.gitgood.core.contracts.branches.ExerciseAssistDto
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.library.ConsolidationSuggestion
import me.fru1t.gitgood.core.contracts.library.ExerciseEditDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseListItem
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.model.BODYWEIGHT_FRACTION_TIERS
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Pure helpers for consolidation detection, validation, duplicate scanning, and mid-workout drafts. */
internal object ManageExerciseHelpers {

  fun buildConsolidationSuggestions(
    catalog: List<ExerciseListItem>,
    families: List<ExerciseFamily>,
    dismissedExerciseIds: Set<String>,
  ): List<ConsolidationSuggestion> {
    val familiesById = families.associateBy { it.id }
    val suggestions = mutableListOf<ConsolidationSuggestion>()
    for (item in catalog) {
      if (item.exercise.uuid in dismissedExerciseIds) continue
      val normName = normalizeToken(item.exercise.canonicalName)
      val fam = familiesById[item.activeVersion.familyId] ?: continue

      val canonicalMatch = catalog.firstOrNull { other ->
        other.exercise.uuid != item.exercise.uuid &&
          other.activeVersion.familyId == item.activeVersion.familyId &&
          (
            other.synonymsNormalized().any { it == normName } ||
              normalizeToken(other.exercise.canonicalName) == normName
            ) &&
          (other.totalCommitsCount > item.totalCommitsCount ||
            (other.totalCommitsCount == item.totalCommitsCount &&
              other.exercise.createdAtUtc < item.exercise.createdAtUtc))
      }
      if (canonicalMatch != null && canonicalMatch.exercise.canonicalName != item.exercise.canonicalName) {
        suggestions += ConsolidationSuggestion(
          exerciseId = item.exercise.uuid,
          currentName = item.exercise.canonicalName,
          suggestedCanonicalName = canonicalMatch.exercise.canonicalName,
          familyId = fam.id,
          reason = "Matches canonical exercise '${canonicalMatch.exercise.canonicalName}' in ${fam.name}.",
        )
      }
    }
    return suggestions
  }

  private fun ExerciseListItem.synonymsNormalized(): Set<String> =
    exercise.synonyms.mapTo(HashSet()) { normalizeToken(it) }

  fun normalizeToken(raw: String): String =
    raw.trim().lowercase().replace(Regex("""\s+"""), " ")

  fun validateEditDraft(
    draft: ExerciseEditDraft,
    family: ExerciseFamily?,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): AppError? {
    if (draft.canonicalName.isBlank()) {
      return AppError.ValidationError("canonicalName", "Exercise name cannot be blank.")
    }
    if (!draft.majorSubregionRatios.isValid()) {
      return AppError.ValidationError(
        "majorSubregionRatios",
        "Must have strictly 1 primary muscle (1.0), valid 3-tier credits (1.0, 0.5, 0.25), and sub-regions summing to 1.0.",
      )
    }
    if (!draft.systemicCostFactor.isFinite() ||
      draft.systemicCostFactor < config.minSystemicCostFactor ||
      draft.systemicCostFactor > config.maxSystemicCostFactor
    ) {
      return AppError.ValidationError(
        "systemicCostFactor",
        "Systemic cost factor must be in ${config.minSystemicCostFactor}..${config.maxSystemicCostFactor}.",
      )
    }
    if (BODYWEIGHT_FRACTION_TIERS.none { abs(it - draft.bodyweightFraction) <= 1e-6 }) {
      return AppError.ValidationError(
        "bodyweightFraction",
        "Bodyweight fraction must be one of $BODYWEIGHT_FRACTION_TIERS.",
      )
    }
    if (draft.defaultRestSeconds?.let { it < 0 } == true) {
      return AppError.ValidationError("defaultRestSeconds", "Rest seconds must be >= 0.")
    }
    if (draft.defaultImplementCount !in 1..2) {
      return AppError.ValidationError(
        "defaultImplementCount",
        "Default implement count must be 1 or 2 (got ${draft.defaultImplementCount}).",
      )
    }
    if (hasDuplicateAnchorReactive(draft.measurementProfile)) {
      return AppError.ValidationError(
        "measurementProfile",
        "Anchor and Reactive dimensions cannot be identical.",
      )
    }
    if (family == null) {
      return AppError.NotFound("ExerciseFamily", draft.familyId)
    }
    val primaryMuscle = draft.majorSubregionRatios.primaryMuscleOrNull()
    if (primaryMuscle != family.primaryMuscle) {
      return AppError.ValidationError(
        "majorSubregionRatios",
        "Primary muscle ($primaryMuscle) must match family primary muscle (${family.primaryMuscle}).",
      )
    }
    if (family.reactiveDimension != draft.measurementProfile.reactiveDimension) {
      return AppError.ValidationError(
        "familyId",
        "Family reactive dimension (${family.reactiveDimension}) must match profile (${draft.measurementProfile.reactiveDimension}).",
      )
    }
    return null
  }

  private fun hasDuplicateAnchorReactive(profile: MeasurementProfile): Boolean =
    profile.anchorDimension.toMetricDimension() == profile.reactiveDimension.toMetricDimension()

  suspend fun findLocalCaseInsensitiveMatches(
    seedFields: ExerciseEditDraft,
    freeformDescription: String,
    allExercises: List<ExerciseWithActiveVersion>,
    storeDuplicates: List<ExerciseListItem>,
  ): List<ExerciseListItem> {
    val byId = LinkedHashMap<String, ExerciseListItem>()
    for (item in storeDuplicates) {
      byId[item.exercise.uuid] = item
    }
    val queries = listOfNotNull(
      seedFields.canonicalName.trim().takeIf { it.isNotEmpty() },
      freeformDescription.trim().takeIf { it.isNotEmpty() },
    ).map { it.lowercase() }

    for (entry in allExercises) {
      if (entry.exercise.uuid in byId) continue
      val ex = entry.exercise
      val nameLower = ex.canonicalName.lowercase()
      val synLowers = ex.synonyms.map { it.lowercase() }
      val matched = queries.any { q ->
        nameLower == q || nameLower.contains(q) || q.contains(nameLower) ||
          synLowers.any { it == q || it.contains(q) }
      }
      if (matched) {
        byId[ex.uuid] = ExerciseListItem(
          exercise = ex,
          activeVersion = entry.activeVersion,
          familyName = entry.family.name,
        )
      }
    }
    return byId.values.toList()
  }

  fun dtoToEditDraft(
    dto: ExerciseAssistDto,
    seedFields: ExerciseEditDraft,
    families: List<ExerciseFamily>,
  ): ExerciseEditDraft {
    val primary = dto.majorSubregionRatios.primaryMuscleOrNull()
    val compatibleFamily = families.firstOrNull {
      it.id == seedFields.familyId &&
        it.reactiveDimension == dto.measurementProfile.reactiveDimension &&
        (primary == null || it.primaryMuscle == primary)
    } ?: families.firstOrNull {
      it.reactiveDimension == dto.measurementProfile.reactiveDimension &&
        (primary == null || it.primaryMuscle == primary)
    } ?: families.firstOrNull {
      it.reactiveDimension == dto.measurementProfile.reactiveDimension
    } ?: families.firstOrNull()

    return ExerciseEditDraft(
      exerciseId = seedFields.exerciseId,
      canonicalName = dto.canonicalName,
      synonyms = dto.synonyms,
      movementVerb = dto.movementVerb,
      equipmentType = dto.equipmentType,
      defaultLoadMode = dto.defaultLoadMode,
      bodyweightFraction = dto.bodyweightFraction,
      fixtures = dto.fixtures,
      isHidden = seedFields.isHidden,
      setupNotes = dto.setupNotes ?: seedFields.setupNotes,
      defaultRestSeconds = dto.defaultRestSeconds ?: seedFields.defaultRestSeconds,
      defaultStationPresetId = seedFields.defaultStationPresetId,
      familyId = compatibleFamily?.id ?: seedFields.familyId,
      majorSubregionRatios = dto.majorSubregionRatios,
      measurementProfile = dto.measurementProfile,
      systemicCostFactor = dto.systemicCostFactor,
      preferredSpeedUnit = seedFields.preferredSpeedUnit,
      defaultImplementCount = seedFields.defaultImplementCount,
    )
  }

  suspend fun applyVersionToUncompletedDraftSets(
    draftStore: DraftStore,
    exerciseId: String,
    newVersionId: String,
  ) {
    val draft = draftStore.getActiveDraft() ?: return
    var modified = false
    val updatedSections = draft.sections.map { sec ->
      val updatedExs = sec.exercises.map { exAgg ->
        if (exAgg.exercise.exerciseId != exerciseId) {
          exAgg
        } else {
          modified = true
          exAgg.copy(
            exercise = exAgg.exercise.copy(exerciseVersionId = newVersionId),
            sets = exAgg.sets.map { set ->
              if (set.isCompleted) set else set.copy(exerciseVersionId = newVersionId)
            },
          )
        }
      }
      sec.copy(exercises = updatedExs)
    }
    if (modified) {
      draftStore.upsertDraft(draft.copy(sections = updatedSections))
    }
  }
}
