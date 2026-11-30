package me.fru1t.gitgood.feature.branches.hub

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.ui.UiLoadState

@Immutable
data class BranchesHubUiState(
  val loadState: UiLoadState<BranchesHubContent> = UiLoadState.Loading,
  val pendingConfirmation: BranchesHubConfirmation? = null,
  val isSubmitting: Boolean = false,
  val actionError: String? = null,
)

@Immutable
data class BranchesHubContent(
  val activeBranch: ActiveBranchDetailUi? = null,
  val inactiveBranches: List<InactiveBranchRowUi> = emptyList(),
  val standaloneTemplates: List<StandaloneTemplateRowUi> = emptyList(),
)

@Immutable
data class ActiveBranchDetailUi(
  val branchId: String,
  val branchName: String,
  val cycleId: String,
  val cycleStartedLabel: String,
  val sequenceIntact: Boolean,
  val sequenceStatusLabel: String,
  val completedOrSkippedCount: Int,
  val totalTemplatesCount: Int,
  val nextExpectedTemplateId: String?,
  val templates: List<CycleTemplateRowUi>,
)

@Immutable
data class CycleTemplateRowUi(
  val templateId: String,
  val name: String,
  val status: CycleTemplateStatus,
  val statusLabel: String,
  val isNextExpected: Boolean,
  val targetedMusclesLabel: String,
  val exerciseCountLabel: String,
  val estimatedDurationLabel: String,
)

@Immutable
data class InactiveBranchRowUi(
  val branchId: String,
  val name: String,
  val templateCount: Int,
  val completedCyclesCount: Int,
  val templateNamesPreview: String,
)

@Immutable
data class StandaloneTemplateRowUi(
  val templateId: String,
  val name: String,
  val targetedMusclesLabel: String,
  val exerciseCountLabel: String,
  val estimatedDurationLabel: String,
)

sealed interface BranchesHubConfirmation {
  data class ResetCycle(
    val cycleId: String,
    val branchName: String,
  ) : BranchesHubConfirmation

  data class DeleteBranch(
    val branchId: String,
    val branchName: String,
  ) : BranchesHubConfirmation

  data class DeleteTemplate(
    val templateId: String,
    val templateName: String,
  ) : BranchesHubConfirmation
}

sealed interface BranchesHubUiEvent {
  data object RetryLoad : BranchesHubUiEvent
  data object DismissActionError : BranchesHubUiEvent
  data object CreateBranchClicked : BranchesHubUiEvent
  data object CreateTemplateClicked : BranchesHubUiEvent
  data object AiBranchArchitectClicked : BranchesHubUiEvent
  data object SingleWorkoutPlannerClicked : BranchesHubUiEvent
  data class StartTemplateClicked(val templateId: String) : BranchesHubUiEvent
  data class EditTemplateClicked(val templateId: String) : BranchesHubUiEvent
  data class DuplicateTemplateClicked(val templateId: String) : BranchesHubUiEvent
  data class RequestDeleteTemplate(
    val templateId: String,
    val templateName: String,
  ) : BranchesHubUiEvent

  data class SkipTemplateClicked(
    val cycleId: String,
    val templateId: String,
  ) : BranchesHubUiEvent

  data object SkipCurrentWorkoutClicked : BranchesHubUiEvent
  data class RequestResetCycle(
    val cycleId: String,
    val branchName: String,
  ) : BranchesHubUiEvent

  data object DeactivateActiveBranchClicked : BranchesHubUiEvent
  data class ActivateBranchClicked(val branchId: String) : BranchesHubUiEvent
  data class EditBranchClicked(val branchId: String) : BranchesHubUiEvent
  data class DuplicateBranchClicked(val branchId: String) : BranchesHubUiEvent
  data class RequestDeleteBranch(
    val branchId: String,
    val branchName: String,
  ) : BranchesHubUiEvent

  data object ConfirmPendingAction : BranchesHubUiEvent
  data object DismissConfirmation : BranchesHubUiEvent
}

sealed interface BranchesHubUiEffect {
  data class Navigate(val route: NavRoute) : BranchesHubUiEffect
}
