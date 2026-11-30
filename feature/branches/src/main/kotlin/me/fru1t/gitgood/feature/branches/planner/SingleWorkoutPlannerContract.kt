package me.fru1t.gitgood.feature.branches.planner

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.CatalogScope
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.UiLoadState

@Immutable
enum class PlanSource {
  LOCAL,
  AI,
}

@Immutable
enum class PlannerDisplayMode {
  SIDE_BY_SIDE,
  LOCAL_ONLY,
  AI_ONLY,
}

@Immutable
data class SingleWorkoutPlannerUiState(
  val loadState: UiLoadState<SingleWorkoutPlannerContent> = UiLoadState.Loading,
  val isSubmitting: Boolean = false,
  val actionError: String? = null,
  val statusMessage: String? = null,
  val saveTemplateDialog: SavePlanAsTemplateDialogState? = null,
)

@Immutable
data class SavePlanAsTemplateDialogState(
  val source: PlanSource,
  val templateName: String,
)

@Immutable
data class SingleWorkoutPlannerContent(
  val targetDurationMinutes: Int,
  val selectedMuscles: Set<MajorMuscleGroup>,
  val selectedEquipment: Set<EquipmentType>,
  val effortSlider: Int,
  val catalogScope: CatalogScope,
  val refinementPrompt: String,
  val displayMode: PlannerDisplayMode,
  val isGeminiKeyConfigured: Boolean,
  val lockedExerciseIds: Set<String>,
  val localPlanState: UiLoadState<WorkoutPlanProposalUi>,
  val geminiPlanState: GeminiPlanPanelState,
)

@Immutable
sealed interface GeminiPlanPanelState {
  data object Idle : GeminiPlanPanelState
  data object Loading : GeminiPlanPanelState
  data class Success(val proposal: WorkoutPlanProposalUi) : GeminiPlanPanelState
  data class Error(
    val message: String,
    val isAuthError: Boolean,
    val isOfflineOrTimeout: Boolean,
    val isSchemaInvalid: Boolean,
    val error: AppError,
  ) : GeminiPlanPanelState
}

@Immutable
data class WorkoutPlanProposalUi(
  val source: PlanSource,
  val title: String,
  val estimatedDurationMinutes: Int,
  val targetedMuscles: List<MajorMuscleGroup>,
  val rationale: String,
  val exercises: List<PlannedExerciseRowUi>,
)

@Immutable
data class PlannedExerciseRowUi(
  val exerciseId: String,
  val canonicalName: String,
  val setsAndRepRangeLabel: String,
  val predictedTargetLabel: String?,
  val restLabel: String,
  val rationale: String?,
  val isLocked: Boolean,
  val isSupersetPartner: Boolean,
  val supersetGroupIndex: Int?,
)

sealed interface SingleWorkoutPlannerUiEvent {
  data object RetryInitialLoad : SingleWorkoutPlannerUiEvent
  data object DismissActionError : SingleWorkoutPlannerUiEvent
  data object DismissStatusMessage : SingleWorkoutPlannerUiEvent

  data class ToggleMuscleFilter(val muscle: MajorMuscleGroup) : SingleWorkoutPlannerUiEvent
  data class ToggleEquipmentFilter(val equipment: EquipmentType) : SingleWorkoutPlannerUiEvent
  data class DurationChanged(val minutes: Int) : SingleWorkoutPlannerUiEvent
  data class EffortSliderChanged(val value: Int) : SingleWorkoutPlannerUiEvent
  data class CatalogScopeChanged(val scope: CatalogScope) : SingleWorkoutPlannerUiEvent
  data class RefinementPromptChanged(val prompt: String) : SingleWorkoutPlannerUiEvent
  data class DisplayModeChanged(val mode: PlannerDisplayMode) : SingleWorkoutPlannerUiEvent

  data object GenerateBothPlans : SingleWorkoutPlannerUiEvent
  data object GenerateGeminiPlan : SingleWorkoutPlannerUiEvent
  data object CancelGeminiGeneration : SingleWorkoutPlannerUiEvent
  data object RetryGeminiGeneration : SingleWorkoutPlannerUiEvent

  data class ToggleLockExercise(val exerciseId: String) : SingleWorkoutPlannerUiEvent
  data class RerollUnlocked(val source: PlanSource) : SingleWorkoutPlannerUiEvent

  data class StartWorkoutNow(val source: PlanSource) : SingleWorkoutPlannerUiEvent
  data class RequestSaveAsTemplate(val source: PlanSource) : SingleWorkoutPlannerUiEvent
  data class SaveTemplateNameChanged(val name: String) : SingleWorkoutPlannerUiEvent
  data object ConfirmSaveAsTemplate : SingleWorkoutPlannerUiEvent
  data object DismissSaveAsTemplate : SingleWorkoutPlannerUiEvent

  data object ConfigureGeminiClicked : SingleWorkoutPlannerUiEvent
  data object BackClicked : SingleWorkoutPlannerUiEvent
}

sealed interface SingleWorkoutPlannerUiEffect {
  data class Navigate(val route: NavRoute) : SingleWorkoutPlannerUiEffect
  data class TemplateSaved(val templateId: String) : SingleWorkoutPlannerUiEffect
  data object NavigateBack : SingleWorkoutPlannerUiEffect
}
