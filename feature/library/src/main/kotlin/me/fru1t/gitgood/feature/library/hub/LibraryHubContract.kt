package me.fru1t.gitgood.feature.library.hub

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.nav.LibraryTab
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.MuscleSetCount
import me.fru1t.gitgood.core.ui.components.WorkoutFilterMuscle
import me.fru1t.gitgood.core.ui.components.WorkoutSetRange
import me.fru1t.gitgood.core.ui.components.WorkoutSortBy
import me.fru1t.gitgood.core.ui.components.WorkoutSortDirection
import me.fru1t.gitgood.core.ui.components.WorkoutSummaryCardData

/** Root UI state for the unified Library hub (`View 13`, Rotations + Workouts tabs). */
@Immutable
data class LibraryHubUiState(
  val selectedTab: LibraryTab = LibraryTab.ROTATIONS,
  val loadState: UiLoadState<LibraryHubContent> = UiLoadState.Loading,
  val pendingConfirmation: LibraryHubConfirmation? = null,
  val pendingRotationLaunch: WorkoutSummaryCardData? = null,
  val isSubmitting: Boolean = false,
  val actionError: String? = null,
)

/** Loaded content backing the Rotations and Workouts tabs of the unified Library hub. */
@Immutable
data class LibraryHubContent(
  val activeRotation: ActiveRotationUi? = null,
  val inactiveRotations: List<InactiveRotationUi> = emptyList(),
  val filteredWorkouts: List<WorkoutSummaryCardData> = emptyList(),
  val totalWorkoutsCount: Int = 0,
  val rotationsCount: Int = 0,
  val hasActiveDraft: Boolean = false,
  val searchQuery: String = "",
  val selectedFilterMuscles: Set<WorkoutFilterMuscle> = emptySet(),
  val sortBy: WorkoutSortBy = WorkoutSortBy.NAME_AZ,
  val sortDirection: WorkoutSortDirection = WorkoutSortDirection.ASC,
  val setRangeFilter: WorkoutSetRange = WorkoutSetRange.ANY,
)

/** Active rotation card UI model with cycle progress and ordered workouts. */
@Immutable
data class ActiveRotationUi(
  val branchId: String,
  val branchName: String,
  val cycleId: String,
  val cycleStartedLabel: String,
  val sequenceIntact: Boolean,
  val sequenceStatusLabel: String,
  val completedCount: Int = 0,
  val completedOrSkippedCount: Int,
  val totalTemplatesCount: Int,
  val nextExpectedTemplateId: String?,
  val aggregatedMuscleCounts: List<MuscleSetCount>,
  val workouts: List<WorkoutSummaryCardData>,
)

/** Inactive rotation card UI model with ordered workout cards (expanded by default). */
@Immutable
data class InactiveRotationUi(
  val branchId: String,
  val branchName: String,
  val completedCyclesCount: Int,
  val aggregatedMuscleCounts: List<MuscleSetCount>,
  val workouts: List<WorkoutSummaryCardData>,
)

/** Destructive or irreversible confirmation modal states for Rotations and Workouts. */
sealed interface LibraryHubConfirmation {
  data class ResetCycle(
    val cycleId: String,
    val rotationName: String,
  ) : LibraryHubConfirmation

  data class SwitchActiveRotation(
    val targetBranchId: String,
    val targetBranchName: String,
    val activeBranchName: String,
    val completedCount: Int,
  ) : LibraryHubConfirmation

  data class DeactivateActiveRotation(
    val activeBranchName: String,
    val completedCount: Int,
  ) : LibraryHubConfirmation

  data class DeleteRotation(
    val branchId: String,
    val rotationName: String,
  ) : LibraryHubConfirmation

  data class DeleteWorkout(
    val templateId: String,
    val workoutName: String,
  ) : LibraryHubConfirmation
}

/** User interactions for the Library hub shell, Rotations tab, and Workouts tab. */
sealed interface LibraryHubUiEvent {
  data object RetryLoad : LibraryHubUiEvent
  data object BackClicked : LibraryHubUiEvent
  data object DismissActionError : LibraryHubUiEvent
  data class TabSelected(val tab: LibraryTab) : LibraryHubUiEvent

  data object CreateRotationClicked : LibraryHubUiEvent
  data object AiArchitectClicked : LibraryHubUiEvent
  data object CreateWorkoutClicked : LibraryHubUiEvent
  data object AiWorkoutPlannerClicked : LibraryHubUiEvent

  data class EditRotationClicked(val branchId: String) : LibraryHubUiEvent
  data class DuplicateRotationClicked(val branchId: String) : LibraryHubUiEvent
  data class RequestDeleteRotation(
    val branchId: String,
    val rotationName: String,
  ) : LibraryHubUiEvent

  data class ActivateRotationClicked(val branchId: String) : LibraryHubUiEvent
  data object DeactivateActiveRotationClicked : LibraryHubUiEvent
  data object SkipCurrentWorkoutClicked : LibraryHubUiEvent
  data class SkipTemplateClicked(
    val cycleId: String,
    val templateId: String,
  ) : LibraryHubUiEvent

  data class RequestResetCycle(
    val cycleId: String,
    val rotationName: String,
  ) : LibraryHubUiEvent

  data class EditWorkoutClicked(val templateId: String) : LibraryHubUiEvent
  data class DuplicateWorkoutClicked(val templateId: String) : LibraryHubUiEvent
  data class RequestDeleteWorkout(
    val templateId: String,
    val workoutName: String,
  ) : LibraryHubUiEvent

  data class StartWorkoutDirect(
    val templateId: String,
    val branchId: String?,
  ) : LibraryHubUiEvent

  data class RequestStartFromWorkoutsTab(val card: WorkoutSummaryCardData) : LibraryHubUiEvent
  data object LaunchPendingInRotation : LibraryHubUiEvent
  data object LaunchPendingStandalone : LibraryHubUiEvent
  data object DismissRotationLaunchChoice : LibraryHubUiEvent

  data class SearchQueryChanged(val query: String) : LibraryHubUiEvent
  data class FilterMuscleToggled(val muscle: WorkoutFilterMuscle?) : LibraryHubUiEvent
  data class SortBySelected(val sortBy: WorkoutSortBy) : LibraryHubUiEvent
  data class SetRangeSelected(val range: WorkoutSetRange) : LibraryHubUiEvent

  data object ConfirmPendingAction : LibraryHubUiEvent
  data object DismissConfirmation : LibraryHubUiEvent
}

/** One-shot navigation and message effects from [LibraryHubViewModel]. */
sealed interface LibraryHubUiEffect {
  data class Navigate(val route: NavRoute) : LibraryHubUiEffect
  data object NavigateToActiveWorkout : LibraryHubUiEffect
  data object NavigateBack : LibraryHubUiEffect
  data class ShowMessage(val message: String) : LibraryHubUiEffect
}
