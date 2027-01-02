package me.fru1t.gitgood.feature.library.hub

import me.fru1t.gitgood.core.contracts.branches.ActiveBranchHubDetail
import me.fru1t.gitgood.core.contracts.branches.BranchesHubState
import me.fru1t.gitgood.core.contracts.branches.InactiveBranchSummary
import me.fru1t.gitgood.core.contracts.branches.LibraryWorkoutSummary
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.ui.components.WorkoutFilterMuscle
import me.fru1t.gitgood.core.ui.components.WorkoutSetRange
import me.fru1t.gitgood.core.ui.components.WorkoutSortBy
import me.fru1t.gitgood.core.ui.components.WorkoutSortDirection
import me.fru1t.gitgood.core.ui.components.WorkoutSummaryCardData
import me.fru1t.gitgood.core.ui.components.aggregateMuscleSetCounts
import me.fru1t.gitgood.core.ui.components.buildWorkoutMuscleSetCounts
import me.fru1t.gitgood.core.ui.components.filterAndSortWorkouts

internal data class LibraryWorkoutsFilterState(
  val searchQuery: String = "",
  val selectedFilterMuscles: Set<WorkoutFilterMuscle> = emptySet(),
  val sortBy: WorkoutSortBy = WorkoutSortBy.NAME_AZ,
  val sortDirection: WorkoutSortDirection = WorkoutSortDirection.ASC,
  val setRangeFilter: WorkoutSetRange = WorkoutSetRange.ANY,
)

/** Maps [BranchesHubState] and local Workouts filter state into [LibraryHubContent]. */
internal object LibraryHubUiMapper {

  fun map(
    state: BranchesHubState,
    filters: LibraryWorkoutsFilterState,
  ): LibraryHubContent {
    val activeRotation = state.activeBranch?.let(::mapActiveRotation)
    val inactiveRotations = state.inactiveBranches.map(::mapInactiveRotation)
    val allWorkoutCards = buildAllWorkoutCards(state)
    val filteredWorkouts = filterAndSortWorkouts(
      items = allWorkoutCards,
      searchQuery = filters.searchQuery,
      selectedFilterMuscles = filters.selectedFilterMuscles,
      setRangeFilter = filters.setRangeFilter,
      sortBy = filters.sortBy,
      sortDirection = filters.sortDirection,
    )
    return LibraryHubContent(
      activeRotation = activeRotation,
      inactiveRotations = inactiveRotations,
      filteredWorkouts = filteredWorkouts,
      totalWorkoutsCount = allWorkoutCards.size,
      rotationsCount = (if (activeRotation != null) 1 else 0) + inactiveRotations.size,
      hasActiveDraft = state.hasActiveDraft,
      searchQuery = filters.searchQuery,
      selectedFilterMuscles = filters.selectedFilterMuscles,
      sortBy = filters.sortBy,
      sortDirection = filters.sortDirection,
      setRangeFilter = filters.setRangeFilter,
    )
  }

  private fun mapActiveRotation(detail: ActiveBranchHubDetail): ActiveRotationUi {
    val workouts = detail.templatesWithStatus.map { tpl ->
      val counts = buildWorkoutMuscleSetCounts(
        muscleSetCounts = tpl.muscleSetCounts,
        targetedMuscleIds = tpl.targetedMuscleIds,
        exerciseCount = tpl.exerciseCount,
      )
      WorkoutSummaryCardData(
        templateId = tpl.templateId,
        name = tpl.name,
        targetedMuscles = tpl.targetedMuscleIds,
        muscleSetCounts = counts,
        totalWorkingSets = tpl.muscleSetCounts.values.sum().takeIf { it > 0 } ?: (tpl.exerciseCount * 3),
        exerciseCount = tpl.exerciseCount,
        hasMuscleSlots = tpl.hasMuscleSlots,
        estimatedDurationMinutes = tpl.estimatedDurationMinutes,
        cycleStatus = tpl.status,
        branchId = detail.branch.id,
        branchName = detail.branch.name,
        isActiveBranch = true,
        isTodayExpected = tpl.templateId == detail.nextExpectedTemplateId,
      )
    }
    val completedCount = detail.templatesWithStatus.count {
      it.status == CycleTemplateStatus.COMPLETE
    }
    val doneCount = detail.templatesWithStatus.count {
      it.status == CycleTemplateStatus.COMPLETE || it.status == CycleTemplateStatus.SKIPPED
    }
    return ActiveRotationUi(
      branchId = detail.branch.id,
      branchName = detail.branch.name,
      cycleId = detail.openCycle.id,
      cycleStartedLabel = "Started ${detail.openCycle.startedLocalDate}",
      sequenceIntact = detail.openCycle.sequenceIntact,
      sequenceStatusLabel = if (detail.openCycle.sequenceIntact) "Sequence Intact" else "Sequence Broken",
      completedCount = completedCount,
      completedOrSkippedCount = doneCount,
      totalTemplatesCount = detail.templatesWithStatus.size,
      nextExpectedTemplateId = detail.nextExpectedTemplateId,
      aggregatedMuscleCounts = aggregateMuscleSetCounts(workouts),
      workouts = workouts,
    )
  }

  private fun mapInactiveRotation(summary: InactiveBranchSummary): InactiveRotationUi {
    val workouts = summary.templates.map(::mapWorkoutSummary)
    return InactiveRotationUi(
      branchId = summary.branch.id,
      branchName = summary.branch.name,
      completedCyclesCount = summary.completedCyclesCount,
      aggregatedMuscleCounts = aggregateMuscleSetCounts(workouts),
      workouts = workouts,
    )
  }

  private fun buildAllWorkoutCards(state: BranchesHubState): List<WorkoutSummaryCardData> {
    if (state.allWorkouts.isNotEmpty()) {
      return state.allWorkouts.map(::mapWorkoutSummary)
    }
    val activeBranchId = state.activeBranch?.branch?.id
    val activeBranchName = state.activeBranch?.branch?.name
    val activeCards = state.activeBranch?.templatesWithStatus?.map { tpl ->
      val counts = buildWorkoutMuscleSetCounts(tpl.muscleSetCounts, tpl.targetedMuscleIds, tpl.exerciseCount)
      WorkoutSummaryCardData(
        templateId = tpl.templateId,
        name = tpl.name,
        targetedMuscles = tpl.targetedMuscleIds,
        muscleSetCounts = counts,
        totalWorkingSets = tpl.muscleSetCounts.values.sum().takeIf { it > 0 } ?: (tpl.exerciseCount * 3),
        exerciseCount = tpl.exerciseCount,
        hasMuscleSlots = tpl.hasMuscleSlots,
        estimatedDurationMinutes = tpl.estimatedDurationMinutes,
        branchId = activeBranchId,
        branchName = activeBranchName,
        isActiveBranch = true,
      )
    }.orEmpty()
    val inactiveCards = state.inactiveBranches.flatMap { it.templates.map(::mapWorkoutSummary) }
    val standaloneCards = state.standaloneTemplates.map { tpl ->
      val counts = buildWorkoutMuscleSetCounts(emptyMap(), tpl.targetedMuscleIds, tpl.exerciseCount)
      WorkoutSummaryCardData(
        templateId = tpl.templateId,
        name = tpl.name,
        targetedMuscles = tpl.targetedMuscleIds,
        muscleSetCounts = counts,
        totalWorkingSets = tpl.exerciseCount * 3,
        exerciseCount = tpl.exerciseCount,
        hasMuscleSlots = false,
        estimatedDurationMinutes = tpl.estimatedDurationMinutes,
      )
    }
    return (activeCards + inactiveCards + standaloneCards).distinctBy { it.templateId }
  }

  private fun mapWorkoutSummary(summary: LibraryWorkoutSummary): WorkoutSummaryCardData {
    val counts = buildWorkoutMuscleSetCounts(
      muscleSetCounts = summary.muscleSetCounts,
      targetedMuscleIds = summary.targetedMuscleIds,
      exerciseCount = summary.exerciseCount,
    )
    return WorkoutSummaryCardData(
      templateId = summary.templateId,
      name = summary.name,
      targetedMuscles = summary.targetedMuscleIds,
      muscleSetCounts = counts,
      totalWorkingSets = summary.muscleSetCounts.values.sum().takeIf { it > 0 }
        ?: (summary.exerciseCount * 3),
      exerciseCount = summary.exerciseCount,
      hasMuscleSlots = summary.hasMuscleSlots,
      estimatedDurationMinutes = summary.estimatedDurationMinutes,
      branchId = summary.branchId,
      branchName = summary.branchName,
      isActiveBranch = summary.isActiveBranch,
    )
  }

  fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> "${error.field}: ${error.reason}"
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} not found"
    else -> "Rotation operation failed."
  }
}
