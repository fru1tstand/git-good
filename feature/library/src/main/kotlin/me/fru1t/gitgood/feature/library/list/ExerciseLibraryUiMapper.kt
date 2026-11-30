package me.fru1t.gitgood.feature.library.list

import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ExerciseListItem
import me.fru1t.gitgood.core.ui.UiLoadState

/** Pure mapping helpers for [ExerciseLibraryViewModel]. */
internal object ExerciseLibraryUiMapper {

  fun mapRow(item: ExerciseListItem): ExerciseLibraryRowUi {
    val primaries = item.activeVersion.majorSubregionRatios.primaryMuscles()
      .sortedBy { it.ordinal }
      .joinToString(", ") { it.name.lowercase().replaceFirstChar(Char::uppercase) }
    return ExerciseLibraryRowUi(
      id = item.exercise.uuid,
      canonicalName = item.exercise.canonicalName,
      familyId = item.activeVersion.familyId,
      familyName = item.familyName,
      movementVerb = item.exercise.movementVerb,
      equipmentType = item.exercise.equipmentType,
      primaryMusclesLabel = primaries.ifEmpty { "Unassigned" },
      isHidden = item.exercise.isHidden,
      activeVersionNum = item.activeVersion.versionNum,
      totalCommitsCount = item.totalCommitsCount,
      referencedByTemplateIds = item.referencedByTemplateIds,
    )
  }

  fun buildCatalogLoadState(
    visibleItems: List<ExerciseListItem>,
    allMatches: List<ExerciseListItem>,
    filter: CatalogFilter,
  ): Pair<Int, UiLoadState<List<ExerciseLibraryRowUi>>> {
    val hiddenCount = if (filter.showHidden) 0 else allMatches.count { it.exercise.isHidden }
    if (visibleItems.isEmpty()) {
      val hasActiveFilters = filter.query.isNotBlank() ||
        filter.muscleId != null ||
        filter.movementVerb != null ||
        filter.equipmentType != null ||
        filter.familyId != null
      val message = when {
        hiddenCount > 0 ->
          "No visible exercises match ($hiddenCount hidden exercise${if (hiddenCount == 1) "" else "s"} match)."
        hasActiveFilters -> "No exercises match your current filters."
        else -> "No exercises in the library yet."
      }
      val actionLabel = when {
        hiddenCount > 0 -> "Show Hidden"
        hasActiveFilters -> "Clear Filters"
        else -> "Create Exercise"
      }
      return hiddenCount to UiLoadState.Empty(message = message, actionLabel = actionLabel)
    }
    return hiddenCount to UiLoadState.Success(visibleItems.map(::mapRow))
  }

  fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> error.reason
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} (${error.id}) not found."
    AppError.Offline -> "Device is offline."
    AppError.AuthUnconfigured -> "Gemini API key is not configured."
    AppError.AuthInvalid -> "Gemini API key is invalid."
    AppError.RateLimited -> "Gemini rate limit reached."
    AppError.Timeout20s -> "Gemini request timed out."
    is AppError.SchemaInvalid -> error.details
    is AppError.StorageCorrupt -> error.details
    is AppError.UnsupportedSchemaVersion -> "Unsupported schema version ${error.found}."
  }
}
