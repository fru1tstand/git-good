package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.branches.BalanceSuggestion
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.ui.UiLoadState

@Immutable
data class BranchBuilderUiState(
  val branchId: String? = null,
  val isEditMode: Boolean = false,
  val loadState: UiLoadState<BranchBuilderContent> = UiLoadState.Loading,
  val isAttachTemplateDialogOpen: Boolean = false,
  val showDiscardConfirmation: Boolean = false,
  val isSubmitting: Boolean = false,
  val actionError: String? = null,
)

@Immutable
data class BranchBuilderContent(
  val name: String,
  val nameError: String?,
  val attachedTemplates: List<BranchBuilderTemplateRowUi>,
  val availableTemplatesToAttach: List<AttachableTemplateOptionUi>,
  val templateCountError: String?,
  val canAddMoreTemplates: Boolean,
  val isEditingActiveBranchCycleNote: Boolean,
  val focusOverrides: Map<MajorMuscleGroup, FocusPriority>,
  val balancePreview: BalancePreviewUi,
  val hasUnsavedChanges: Boolean,
  val isSaveEnabled: Boolean,
)

@Immutable
data class BranchBuilderTemplateRowUi(
  val templateId: String,
  val orderNumber: Int,
  val name: String,
  val exerciseCountLabel: String,
  val targetedMusclesLabel: String,
  val estimatedDurationLabel: String,
)

@Immutable
data class AttachableTemplateOptionUi(
  val templateId: String,
  val name: String,
  val exerciseCountLabel: String,
  val targetedMusclesLabel: String,
)

@Immutable
data class BalancePreviewUi(
  val isComputing: Boolean = false,
  val nonagonRows: List<NonagonMusclePreviewRowUi> = emptyList(),
  val subRegionGroups: List<SubRegionGroupPreviewUi> = emptyList(),
  val suggestions: List<BalanceSuggestion> = emptyList(),
)

@Immutable
data class NonagonMusclePreviewRowUi(
  val muscle: MajorMuscleGroup,
  val projectedPercentLabel: String,
  val targetPercentLabel: String,
  val scoreNormalized: Float,
  val scoreLabel: String,
)

@Immutable
data class SubRegionGroupPreviewUi(
  val muscle: MajorMuscleGroup,
  val rows: List<SubRegionRowUi>,
)

@Immutable
data class SubRegionRowUi(
  val subRegion: MuscleSubRegion,
  val projectedPercentLabel: String,
  val targetPercentLabel: String,
  val isBonusOnly: Boolean = false,
)

sealed interface BranchBuilderUiEvent {
  data object RetryLoad : BranchBuilderUiEvent
  data object DismissActionError : BranchBuilderUiEvent
  data class NameChanged(val name: String) : BranchBuilderUiEvent
  data object OpenAttachTemplateDialog : BranchBuilderUiEvent
  data object DismissAttachTemplateDialog : BranchBuilderUiEvent
  data class AttachTemplateSelected(val templateId: String) : BranchBuilderUiEvent
  data object CreateNewTemplateClicked : BranchBuilderUiEvent
  data class EditTemplateClicked(val templateId: String) : BranchBuilderUiEvent
  data class MoveTemplateUp(val templateId: String) : BranchBuilderUiEvent
  data class MoveTemplateDown(val templateId: String) : BranchBuilderUiEvent
  data class RemoveTemplate(val templateId: String) : BranchBuilderUiEvent
  data class FocusOverrideChanged(
    val muscle: MajorMuscleGroup,
    val priority: FocusPriority,
  ) : BranchBuilderUiEvent

  data class SuggestionClicked(val suggestion: BalanceSuggestion) : BranchBuilderUiEvent
  data class SaveClicked(val setActive: Boolean) : BranchBuilderUiEvent
  data object BackClicked : BranchBuilderUiEvent
  data object ConfirmDiscard : BranchBuilderUiEvent
  data object DismissDiscard : BranchBuilderUiEvent
}

sealed interface BranchBuilderUiEffect {
  data class Navigate(val route: NavRoute) : BranchBuilderUiEffect
  data class BranchSaved(
    val branchId: String,
    val setActive: Boolean,
  ) : BranchBuilderUiEffect

  data object NavigateBack : BranchBuilderUiEffect
}
