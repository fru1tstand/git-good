package me.fru1t.gitgood.feature.today.picker

import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.InactiveBranchPickerGroup
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerItem
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle
import me.fru1t.gitgood.core.ui.components.WorkoutFilterMuscle
import me.fru1t.gitgood.core.ui.components.WorkoutSetRange
import me.fru1t.gitgood.core.ui.components.WorkoutSortBy
import me.fru1t.gitgood.core.ui.components.WorkoutSortDirection
import me.fru1t.gitgood.core.ui.components.aggregateMuscleSetCounts
import me.fru1t.gitgood.core.ui.components.buildWorkoutMuscleSetCounts
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.components.filterAndSortWorkouts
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
    val filtered = filterAndSortWorkouts(
      items = allCombined,
      searchQuery = filters.searchQuery,
      selectedFilterMuscles = filters.selectedFilterMuscles,
      setRangeFilter = filters.setRangeFilter,
      sortBy = filters.sortBy,
      sortDirection = filters.sortDirection,
    )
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
      activeRotationMuscleCounts = aggregateMuscleSetCounts(branchCards),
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
      aggregatedMuscleCounts = aggregateMuscleSetCounts(mapped),
    )
  }

  private fun mapItem(
    item: TemplatePickerItem,
    preselectedTemplateId: String?,
    branchId: String?,
    branchName: String?,
    isTodayExpected: Boolean,
  ): TemplateCardUi {
    val chips = buildWorkoutMuscleSetCounts(
      muscleSetCounts = item.muscleSetCounts,
      targetedMuscleIds = item.targetedMuscleIds,
      exerciseCount = item.exerciseCount,
    )
    val totalSets = if (item.muscleSetCounts.isNotEmpty()) {
      item.muscleSetCounts.values.sum()
    } else {
      item.exerciseCount * 3
    }
    return TemplateCardUi(
      templateId = item.templateId,
      name = item.name,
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
}
