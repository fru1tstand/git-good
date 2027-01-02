package me.fru1t.gitgood.core.ui.components

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup

/** Sort criteria for workout summary lists across Template Picker and Library. */
enum class WorkoutSortBy {
  NAME_AZ,
  SETS_DESC,
  DURATION_ASC,
}

/** Sort order direction for [WorkoutSortBy]. */
enum class WorkoutSortDirection {
  ASC,
  DESC,
}

/** Returns the default [WorkoutSortDirection] when a user first selects [this] sort key. */
fun WorkoutSortBy.defaultDirection(): WorkoutSortDirection = when (this) {
  WorkoutSortBy.NAME_AZ -> WorkoutSortDirection.ASC
  WorkoutSortBy.SETS_DESC -> WorkoutSortDirection.DESC
  WorkoutSortBy.DURATION_ASC -> WorkoutSortDirection.ASC
}

/** Planned working-set volume buckets used by [WorkoutsFilterDrawer]. */
enum class WorkoutSetRange {
  ANY,
  QUICK_LE_12,
  STANDARD_13_18,
  HEAVY_19_PLUS,
}

/**
 * Shared UI summary model for a workout template card rendered across Today Hub,
 * Template Picker, and Library.
 */
@Immutable
data class WorkoutSummaryCardData(
  val templateId: String,
  val name: String,
  val targetedMuscles: List<MajorMuscleGroup> = emptyList(),
  val muscleSetCounts: List<MuscleSetCount> = emptyList(),
  val totalWorkingSets: Int = 0,
  val exerciseCount: Int,
  val hasMuscleSlots: Boolean,
  val estimatedDurationMinutes: Int,
  val cycleStatus: CycleTemplateStatus? = null,
  val isPreselected: Boolean = false,
  val branchId: String? = null,
  val branchName: String? = null,
  val isActiveBranch: Boolean = false,
  val isTodayExpected: Boolean = false,
)

/** Builds sorted [MuscleSetCount] chips from explicit per-muscle counts or fallback muscle targets. */
fun buildWorkoutMuscleSetCounts(
  muscleSetCounts: Map<MajorMuscleGroup, Int>,
  targetedMuscleIds: List<MajorMuscleGroup>,
  exerciseCount: Int,
): List<MuscleSetCount> {
  if (muscleSetCounts.isNotEmpty()) {
    return muscleSetCounts.entries
      .filter { it.value > 0 }
      .sortedByDescending { it.value }
      .map { (muscle, count) -> MuscleSetCount(muscle = muscle, setCount = count) }
  }
  if (targetedMuscleIds.isEmpty()) return emptyList()
  val perMuscle = ((exerciseCount * 3) / targetedMuscleIds.size).coerceAtLeast(1)
  return targetedMuscleIds.distinct().map { MuscleSetCount(muscle = it, setCount = perMuscle) }
}

/** Aggregates per-muscle planned set counts across [cards], sorted descending by volume. */
fun aggregateMuscleSetCounts(cards: List<WorkoutSummaryCardData>): List<MuscleSetCount> {
  val totals = linkedMapOf<MajorMuscleGroup, Int>()
  cards.forEach { card ->
    card.muscleSetCounts.forEach { entry ->
      totals[entry.muscle] = (totals[entry.muscle] ?: 0) + entry.setCount
    }
  }
  return totals.entries
    .sortedByDescending { it.value }
    .map { MuscleSetCount(muscle = it.key, setCount = it.value) }
}

/**
 * Filters and sorts [items] by search query (workout or rotation name), multi-muscle AND selection,
 * planned working-set range, and [sortBy]/[sortDirection].
 */
fun filterAndSortWorkouts(
  items: List<WorkoutSummaryCardData>,
  searchQuery: String,
  selectedFilterMuscles: Set<WorkoutFilterMuscle>,
  setRangeFilter: WorkoutSetRange,
  sortBy: WorkoutSortBy,
  sortDirection: WorkoutSortDirection,
): List<WorkoutSummaryCardData> {
  val query = searchQuery.trim().lowercase()
  return items
    .filter { card ->
      if (query.isNotEmpty()) {
        val matchesName = card.name.lowercase().contains(query)
        val matchesBranch = card.branchName?.lowercase()?.contains(query) == true
        if (!matchesName && !matchesBranch) return@filter false
      }
      if (selectedFilterMuscles.isNotEmpty()) {
        val cardMuscles = (card.targetedMuscles + card.muscleSetCounts.map { it.muscle }).toSet()
        val matchesAll = selectedFilterMuscles.all { filter ->
          filter.matchingMuscles.any { it in cardMuscles }
        }
        if (!matchesAll) return@filter false
      }
      when (setRangeFilter) {
        WorkoutSetRange.ANY -> true
        WorkoutSetRange.QUICK_LE_12 -> card.totalWorkingSets <= 12
        WorkoutSetRange.STANDARD_13_18 -> card.totalWorkingSets in 13..18
        WorkoutSetRange.HEAVY_19_PLUS -> card.totalWorkingSets >= 19
      }
    }
    .let { filtered ->
      val comparator: Comparator<WorkoutSummaryCardData> = when (sortBy) {
        WorkoutSortBy.NAME_AZ -> if (sortDirection == WorkoutSortDirection.ASC) {
          compareBy { it.name.lowercase() }
        } else {
          compareByDescending { it.name.lowercase() }
        }

        WorkoutSortBy.SETS_DESC -> if (sortDirection == WorkoutSortDirection.DESC) {
          compareByDescending<WorkoutSummaryCardData> { it.totalWorkingSets }.thenBy { it.name.lowercase() }
        } else {
          compareBy<WorkoutSummaryCardData> { it.totalWorkingSets }.thenBy { it.name.lowercase() }
        }

        WorkoutSortBy.DURATION_ASC -> if (sortDirection == WorkoutSortDirection.ASC) {
          compareBy<WorkoutSummaryCardData> { it.estimatedDurationMinutes }.thenBy { it.name.lowercase() }
        } else {
          compareByDescending<WorkoutSummaryCardData> { it.estimatedDurationMinutes }.thenBy { it.name.lowercase() }
        }
      }
      filtered.sortedWith(comparator)
    }
}
