package me.fru1t.gitgood.feature.today.picker

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.MajorLiftingMuscle
import me.fru1t.gitgood.core.ui.components.MuscleSetCount
import me.fru1t.gitgood.core.ui.components.WorkoutFilterMuscle
import me.fru1t.gitgood.feature.today.common.MuscleNodeUi

enum class PickerDeckMode {
  ROTATIONS,
  WORKOUTS,
  VIBES,
}

enum class WorkoutSortBy {
  NAME_AZ,
  SETS_DESC,
  DURATION_ASC,
}

enum class WorkoutSortDirection {
  ASC,
  DESC,
}

fun WorkoutSortBy.defaultDirection(): WorkoutSortDirection = when (this) {
  WorkoutSortBy.NAME_AZ -> WorkoutSortDirection.ASC
  WorkoutSortBy.SETS_DESC -> WorkoutSortDirection.DESC
  WorkoutSortBy.DURATION_ASC -> WorkoutSortDirection.ASC
}

enum class WorkoutSetRange {
  ANY,
  QUICK_LE_12,
  STANDARD_13_18,
  HEAVY_19_PLUS,
}

@Immutable
data class TemplatePickerUiState(
  val loadState: UiLoadState<TemplatePickerContent> = UiLoadState.Loading,
  val emptyContent: TemplatePickerContent? = null,
)

@Immutable
data class InactiveBranchUi(
  val branchId: String,
  val branchName: String,
  val templates: List<TemplateCardUi>,
  val aggregatedMuscleCounts: List<MuscleSetCount>,
)

@Immutable
data class TemplatePickerContent(
  val selectedMode: PickerDeckMode = PickerDeckMode.ROTATIONS,
  val activeBranchId: String? = null,
  val activeBranchName: String? = null,
  val activeRotationMuscleCounts: List<MuscleSetCount> = emptyList(),
  val preselectedTemplateId: String? = null,
  val nextExpectedTemplate: TemplateCardUi? = null,
  val bestFitTemplate: TemplateCardUi? = null,
  val branchTemplates: List<TemplateCardUi> = emptyList(),
  val inactiveBranches: List<InactiveBranchUi> = emptyList(),
  val standaloneTemplates: List<TemplateCardUi> = emptyList(),
  val filteredWorkouts: List<TemplateCardUi> = emptyList(),
  val totalWorkoutsCount: Int = 0,
  val searchQuery: String = "",
  val selectedFilterMuscles: Set<WorkoutFilterMuscle> = emptySet(),
  val sortBy: WorkoutSortBy = WorkoutSortBy.NAME_AZ,
  val sortDirection: WorkoutSortDirection = WorkoutSortDirection.ASC,
  val setRangeFilter: WorkoutSetRange = WorkoutSetRange.ANY,
  val selectedVibeMuscles: List<MajorLiftingMuscle> = emptyList(),
  val vibeMuscleReadinessPct: Map<MajorLiftingMuscle, Int> = emptyMap(),
  val vibeMuscleNodes: Map<MajorMuscleGroup, MuscleNodeUi> = emptyMap(),
  val vibeArmsNode: MuscleNodeUi? = null,
  val playerVisualMode: PlayerVisualMode = PlayerVisualMode.MALE,
  val activeDeload: Boolean = false,
  val injuredMuscleLabels: List<String> = emptyList(),
  val hasAnyCommitsForCopy: Boolean = false,
  val isLaunching: Boolean = false,
  val launchError: String? = null,
)

@Immutable
data class TemplateCardUi(
  val templateId: String,
  val name: String,
  val musclesLabel: String,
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
  val isTodayExpected: Boolean = false,
)

sealed interface TemplatePickerUiEvent {
  data object RetryLoad : TemplatePickerUiEvent
  data object CloseClicked : TemplatePickerUiEvent
  data object DismissLaunchError : TemplatePickerUiEvent
  data class DeckModeSelected(val mode: PickerDeckMode) : TemplatePickerUiEvent
  data class SearchQueryChanged(val query: String) : TemplatePickerUiEvent
  data class FilterMuscleToggled(val muscle: WorkoutFilterMuscle?) : TemplatePickerUiEvent
  data class SortBySelected(val sortBy: WorkoutSortBy) : TemplatePickerUiEvent
  data class SetRangeSelected(val range: WorkoutSetRange) : TemplatePickerUiEvent
  data class VibeMuscleToggled(val muscle: MajorLiftingMuscle) : TemplatePickerUiEvent
  data object ClearVibeMuscles : TemplatePickerUiEvent
  data object StageMuscleSlotsClicked : TemplatePickerUiEvent
  data class TemplateSelected(
    val templateId: String,
    val isBranchTemplate: Boolean,
    val explicitBranchId: String? = null,
  ) : TemplatePickerUiEvent

  data object BlankSlateClicked : TemplatePickerUiEvent
  data object PlanWithAiLocalClicked : TemplatePickerUiEvent
  data object CopyCommitClicked : TemplatePickerUiEvent
  data class CommitPicked(val commitId: String) : TemplatePickerUiEvent
  data object CreateTemplateClicked : TemplatePickerUiEvent
  data object CreateRotationClicked : TemplatePickerUiEvent
  data class EditRotationClicked(val branchId: String) : TemplatePickerUiEvent
  data class EditTemplateClicked(val templateId: String) : TemplatePickerUiEvent
}

sealed interface TemplatePickerUiEffect {
  data object NavigateToActiveWorkout : TemplatePickerUiEffect
  data class Navigate(val route: NavRoute) : TemplatePickerUiEffect
  data object NavigateBack : TemplatePickerUiEffect
}
