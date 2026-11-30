package me.fru1t.gitgood.feature.today.picker

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.ui.UiLoadState

@Immutable
data class TemplatePickerUiState(
  val loadState: UiLoadState<TemplatePickerContent> = UiLoadState.Loading,
  val emptyContent: TemplatePickerContent? = null,
)

@Immutable
data class TemplatePickerContent(
  val effortSlider: Int = 5,
  val effortTargetLabel: String = "",
  val activeBranchId: String? = null,
  val preselectedTemplateId: String? = null,
  val nextExpectedTemplate: TemplateCardUi? = null,
  val bestFitTemplate: TemplateCardUi? = null,
  val branchTemplates: List<TemplateCardUi> = emptyList(),
  val standaloneTemplates: List<TemplateCardUi> = emptyList(),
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
  val exerciseCount: Int,
  val hasMuscleSlots: Boolean,
  val estimatedDurationMinutes: Int,
  val cycleStatus: CycleTemplateStatus? = null,
  val isPreselected: Boolean = false,
)

sealed interface TemplatePickerUiEvent {
  data object RetryLoad : TemplatePickerUiEvent
  data object CloseClicked : TemplatePickerUiEvent
  data object DismissLaunchError : TemplatePickerUiEvent
  data class EffortSliderChanged(val value: Int) : TemplatePickerUiEvent
  data class TemplateSelected(
    val templateId: String,
    val isBranchTemplate: Boolean,
  ) : TemplatePickerUiEvent

  data object BlankSlateClicked : TemplatePickerUiEvent
  data object PlanWithAiLocalClicked : TemplatePickerUiEvent
  data object CopyCommitClicked : TemplatePickerUiEvent
  data class CommitPicked(val commitId: String) : TemplatePickerUiEvent
  data object CreateTemplateClicked : TemplatePickerUiEvent
}

sealed interface TemplatePickerUiEffect {
  data object NavigateToActiveWorkout : TemplatePickerUiEffect
  data class Navigate(val route: NavRoute) : TemplatePickerUiEffect
  data object NavigateBack : TemplatePickerUiEffect
}
