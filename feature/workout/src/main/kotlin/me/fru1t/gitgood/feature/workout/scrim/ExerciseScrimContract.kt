package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.common.UndoToken
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.workout.canvas.PropagationPopEvent
import me.fru1t.gitgood.feature.workout.canvas.TargetPropagationPromptUi
import me.fru1t.gitgood.feature.workout.entry.MetricEffortPreviewUi
import me.fru1t.gitgood.feature.workout.entry.MetricTargetField
import me.fru1t.gitgood.feature.workout.entry.SetEntryOverlayState
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent

/** Top-level UI state for View 8 (Unified Exercise Bottom Scrim). */
@Immutable
data class ExerciseScrimUiState(
  val loadState: UiLoadState<ExerciseScrimContent> = UiLoadState.Loading,
)

/** Render-ready state for an isolated exercise inside View 8. */
@Immutable
data class ExerciseScrimContent(
  val draftExerciseId: String,
  val exerciseId: String,
  val title: String,
  val customSectionTitle: String?,
  val draftRestSeconds: Int,
  val restLabel: String,
  val restInput: String = draftRestSeconds.toString(),
  val restInputDirty: Boolean = false,
  val stationLabel: String,
  val stationSnapshot: StationSnapshot,
  val needsStationDefaultPrompt: Boolean = false,
  val targetZone: CardioZone? = null,
  val setupNotesInput: String,
  val setupNotesDirty: Boolean = false,
  val isSavingNotes: Boolean = false,
  val setupNotesStatus: String? = null,
  val isCutShort: Boolean,
  val isBodyweightRelative: Boolean,
  val missingBodyweight: Boolean,
  val bwEffLabel: String?,
  val exerciseItem: ActiveDraftExerciseItem? = null,
  val unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  val isEffortLocked: Boolean = true,
  val todayDraftSets: List<ActiveDraftSetItem> = emptyList(),
  val todaySets: List<ScrimTodaySetUi> = emptyList(),
  val quickAddPills: List<ScrimQuickAddPillUi>,
  val showTier0Notice: Boolean,
  val manualAnchorInput: String = "",
  val manualReactiveInput: String = "",
  val anchorInputLabel: String = "Load (${stationSnapshot.inputUnit.name})",
  val reactiveInputLabel: String = "Reps / Target",
  val manualWarmupChecked: Boolean = false,
  val manualInputError: String? = null,
  val isAddSetEnabled: Boolean = false,
  val ghostPreview: ScrimGhostPreviewUi = ScrimGhostPreviewUi(),
  val availablePinnedTuples: List<ScrimPinnedTupleOption>,
  val selectedPinnedTupleKey: String,
  val projectionCurve: List<ScrimProjectionRowUi>,
  val todayScatterPoints: List<ScrimScatterPointUi>,
  val showAllProjectionPoints: Boolean = false,
  val multiDayHistory: List<ScrimHistoryDayUi>,
  val prTable: List<ScrimPrRowUi>,
  val est1RmTrend: List<ScrimTrendRowUi>,
  val volumeTrend: List<ScrimTrendRowUi>,
  val calibrationCard: ScrimCalibrationUi,
  val versionHistory: List<ScrimVersionUi>,
  val versionHistoryExpanded: Boolean = false,
  val activeSetOverlay: SetEntryOverlayState = SetEntryOverlayState.None,
  val targetPropagationPrompt: TargetPropagationPromptUi? = null,
  val propagationPopEvent: PropagationPopEvent? = null,
  val pendingUndoToken: UndoToken? = null,
  val bannerMessage: String? = null,
) {
  val firstIncompleteSetId: String?
    get() = todayDraftSets.firstOrNull { !it.isCompleted }?.setId
      ?: todaySets.firstOrNull { !it.isCompleted }?.setId
}

@Immutable
data class ScrimTodaySetUi(
  val setId: String,
  val displayNumber: Int,
  val isCompleted: Boolean,
  val anchorLabel: String,
  val reactiveLabel: String,
  val anchorValueText: String = "—",
  val anchorUnitText: String = "",
  val reactiveValueText: String = "—",
  val reactiveUnitText: String = "",
  val achievedBoxLabel: String = "—",
  val isAnchorPinned: Boolean = false,
  val isReactivePinned: Boolean = false,
  val isPrFlagged: Boolean = false,
  val wasSwapped: Boolean = false,
  val isTooLightReactive: Boolean = false,
  val effectiveLoadLabel: String,
  val rawAnchorValue: Double?,
  val rawReactiveValue: Int?,
  val isUnilateralSplit: Boolean,
  val leftReactive: Int?,
  val rightReactive: Int?,
  val tagsLabel: String,
  val attributes: SetAttributes = SetAttributes(),
  val liveAdjustmentLabel: String?,
  val liveAdjustmentReason: String?,
)

@Immutable
data class ScrimQuickAddPillUi(
  val type: QuickAddPillType,
  val label: String,
  val previewSummary: String,
  val enabled: Boolean,
  val visible: Boolean,
  val anchorValue: String = "—",
  val anchorUnit: String = "",
  val reactiveValue: String = "—",
  val reactiveUnit: String = "",
  val isWarmup: Boolean = false,
  val countPrefix: String? = null,
)

@Immutable
data class ScrimGhostPreviewUi(
  val suggestedTargetLabel: String = "—",
  val overloadDeltaLabel: String = "—",
  val isReactiveInfinity: Boolean = false,
  val fatigueLabel: String = "1.00x",
  val tierLabel: String = "Tier 0",
  val isComputing: Boolean = false,
)

@Immutable
data class ScrimPinnedTupleOption(
  val key: String,
  val label: String,
)

@Immutable
data class ScrimProjectionRowUi(
  val reactive: Int,
  val projectedAnchorLabel: String,
  val projectedAnchorValue: Double = 0.0,
)

@Immutable
data class ScrimScatterPointUi(
  val setNumber: Int,
  val reactive: Int,
  val anchorLabel: String,
  val isCompleted: Boolean,
  val rawAnchorValue: Double = 0.0,
)

@Immutable
data class ScrimHistoryDayUi(
  val commitId: String,
  val dateLabel: String,
  val sets: List<ScrimHistorySetUi>,
)

@Immutable
data class ScrimHistorySetUi(
  val indexInDay: Int,
  val summaryLabel: String,
  val effectiveLoadLabel: String,
  val tagsLabel: String,
)

@Immutable
data class ScrimPrRowUi(
  val label: String,
  val bestAnchorLabel: String,
  val effectiveLoadLabel: String,
  val achievedDateLabel: String,
)

@Immutable
data class ScrimTrendRowUi(
  val dateLabel: String,
  val valueLabel: String,
)

@Immutable
data class ScrimCalibrationUi(
  val primarySemLabel: String,
  val muscleScalesSummary: String,
  val decayKeLabel: String,
  val msiSummary: String,
  val tierLabel: String,
  val sessionCount: Int,
  val clampBandLabel: String,
)

@Immutable
data class ScrimVersionUi(
  val versionId: String,
  val versionNum: Int,
  val systemicCostFactor: Double,
  val muscleSummary: String,
  val createdAtUtc: Long,
)

/** Internal target descriptor for View 7 overlay modals hosted inside View 8. */
internal sealed interface ScrimOverlayTarget {
  data class MetricEditor(
    val setId: String,
    val isCustomAchievedCompletion: Boolean,
    val initialField: MetricTargetField,
    val effortPreview: MetricEffortPreviewUi? = null,
  ) : ScrimOverlayTarget

  data class AttributesPopover(val setId: String) : ScrimOverlayTarget
}

/** All user & lifecycle events handled by [ExerciseScrimViewModel]. */
sealed interface ExerciseScrimUiEvent {
  data class LoadExercise(val draftExerciseId: String) : ExerciseScrimUiEvent
  data object RetryLoad : ExerciseScrimUiEvent
  data object DismissScrimClicked : ExerciseScrimUiEvent
  data object ReplaceExerciseClicked : ExerciseScrimUiEvent

  // Header controls
  data class RestInputChanged(val text: String) : ExerciseScrimUiEvent
  data object CommitRestInput : ExerciseScrimUiEvent
  data class StepRestSeconds(val deltaSec: Int) : ExerciseScrimUiEvent
  data class ConfirmDraftRestOverride(val restSeconds: Int) : ExerciseScrimUiEvent
  data object OpenStationSheet : ExerciseScrimUiEvent
  data object OpenStationPickerClicked : ExerciseScrimUiEvent
  data class SetupNotesChanged(val text: String) : ExerciseScrimUiEvent
  data object SaveSetupNotes : ExerciseScrimUiEvent
  data object ToggleCutShort : ExerciseScrimUiEvent
  data object OpenEditExercise : ExerciseScrimUiEvent
  data object OpenQuickBodyweight : ExerciseScrimUiEvent

  // Set builder: today's sets
  data class ToggleSetComplete(val setId: String) : ExerciseScrimUiEvent
  data class CompleteSetAsPlanned(val setId: String) : ExerciseScrimUiEvent
  data class UncompleteSet(val setId: String) : ExerciseScrimUiEvent
  data class OpenMetricEditor(val setId: String, val focusAnchor: Boolean, val isCustomAchievedCompletion: Boolean) : ExerciseScrimUiEvent
  data class OpenAttributesPopover(val setId: String) : ExerciseScrimUiEvent
  data class ToggleUnilateralSplit(val setId: String) : ExerciseScrimUiEvent
  data class SetEntry(val event: SetEntryUiEvent) : ExerciseScrimUiEvent
  data class ToggleSetAttribute(val setId: String, val attribute: SetAttribute) : ExerciseScrimUiEvent
  data class DeleteSet(val setId: String) : ExerciseScrimUiEvent
  data object UndoDeleteSet : ExerciseScrimUiEvent
  data object ApplyTargetPropagation : ExerciseScrimUiEvent
  data object DismissTargetPropagation : ExerciseScrimUiEvent
  data class ApplyLiveAdjustment(val setId: String) : ExerciseScrimUiEvent
  data class DismissLiveAdjustment(val setId: String) : ExerciseScrimUiEvent

  // Quick-add & manual set builder
  data class QuickAddClicked(val pillType: QuickAddPillType) : ExerciseScrimUiEvent
  data class ManualAnchorChanged(val text: String) : ExerciseScrimUiEvent
  data class ManualReactiveChanged(val text: String) : ExerciseScrimUiEvent
  data class ManualWarmupToggled(val warmup: Boolean) : ExerciseScrimUiEvent
  data object AddManualSetClicked : ExerciseScrimUiEvent

  // Lower context
  data class PinnedTupleSelected(val pinnedTupleKey: String) : ExerciseScrimUiEvent
  data object ToggleProjectionExpanded : ExerciseScrimUiEvent
  data class CopyHistorySet(val commitId: String, val indexInDay: Int) : ExerciseScrimUiEvent
  data class CopyHistoryDay(val commitId: String) : ExerciseScrimUiEvent
  data object ToggleVersionHistory : ExerciseScrimUiEvent
  data object ClearBanner : ExerciseScrimUiEvent
}

/** One-shot navigation & feedback effects emitted by [ExerciseScrimViewModel]. */
sealed interface ExerciseScrimUiEffect {
  data object Dismissed : ExerciseScrimUiEffect
  data class OpenStationPresetSheet(val mode: StationSheetMode, val draftExerciseId: String) : ExerciseScrimUiEffect
  data class OpenExerciseEditor(val exerciseId: String, val isMidWorkout: Boolean) : ExerciseScrimUiEffect
  data class OpenBodyweightModal(val callerContext: BodyweightCallerContext = BodyweightCallerContext.ACTIVE_WORKOUT) : ExerciseScrimUiEffect
  data class OpenSmartSwap(val draftSetId: String, val defaultSameFamilyOnly: Boolean = true) : ExerciseScrimUiEffect
  data class ShowToast(val message: String) : ExerciseScrimUiEffect
}
