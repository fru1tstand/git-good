package me.fru1t.gitgood.feature.branches.planner

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.branches.BalanceSuggestion
import me.fru1t.gitgood.core.contracts.branches.BranchOutputMode
import me.fru1t.gitgood.core.contracts.branches.BranchProposal
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.UiLoadState

@Immutable
data class AiBranchArchitectUiState(
  val loadState: UiLoadState<AiBranchArchitectContent> = UiLoadState.Loading,
  val isSubmitting: Boolean = false,
  val actionError: String? = null,
)

@Immutable
data class AiBranchArchitectContent(
  val templateCount: Int,
  val canDecrementTemplateCount: Boolean,
  val canIncrementTemplateCount: Boolean,
  val outputMode: BranchOutputMode,
  val catalogScope: CatalogScope,
  val focusOverrides: Map<MajorMuscleGroup, FocusPriority>,
  val selectedEquipment: Set<EquipmentType>,
  val goalPrompt: String,
  val refinementPrompt: String,
  val isGeminiKeyConfigured: Boolean,
  val authConfigWarning: String?,
  val proposalState: UiLoadState<BranchProposalUi>,
  val lastErrorInfo: ArchitectErrorInfo? = null,
)

@Immutable
data class ArchitectErrorInfo(
  val title: String,
  val message: String,
  val isAuthError: Boolean,
  val isOfflineOrTimeout: Boolean,
  val isSchemaInvalid: Boolean,
  val error: AppError,
)

@Immutable
data class BranchProposalUi(
  val branchName: String,
  val outputMode: BranchOutputMode,
  val rationale: String,
  val templates: List<ArchitectTemplatePreviewUi>,
  val nonagonSummaryRows: List<ArchitectNonagonRowUi>,
  val suggestions: List<BalanceSuggestion>,
  val proposedNewExerciseNames: List<String>,
)

@Immutable
data class ArchitectTemplatePreviewUi(
  val index: Int,
  val name: String,
  val itemCountLabel: String,
  val itemSummaries: List<String>,
  val musclesLabel: String,
)

@Immutable
data class ArchitectNonagonRowUi(
  val muscle: MajorMuscleGroup,
  val projectedPercentLabel: String,
  val targetPercentLabel: String,
  val scoreLabel: String,
)

sealed interface AiBranchArchitectUiEvent {
  data object RetryLoad : AiBranchArchitectUiEvent
  data object DismissActionError : AiBranchArchitectUiEvent

  data object DecrementTemplateCount : AiBranchArchitectUiEvent
  data object IncrementTemplateCount : AiBranchArchitectUiEvent
  data class SetTemplateCount(val count: Int) : AiBranchArchitectUiEvent

  data class OutputModeChanged(val mode: BranchOutputMode) : AiBranchArchitectUiEvent
  data class CatalogScopeChanged(val scope: CatalogScope) : AiBranchArchitectUiEvent
  data class ToggleFocusMuscle(val muscle: MajorMuscleGroup) : AiBranchArchitectUiEvent
  data class SetMuscleFocusPriority(
    val muscle: MajorMuscleGroup,
    val priority: FocusPriority,
  ) : AiBranchArchitectUiEvent

  data class ToggleEquipmentFilter(val equipment: EquipmentType) : AiBranchArchitectUiEvent
  data class GoalPromptChanged(val prompt: String) : AiBranchArchitectUiEvent
  data class RefinementPromptChanged(val prompt: String) : AiBranchArchitectUiEvent

  data object GenerateProposal : AiBranchArchitectUiEvent
  data object RefineProposal : AiBranchArchitectUiEvent
  data object CancelGeneration : AiBranchArchitectUiEvent
  data object RetryGeneration : AiBranchArchitectUiEvent

  data object OpenInManualBuilder : AiBranchArchitectUiEvent
  data object OpenBlankManualBuilder : AiBranchArchitectUiEvent
  data object SaveAndActivateBranch : AiBranchArchitectUiEvent
  data object DiscardProposal : AiBranchArchitectUiEvent

  data object ConfigureGeminiClicked : AiBranchArchitectUiEvent
  data object BackClicked : AiBranchArchitectUiEvent
}

sealed interface AiBranchArchitectUiEffect {
  data class Navigate(val route: NavRoute) : AiBranchArchitectUiEffect
  data class OpenProposalInManualBuilder(
    val proposal: BranchProposal,
    val route: NavRoute.ManualBranchBuilder,
  ) : AiBranchArchitectUiEffect

  data class BranchSavedAndActivated(val branchId: String) : AiBranchArchitectUiEffect
  data object NavigateBack : AiBranchArchitectUiEffect
}
