package me.fru1t.gitgood.feature.workout.selector

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.library.ExerciseListItem
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.ui.UiLoadState

internal object ExerciseSelectorUiMapper {

  fun buildCatalogLoadState(
    visibleItems: List<ExerciseListItem>,
    allMatches: List<ExerciseListItem>,
    windows: List<RecoveryWindow>,
    today: LocalDate,
    query: String,
    showHidden: Boolean,
  ): Pair<Int, UiLoadState<ExerciseSelectorCatalogContent>> {
    val activeInjuries = windows.filter {
      it.type == RecoveryWindowType.INJURY && it.isActiveOn(today)
    }
    val injuredMuscles: Set<MajorMuscleGroup> =
      activeInjuries.flatMapTo(LinkedHashSet()) { it.targetMuscleIds }
    val injuredExercises: Set<String> =
      activeInjuries.flatMapTo(LinkedHashSet()) { it.targetExerciseIds }

    val hiddenMatchCount = if (showHidden) {
      0
    } else {
      allMatches.count { it.exercise.isHidden }
    }
    val rows = mapAndSort(
      items = visibleItems,
      query = query,
      injuredMuscles = injuredMuscles,
      injuredExercises = injuredExercises,
    )
    if (rows.isEmpty()) {
      val emptyMessage = if (hiddenMatchCount > 0) {
        "No visible exercises match ($hiddenMatchCount hidden match${if (hiddenMatchCount == 1) "" else "es"})."
      } else {
        "No matching exercises found."
      }
      return hiddenMatchCount to UiLoadState.Empty(
        message = emptyMessage,
        actionLabel = if (hiddenMatchCount > 0) "Show Hidden ($hiddenMatchCount)" else null,
      )
    }
    return hiddenMatchCount to UiLoadState.Success(
      ExerciseSelectorCatalogContent(
        items = rows,
        hiddenMatchCount = hiddenMatchCount,
      ),
    )
  }

  fun mapAndSort(
    items: List<ExerciseListItem>,
    query: String,
    injuredMuscles: Set<MajorMuscleGroup>,
    injuredExercises: Set<String>,
  ): List<ExerciseSelectorRowUi> {
    val needle = query.trim().lowercase()
    return items
      .sortedWith(relevanceComparator(needle))
      .map { item ->
        val primaryMuscles = item.activeVersion.majorSubregionRatios.primaryMuscles()
        val primarySorted = primaryMuscles.sortedBy { it.ordinal }
        val hasActiveInjury = item.exercise.uuid in injuredExercises ||
          primaryMuscles.any { it in injuredMuscles }
        ExerciseSelectorRowUi(
          exerciseId = item.exercise.uuid,
          canonicalName = item.exercise.canonicalName,
          familyName = item.familyName,
          primaryMusclesLabel = primarySorted
            .joinToString(", ") { formatEnumLabel(it.name) }
            .ifEmpty { "Unassigned" },
          movementVerbLabel = formatEnumLabel(item.exercise.movementVerb.name),
          equipmentLabel = formatEnumLabel(item.exercise.equipmentType.name),
          isHidden = item.exercise.isHidden,
          hasActiveInjury = hasActiveInjury,
          totalCommitsCount = item.totalCommitsCount,
          primaryMuscle = primarySorted.firstOrNull(),
        )
      }
  }

  fun formatEnumLabel(raw: String): String =
    raw.lowercase()
      .split('_')
      .joinToString(" ") { part ->
        part.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
      }

  fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> "${error.field}: ${error.reason}"
    is AppError.InvariantBlocked -> error.reason
    is AppError.NotFound -> "${error.entity} not found"
    else -> "Unable to add exercise."
  }

  private fun relevanceComparator(needle: String): Comparator<ExerciseListItem> =
    Comparator { a, b ->
      if (needle.isNotEmpty()) {
        val rankCmp = matchRank(a, needle).compareTo(matchRank(b, needle))
        if (rankCmp != 0) return@Comparator rankCmp
      }
      val usageCmp = b.totalCommitsCount.compareTo(a.totalCommitsCount)
      if (usageCmp != 0) return@Comparator usageCmp
      a.exercise.canonicalName.lowercase().compareTo(b.exercise.canonicalName.lowercase())
    }

  private fun matchRank(item: ExerciseListItem, needle: String): Int {
    val name = item.exercise.canonicalName.lowercase()
    return when {
      name == needle -> 0
      name.startsWith(needle) -> 1
      name.contains(needle) -> 2
      else -> 3
    }
  }
}
