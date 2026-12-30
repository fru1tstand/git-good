package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SelectedMuscleSlotResult
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.UiLoadState

enum class TemplateBalanceTab {
  WORKOUT,
  ROTATION,
}

@Immutable
data class TemplateBuilderUiState(
  val templateId: String? = null,
  val isEditMode: Boolean = false,
  val loadState: UiLoadState<TemplateBuilderContent> = UiLoadState.Loading,
  val isSettingsDrawerOpen: Boolean = false,
  val focusNameOnDrawerOpen: Boolean = false,
  val activeBalanceTab: TemplateBalanceTab = TemplateBalanceTab.WORKOUT,
  val editingItemLocalId: String? = null,
  val showDiscardConfirmation: Boolean = false,
  val isSubmitting: Boolean = false,
  val actionError: String? = null,
)

@Immutable
data class TemplateBuilderContent(
  val name: String,
  val nameError: String?,
  val items: List<TemplateBuilderItemUi>,
  val targetedMuscles: List<MajorMuscleGroup>,
  val estimatedDurationMinutes: Int,
  val estimatedTotalRestSeconds: Int = 0,
  val estimatedTimeLabel: String = "0m",
  val totalRestTimeLabel: String = "00:00",
  val workoutBalancePreview: BalancePreviewUi = BalancePreviewUi(),
  val rotationBalancePreview: BalancePreviewUi? = null,
  val rotationContextName: String? = null,
  val hasRotationContext: Boolean = false,
  val hasUnsavedChanges: Boolean,
  val validationErrorSummary: String?,
  val isSaveEnabled: Boolean,
)

@Immutable
data class TemplateBuilderItemUi(
  val localId: String,
  val persistedId: String?,
  val itemType: TemplateItemType,
  val exerciseId: String?,
  val slotFamilyId: String? = null,
  val title: String,
  val subtitle: String,
  val reactiveDimension: ReactiveDimension = ReactiveDimension.REPS,
  val isSteadyStateCardio: Boolean = false,
  val targetZone: CardioZone? = null,
  val stationLabel: String = "None",
  val isStationOverridden: Boolean = false,
  val setupNotesText: String = "",
  val inheritedSetupNotesHint: String? = null,
  val isSetupNotesOverridden: Boolean = false,
  val isHiddenExercise: Boolean,
  val slotMajorMuscle: MajorMuscleGroup?,
  val slotSubRegion: MuscleSubRegion?,
  val slotMovementVerb: MovementVerb?,
  val customSectionTitle: String,
  val targetSetCount: Int,
  val setCountError: String?,
  val reactiveGoalMinText: String,
  val reactiveGoalMaxText: String,
  val reactiveRangeError: String?,
  val warmupSetCount: Int,
  val plannedSetRows: List<PlannedSetRowPreviewUi>,
  val restSecondsOverride: Int?,
  val effectiveRestSeconds: Int,
  val supersetGroupId: String?,
  val canPairWithNext: Boolean,
  val isGroupedInSuperset: Boolean,
)

@Immutable
data class PlannedSetRowPreviewUi(
  val rowIndex: Int,
  val label: String,
  val isWarmup: Boolean,
  val goalLabel: String,
)

sealed interface TemplateBuilderUiEvent {
  data object RetryLoad : TemplateBuilderUiEvent
  data object DismissActionError : TemplateBuilderUiEvent
  data class NameChanged(val name: String) : TemplateBuilderUiEvent
  data object OpenSettingsDrawer : TemplateBuilderUiEvent
  data object OpenSettingsDrawerFocusName : TemplateBuilderUiEvent
  data object CloseSettingsDrawer : TemplateBuilderUiEvent
  data class SelectBalanceTab(val tab: TemplateBalanceTab) : TemplateBuilderUiEvent
  data class OpenItemConfigSheet(val localId: String) : TemplateBuilderUiEvent
  data object CloseItemConfigSheet : TemplateBuilderUiEvent
  data object AddExerciseOrSlotClicked : TemplateBuilderUiEvent
  data class QuickAddMuscleSlot(val muscle: MajorMuscleGroup) : TemplateBuilderUiEvent
  data class ReplaceMuscleSlotClicked(val localId: String) : TemplateBuilderUiEvent
  data class ExercisePicked(val exerciseId: String) : TemplateBuilderUiEvent
  data class MuscleSlotPicked(val slot: SelectedMuscleSlotResult) : TemplateBuilderUiEvent
  data class FamilySlotPicked(val familyId: String) : TemplateBuilderUiEvent
  data class ItemCustomTitleChanged(
    val localId: String,
    val title: String,
  ) : TemplateBuilderUiEvent

  data class ItemSetCountChanged(
    val localId: String,
    val delta: Int,
  ) : TemplateBuilderUiEvent

  data class ItemSetCountSet(
    val localId: String,
    val count: Int,
  ) : TemplateBuilderUiEvent

  data class ItemAddSetClicked(val localId: String) : TemplateBuilderUiEvent

  data class ItemSetRowDeleted(
    val localId: String,
    val rowIndex: Int,
  ) : TemplateBuilderUiEvent

  data class ItemWarmupCountChanged(
    val localId: String,
    val delta: Int,
  ) : TemplateBuilderUiEvent

  data class ItemWarmupCountSet(
    val localId: String,
    val count: Int,
  ) : TemplateBuilderUiEvent

  data class ItemReactiveMinChanged(
    val localId: String,
    val text: String,
  ) : TemplateBuilderUiEvent

  data class ItemReactiveMaxChanged(
    val localId: String,
    val text: String,
  ) : TemplateBuilderUiEvent

  data class ItemTargetZoneChanged(
    val localId: String,
    val zone: CardioZone?,
  ) : TemplateBuilderUiEvent

  data class ItemPickStationClicked(val localId: String) : TemplateBuilderUiEvent
  data class ItemClearStationOverride(val localId: String) : TemplateBuilderUiEvent
  data class ItemStationSnapshotPicked(
    val localId: String,
    val snapshotJson: String,
  ) : TemplateBuilderUiEvent

  data class ItemSetupNotesChanged(
    val localId: String,
    val text: String,
  ) : TemplateBuilderUiEvent

  data class ItemRestOverrideSet(
    val localId: String,
    val seconds: Int,
  ) : TemplateBuilderUiEvent

  data class ItemRestOverrideCleared(val localId: String) : TemplateBuilderUiEvent
  data class ItemToggleSupersetWithNext(val localId: String) : TemplateBuilderUiEvent
  data class ItemUngroupSuperset(val localId: String) : TemplateBuilderUiEvent
  data class ItemMoveUp(val localId: String) : TemplateBuilderUiEvent
  data class ItemMoveDown(val localId: String) : TemplateBuilderUiEvent
  data class ItemsReordered(val orderedLocalIds: List<String>) : TemplateBuilderUiEvent
  data class ItemRemoved(val localId: String) : TemplateBuilderUiEvent
  data class ClearExerciseToSlot(val localId: String) : TemplateBuilderUiEvent
  data class MuscleSlotMuscleChanged(
    val localId: String,
    val muscle: MajorMuscleGroup,
  ) : TemplateBuilderUiEvent

  data object SaveClicked : TemplateBuilderUiEvent
  data object BackClicked : TemplateBuilderUiEvent
  data object ConfirmDiscard : TemplateBuilderUiEvent
  data object DismissDiscard : TemplateBuilderUiEvent
}

sealed interface TemplateBuilderUiEffect {
  data class Navigate(val route: NavRoute) : TemplateBuilderUiEffect
  data class TemplateSaved(val templateId: String) : TemplateBuilderUiEffect
  data object NavigateBack : TemplateBuilderUiEffect
}
