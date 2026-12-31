package me.fru1t.gitgood.feature.today.picker

import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.InactiveBranchPickerGroup
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerItem
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle
import me.fru1t.gitgood.core.ui.components.MuscleSetCount
import me.fru1t.gitgood.core.ui.components.WorkoutFilterMuscle
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.feature.today.common.MuscleNodeUi
import me.fru1t.gitgood.feature.today.common.SharedMuscleNodeMapper

internal data class PickerUiFilterState(
  val selectedMode: PickerDeckMode = PickerDeckMode.ROTATIONS,
  val searchQuery: String = "",
  val selectedFilterMuscles: Set<WorkoutFilterMuscle> = emptySet(),
  val sortBy: WorkoutSortBy = WorkoutSortBy.NAME_AZ,
  val sortDirection: WorkoutSortDirection = WorkoutSortDirection.ASC,
  val setRangeFilter: WorkoutSetRange = WorkoutSetRange.ANY,
  val selectedVibeMuscles: List<MajorLiftingMuscle> = emptyList(),
)

internal object TemplatePickerUiMapper {

  fun isEmptyTemplates(state: TemplatePickerState): Boolean =
    state.nextExpectedTemplate == null &&
      state.bestFitTemplate == null &&
      state.branchTemplates.isEmpty() &&
      state.inactiveBranches.isEmpty() &&
      state.standaloneTemplates.isEmpty()

  fun defaultInitialMode(state: TemplatePickerState): PickerDeckMode =
    if (state.activeBranchId == null && state.inactiveBranches.isEmpty() && state.standaloneTemplates.isNotEmpty()) {
      PickerDeckMode.WORKOUTS
    } else {
      PickerDeckMode.ROTATIONS
    }

  fun map(
    state: TemplatePickerState,
    filters: PickerUiFilterState,
    preselectedTemplateId: String?,
    isLaunching: Boolean,
    launchError: String?,
  ): TemplatePickerContent {
    val activeBranchLabel = state.activeBranchName?.takeIf { it.isNotBlank() }
      ?: if (state.activeBranchId != null) "Active Rotation" else null
    val nextExpectedId = if (state.activeBranchId != null) state.nextExpectedTemplate?.templateId else null

    val branchCards = state.branchTemplates.map { item ->
      mapItem(
        item = item,
        preselectedTemplateId = preselectedTemplateId,
        branchId = state.activeBranchId,
        branchName = activeBranchLabel,
        isTodayExpected = item.templateId == nextExpectedId,
      )
    }
    val inactiveBranchGroups = state.inactiveBranches.map { group ->
      mapInactiveBranch(group, preselectedTemplateId)
    }
    val standaloneCards = state.standaloneTemplates.map { item ->
      mapItem(
        item = item,
        preselectedTemplateId = preselectedTemplateId,
        branchId = null,
        branchName = null,
        isTodayExpected = false,
      )
    }
    val nextExpected = if (state.activeBranchId != null) {
      state.nextExpectedTemplate?.let { item ->
        mapItem(
          item = item,
          preselectedTemplateId = preselectedTemplateId,
          branchId = state.activeBranchId,
          branchName = activeBranchLabel,
          isTodayExpected = true,
        )
      }
    } else {
      null
    }
    val bestFit = state.bestFitTemplate?.let { item ->
      val inActiveBranch = state.branchTemplates.any { it.templateId == item.templateId }
      mapItem(
        item = item,
        preselectedTemplateId = preselectedTemplateId,
        branchId = if (inActiveBranch) state.activeBranchId else null,
        branchName = if (inActiveBranch) activeBranchLabel else null,
        isTodayExpected = item.templateId == nextExpectedId,
      )
    }

    val allCombined = buildList {
      val seen = mutableSetOf<String>()
      branchCards.forEach { if (seen.add(it.templateId)) add(it) }
      inactiveBranchGroups.forEach { group ->
        group.templates.forEach { if (seen.add(it.templateId)) add(it) }
      }
      standaloneCards.forEach { if (seen.add(it.templateId)) add(it) }
    }
    val filtered = applyWorkoutsFilterAndSort(allCombined, filters)
    val vibeMuscleNodes: Map<MajorMuscleGroup, MuscleNodeUi> = if (state.muscleSummaries.isNotEmpty()) {
      state.muscleSummaries.map(SharedMuscleNodeMapper::mapSummary).associateBy { it.muscleId }
    } else {
      SharedMuscleNodeMapper.fromReadinessFallback(state.muscleReadinessPct)
    }
    val vibeArmsNode = SharedMuscleNodeMapper.aggregateArmsNode(vibeMuscleNodes)
    val vibeReadinessMap = if (state.muscleReadinessPct.isNotEmpty()) {
      buildVibeReadinessMap(state.muscleReadinessPct)
    } else {
      buildVibeReadinessMap(
        vibeMuscleNodes.mapValues { (_, node) -> node.freshnessPct.roundToInt().coerceIn(0, 100) },
      )
    }

    return TemplatePickerContent(
      selectedMode = filters.selectedMode,
      activeBranchId = state.activeBranchId,
      activeBranchName = activeBranchLabel,
      activeRotationMuscleCounts = aggregateMuscleCounts(branchCards),
      preselectedTemplateId = preselectedTemplateId,
      nextExpectedTemplate = nextExpected,
      bestFitTemplate = bestFit,
      branchTemplates = branchCards,
      inactiveBranches = inactiveBranchGroups,
      standaloneTemplates = standaloneCards,
      filteredWorkouts = filtered,
      totalWorkoutsCount = allCombined.size,
      searchQuery = filters.searchQuery,
      selectedFilterMuscles = filters.selectedFilterMuscles,
      sortBy = filters.sortBy,
      sortDirection = filters.sortDirection,
      setRangeFilter = filters.setRangeFilter,
      selectedVibeMuscles = filters.selectedVibeMuscles,
      vibeMuscleReadinessPct = vibeReadinessMap,
      vibeMuscleNodes = vibeMuscleNodes,
      vibeArmsNode = vibeArmsNode,
      playerVisualMode = state.playerVisualMode,
      activeDeload = state.activeDeload,
      injuredMuscleLabels = state.injuredMuscleIds.map { it.displayName },
      hasAnyCommitsForCopy = state.hasAnyCommitsForCopy,
      isLaunching = isLaunching,
      launchError = launchError,
    )
  }

  private fun mapInactiveBranch(
    group: InactiveBranchPickerGroup,
    preselectedTemplateId: String?,
  ): InactiveBranchUi {
    val mapped = group.templates.map { item ->
      mapItem(
        item = item,
        preselectedTemplateId = preselectedTemplateId,
        branchId = group.branchId,
        branchName = group.branchName,
        isTodayExpected = false,
      )
    }
    return InactiveBranchUi(
      branchId = group.branchId,
      branchName = group.branchName,
      templates = mapped,
      aggregatedMuscleCounts = aggregateMuscleCounts(mapped),
    )
  }

  private fun mapItem(
    item: TemplatePickerItem,
    preselectedTemplateId: String?,
    branchId: String?,
    branchName: String?,
    isTodayExpected: Boolean,
  ): TemplateCardUi {
    val chips = buildMuscleSetCounts(item)
    val totalSets = if (item.muscleSetCounts.isNotEmpty()) {
      item.muscleSetCounts.values.sum()
    } else {
      item.exerciseCount * 3
    }
    val musclesLabel = if (item.targetedMuscleIds.isEmpty()) {
      "General"
    } else {
      item.targetedMuscleIds.joinToString(" · ") { it.displayName }
    }
    return TemplateCardUi(
      templateId = item.templateId,
      name = item.name,
      musclesLabel = musclesLabel,
      targetedMuscles = item.targetedMuscleIds,
      muscleSetCounts = chips,
      totalWorkingSets = totalSets,
      exerciseCount = item.exerciseCount,
      hasMuscleSlots = item.hasMuscleSlots,
      estimatedDurationMinutes = item.estimatedDurationMinutes,
      cycleStatus = item.cycleStatus,
      isPreselected = item.templateId == preselectedTemplateId,
      branchId = branchId,
      branchName = branchName,
      isTodayExpected = isTodayExpected,
    )
  }

  private fun buildMuscleSetCounts(item: TemplatePickerItem): List<MuscleSetCount> {
    if (item.muscleSetCounts.isNotEmpty()) {
      return item.muscleSetCounts.entries
        .filter { it.value > 0 }
        .sortedByDescending { it.value }
        .map { (muscle, count) -> MuscleSetCount(muscle = muscle, setCount = count) }
    }
    if (item.targetedMuscleIds.isEmpty()) return emptyList()
    val perMuscle = ((item.exerciseCount * 3) / item.targetedMuscleIds.size).coerceAtLeast(1)
    return item.targetedMuscleIds.distinct().map { MuscleSetCount(muscle = it, setCount = perMuscle) }
  }

  private fun aggregateMuscleCounts(cards: List<TemplateCardUi>): List<MuscleSetCount> {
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

  private fun buildVibeReadinessMap(
    muscleReadinessPct: Map<MajorMuscleGroup, Int>,
  ): Map<MajorLiftingMuscle, Int> =
    MajorLiftingMuscle.entries.associateWith { liftingMuscle ->
      liftingMuscle.memberMuscles
        .map { member -> muscleReadinessPct[member] ?: 100 }
        .average()
        .roundToInt()
        .coerceIn(0, 100)
    }

  private fun applyWorkoutsFilterAndSort(
    items: List<TemplateCardUi>,
    filters: PickerUiFilterState,
  ): List<TemplateCardUi> {
    val query = filters.searchQuery.trim().lowercase()
    return items
      .filter { card ->
        if (query.isNotEmpty()) {
          val matchesName = card.name.lowercase().contains(query)
          val matchesBranch = card.branchName?.lowercase()?.contains(query) == true
          if (!matchesName && !matchesBranch) return@filter false
        }
        if (filters.selectedFilterMuscles.isNotEmpty()) {
          val cardMuscles = (card.targetedMuscles + card.muscleSetCounts.map { it.muscle }).toSet()
          val matchesAll = filters.selectedFilterMuscles.all { filter ->
            filter.matchingMuscles.any { it in cardMuscles }
          }
          if (!matchesAll) return@filter false
        }
        when (filters.setRangeFilter) {
          WorkoutSetRange.ANY -> true
          WorkoutSetRange.QUICK_LE_12 -> card.totalWorkingSets <= 12
          WorkoutSetRange.STANDARD_13_18 -> card.totalWorkingSets in 13..18
          WorkoutSetRange.HEAVY_19_PLUS -> card.totalWorkingSets >= 19
        }
      }
      .let { filtered ->
        val comparator: Comparator<TemplateCardUi> = when (filters.sortBy) {
          WorkoutSortBy.NAME_AZ -> if (filters.sortDirection == WorkoutSortDirection.ASC) {
            compareBy { it.name.lowercase() }
          } else {
            compareByDescending { it.name.lowercase() }
          }

          WorkoutSortBy.SETS_DESC -> if (filters.sortDirection == WorkoutSortDirection.DESC) {
            compareByDescending<TemplateCardUi> { it.totalWorkingSets }.thenBy { it.name.lowercase() }
          } else {
            compareBy<TemplateCardUi> { it.totalWorkingSets }.thenBy { it.name.lowercase() }
          }

          WorkoutSortBy.DURATION_ASC -> if (filters.sortDirection == WorkoutSortDirection.ASC) {
            compareBy<TemplateCardUi> { it.estimatedDurationMinutes }.thenBy { it.name.lowercase() }
          } else {
            compareByDescending<TemplateCardUi> { it.estimatedDurationMinutes }.thenBy { it.name.lowercase() }
          }
        }
        filtered.sortedWith(comparator)
      }
  }
}
