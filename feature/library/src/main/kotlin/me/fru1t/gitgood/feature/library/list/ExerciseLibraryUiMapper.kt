package me.fru1t.gitgood.feature.library.list

import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ExerciseListItem
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.deriveVariantChipLabel
import me.fru1t.gitgood.core.ui.displayLabel

/** Pure mapping and `Muscle -> Family -> Variant` grouping helpers for [ExerciseLibraryViewModel]. */
internal object ExerciseLibraryUiMapper {

  fun mapRow(
    item: ExerciseListItem,
    family: ExerciseFamily? = null,
  ): ExerciseLibraryRowUi {
    val primaryMuscle = family?.primaryMuscle
      ?: item.activeVersion.majorSubregionRatios.primaryMuscleOrNull()
      ?: MajorMuscleGroup.CHEST
    return ExerciseLibraryRowUi(
      id = item.exercise.uuid,
      canonicalName = item.exercise.canonicalName,
      variantChipLabel = deriveVariantChipLabel(item.exercise.canonicalName, item.familyName),
      familyId = item.activeVersion.familyId,
      familyName = item.familyName,
      primaryMuscle = primaryMuscle,
      movementVerb = item.exercise.movementVerb,
      equipmentType = item.exercise.equipmentType,
      equipmentLabel = item.exercise.equipmentType.displayLabel(),
      loadMode = item.exercise.defaultLoadMode,
      loadModeLabel = item.exercise.defaultLoadMode.displayLabel(),
      bodyweightFraction = item.exercise.bodyweightFraction,
      primaryMusclesLabel = primaryMuscle.displayName,
      isHidden = item.exercise.isHidden,
      activeVersionNum = item.activeVersion.versionNum,
      totalCommitsCount = item.totalCommitsCount,
      referencedByTemplateIds = item.referencedByTemplateIds,
    )
  }

  fun buildCatalogResult(
    visibleItems: List<ExerciseListItem>,
    allMatches: List<ExerciseListItem>,
    families: List<ExerciseFamily>,
    filter: CatalogFilter,
  ): CatalogBuildResult {
    val familiesById = families.associateBy { it.id }
    val hiddenCount = if (filter.showHidden) 0 else allMatches.count { it.exercise.isHidden }
    val hiddenByFamilyId = if (filter.showHidden) {
      emptyMap()
    } else {
      allMatches.filter { it.exercise.isHidden }.groupingBy { it.activeVersion.familyId }.eachCount()
    }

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
      return CatalogBuildResult(
        hiddenCount = hiddenCount,
        loadState = UiLoadState.Empty(message = message, actionLabel = actionLabel),
        muscleGroups = emptyList(),
      )
    }

    val rows = visibleItems.map { item -> mapRow(item, familiesById[item.activeVersion.familyId]) }
    val muscleGroups = groupRowsByMuscleAndFamily(
      rows = rows,
      familiesById = familiesById,
      hiddenByFamilyId = hiddenByFamilyId,
    )
    return CatalogBuildResult(
      hiddenCount = hiddenCount,
      loadState = UiLoadState.Success(rows),
      muscleGroups = muscleGroups,
    )
  }

  fun groupRowsByMuscleAndFamily(
    rows: List<ExerciseLibraryRowUi>,
    familiesById: Map<String, ExerciseFamily>,
    hiddenByFamilyId: Map<String, Int> = emptyMap(),
  ): List<ExerciseLibraryMuscleGroupUi> {
    val byMuscle = rows.groupBy { it.primaryMuscle }
    return MajorMuscleGroup.entries.mapNotNull { muscle ->
      val muscleRows = byMuscle[muscle].orEmpty()
      if (muscleRows.isEmpty()) return@mapNotNull null

      val familyGroups = muscleRows.groupBy { it.familyId }
        .entries
        .map { (familyId, variants) ->
          val family = familiesById[familyId]
          val reactive = family?.reactiveDimension ?: ReactiveDimension.REPS
          ExerciseLibraryFamilyGroupUi(
            familyId = familyId,
            familyName = family?.name ?: variants.first().familyName,
            primaryMuscle = muscle,
            reactiveDimension = reactive,
            variants = variants.sortedBy { it.variantChipLabel.lowercase() },
            hiddenVariantCount = hiddenByFamilyId[familyId] ?: 0,
          )
        }
        .sortedBy { it.familyName.lowercase() }

      ExerciseLibraryMuscleGroupUi(
        muscle = muscle,
        families = familyGroups,
        visibleVariantCount = muscleRows.size,
        hiddenVariantCount = familyGroups.sumOf { it.hiddenVariantCount },
      )
    }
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

  internal data class CatalogBuildResult(
    val hiddenCount: Int,
    val loadState: UiLoadState<List<ExerciseLibraryRowUi>>,
    val muscleGroups: List<ExerciseLibraryMuscleGroupUi>,
  )
}
