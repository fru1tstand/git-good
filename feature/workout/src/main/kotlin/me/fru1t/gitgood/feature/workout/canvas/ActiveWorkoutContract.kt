package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.common.UndoToken
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftMuscleSlotItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.CanvasOrderEntry
import me.fru1t.gitgood.core.contracts.workout.SynergistPreFatigueWarning
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.workout.entry.SetEntryOverlayState
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent
import me.fru1t.gitgood.feature.workout.footer.FooterUiEvent
import me.fru1t.gitgood.feature.workout.footer.FooterUiState

/** Completed set entry in the chronological Unified Completed Block on View 5. */
@Immutable
data class CompletedCanvasSetRow(
  val sectionId: String,
  val set: ActiveDraftSetItem,
  val exercise: ActiveDraftExerciseItem,
  val isAutoSuperset: Boolean,
  val supersetSlotIndex: Int,
)

/** Unified top-level canvas item ordering concrete planned sections and unresolved muscle slots. */
@Immutable
sealed interface CanvasListItem {
  val sortOrder: Int
  val canvasKey: String
  val entry: CanvasOrderEntry

  @Immutable
  data class SectionItem(val section: ActiveDraftSectionItem) : CanvasListItem {
    override val sortOrder: Int get() = section.sortOrder
    override val canvasKey: String get() = "sec_${section.sectionId}"
    override val entry: CanvasOrderEntry get() = CanvasOrderEntry.Section(section.sectionId)
  }

  @Immutable
  data class SlotItem(val slot: ActiveDraftMuscleSlotItem) : CanvasListItem {
    override val sortOrder: Int get() = slot.sortOrder
    override val canvasKey: String get() = "mslot_${slot.slotId}"
    override val entry: CanvasOrderEntry get() = CanvasOrderEntry.MuscleSlot(slot.slotId)
  }
}

/** Inline sub-drawer prompt offering to propagate an edited planned target to remaining matching sets. */
@Immutable
data class TargetPropagationPromptUi(
  val sourceSetId: String,
  val remainingCount: Int,
  val summaryLabel: String,
)

/** One-shot downward pop wave triggered after `Apply to remaining sets` updates target rows. */
@Immutable
data class PropagationPopEvent(
  val token: Int,
  val orderedSetIds: List<String>,
  val anchorSetIds: Set<String> = emptySet(),
  val reactiveSetIds: Set<String> = emptySet(),
)

/** View-ready success content for View 5 (Active Workout Canvas). */
@Immutable
data class ActiveWorkoutSuccessContent(
  val draftId: String,
  val draftState: DraftState,
  val copiedFromTemplateName: String?,
  val effortSlider: Int = EffortLevelSpec.DEFAULT,
  val isEffortLocked: Boolean = false,
  val effortCascadeToken: Int = 0,
  val propagationPopEvent: PropagationPopEvent? = null,
  val setCountMode: DraftSetCountMode = DraftSetCountMode.FIXED_3,
  val hasManualPins: Boolean = false,
  val sections: List<ActiveDraftSectionItem>,
  val muscleSlots: List<ActiveDraftMuscleSlotItem> = emptyList(),
  val unifiedCompletedSets: List<CompletedCanvasSetRow> = emptyList(),
  val finishedExercisesForRir: List<ActiveDraftExerciseItem> = emptyList(),
  val synergistPreFatigueWarnings: List<SynergistPreFatigueWarning>,
  val missingBodyweightForRelativeExercise: Boolean,
  val nextUncompletedSetId: String?,
  val completedSetRowsCount: Int,
  val totalSetRowsCount: Int,
  val showDoneButton: Boolean,
  val targetPropagationPrompt: TargetPropagationPromptUi? = null,
)

/** Top-level immutable UI state for View 5 + hosted View 6 & View 7 overlays. */
@Immutable
data class ActiveWorkoutUiState(
  val loadState: UiLoadState<ActiveWorkoutSuccessContent> = UiLoadState.Loading,
  val isBlankSlateDraft: Boolean = false,
  val footerState: FooterUiState = FooterUiState(),
  val entryOverlay: SetEntryOverlayState = SetEntryOverlayState.None,
  val unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  val pendingUndoToken: UndoToken? = null,
  val statusMessage: String? = null,
)

/** All user actions and lifecycle signals handled by [ActiveWorkoutViewModel]. */
sealed interface ActiveWorkoutUiEvent {
  data object RetryObserve : ActiveWorkoutUiEvent
  data object SystemBackPressed : ActiveWorkoutUiEvent
  data class NotificationPermissionResult(val granted: Boolean) : ActiveWorkoutUiEvent

  // Set row interactions & mandatory overflow actions
  data class CompleteSetAsPlanned(val setId: String) : ActiveWorkoutUiEvent
  data class UncompleteSet(val setId: String) : ActiveWorkoutUiEvent
  data class OpenCustomAchievedEntry(val setId: String) : ActiveWorkoutUiEvent
  data class OpenInlineMetricEditor(
    val setId: String,
    val focusAnchor: Boolean = true,
  ) : ActiveWorkoutUiEvent
  data class OpenAttributesPopover(val setId: String) : ActiveWorkoutUiEvent
  data class ToggleUnilateralSplit(val setId: String) : ActiveWorkoutUiEvent
  data class DeleteSet(val setId: String) : ActiveWorkoutUiEvent
  data object UndoDeleteSet : ActiveWorkoutUiEvent
  data object DismissUndoDelete : ActiveWorkoutUiEvent
  data class SwapSetClicked(val setId: String) : ActiveWorkoutUiEvent
  data class ApplyLiveAdjustmentChip(val setId: String) : ActiveWorkoutUiEvent
  data class DismissLiveAdjustmentChip(val setId: String) : ActiveWorkoutUiEvent
  data object ApplyTargetPropagation : ActiveWorkoutUiEvent
  data object DismissTargetPropagation : ActiveWorkoutUiEvent

  // Section, RIR, and row/section reorder actions
  data class ExerciseHeaderClicked(val draftExerciseId: String) : ActiveWorkoutUiEvent
  data class OpenStationPickerClicked(val draftExerciseId: String) : ActiveWorkoutUiEvent
  data class SetExerciseRir(val draftExerciseId: String, val rir: RirFeedback?) : ActiveWorkoutUiEvent
  data class MoveSection(val sectionId: String, val delta: Int) : ActiveWorkoutUiEvent
  data class MoveCanvasSlot(val slotId: String, val delta: Int) : ActiveWorkoutUiEvent
  data class MoveSetRow(val sectionId: String, val setId: String, val delta: Int) : ActiveWorkoutUiEvent
  data class ReorderSections(val orderedSectionIds: List<String>) : ActiveWorkoutUiEvent
  data class CanvasItemsReordered(val orderedEntries: List<CanvasOrderEntry>) : ActiveWorkoutUiEvent
  data class ReorderRowsInSection(val sectionId: String, val orderedSetIds: List<String>) : ActiveWorkoutUiEvent

  // Draft effort, set count mode, pins & muscle slots
  data class EffortSliderCommitted(val value0to10: Int) : ActiveWorkoutUiEvent
  data class LockAndApplyEffortGoal(val value0to10: Int) : ActiveWorkoutUiEvent
  data object DismissEffortCard : ActiveWorkoutUiEvent
  data object UnlockEffortSlider : ActiveWorkoutUiEvent
  data object ToggleSetCountMode : ActiveWorkoutUiEvent
  data object ResetManualPins : ActiveWorkoutUiEvent
  data class AddMuscleSlot(val muscle: MajorMuscleGroup) : ActiveWorkoutUiEvent
  data class RemoveMuscleSlot(val slotId: String) : ActiveWorkoutUiEvent
  data class AutoFillMuscleSlot(val slotId: String) : ActiveWorkoutUiEvent
  data class PickExerciseForMuscleSlot(val slotId: String) : ActiveWorkoutUiEvent

  // Canvas chrome & escape actions
  data object AddExerciseClicked : ActiveWorkoutUiEvent
  data class OnExerciseSelected(val exerciseId: String) : ActiveWorkoutUiEvent
  data object LogBodyweightClicked : ActiveWorkoutUiEvent
  data object FinishWorkoutClicked : ActiveWorkoutUiEvent
  data object PauseAndGoBackClicked : ActiveWorkoutUiEvent
  data object ReturnToHubWhenMissing : ActiveWorkoutUiEvent
  data object JumpToCurrentSetClicked : ActiveWorkoutUiEvent
  data object DismissStatusMessage : ActiveWorkoutUiEvent

  // Delegated View 6 & View 7 sub-events
  data class Footer(val event: FooterUiEvent) : ActiveWorkoutUiEvent
  data class Entry(val event: SetEntryUiEvent) : ActiveWorkoutUiEvent
}

/** One-shot navigation, scrim, scroll, snackbar, and permission effects emitted by [ActiveWorkoutViewModel]. */
sealed interface ActiveWorkoutUiEffect {
  data class NavigateTo(val route: NavRoute) : ActiveWorkoutUiEffect
  data class OpenExerciseScrim(val draftExerciseId: String) : ActiveWorkoutUiEffect
  data class ShowUndoDeleteSnackbar(val setId: String, val message: String) : ActiveWorkoutUiEffect
  data class ScrollToSet(val setId: String) : ActiveWorkoutUiEffect
  data object RequestNotificationPermission : ActiveWorkoutUiEffect
}
