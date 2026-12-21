package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.common.UndoToken
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.ui.UiLoadState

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
  val showRestPicker: Boolean = false,
  val stationLabel: String,
  val stationSnapshot: StationSnapshot,
  val setupNotesInput: String,
  val isSavingNotes: Boolean = false,
  val setupNotesStatus: String? = null,
  val isCutShort: Boolean,
  val isBodyweightRelative: Boolean,
  val missingBodyweight: Boolean,
  val bwEffLabel: String?,
  val todaySets: List<ScrimTodaySetUi>,
  val quickAddPills: List<ScrimQuickAddPillUi>,
  val showTier0Notice: Boolean,
  val manualAnchorInput: String = "",
  val manualReactiveInput: String = "",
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
  val editingSetMetrics: ScrimSetEditDialogState? = null,
  val editingSetNote: ScrimSetNoteDialogState? = null,
  val editingSetSplit: ScrimSetSplitDialogState? = null,
  val pendingUndoToken: UndoToken? = null,
  val bannerMessage: String? = null,
)

@Immutable
data class ScrimTodaySetUi(
  val setId: String,
  val displayNumber: Int,
  val isCompleted: Boolean,
  val anchorLabel: String,
  val reactiveLabel: String,
  val effectiveLoadLabel: String,
  val rawAnchorValue: Double?,
  val rawReactiveValue: Int?,
  val isUnilateralSplit: Boolean,
  val leftReactive: Int?,
  val rightReactive: Int?,
  val tagsLabel: String,
  val isWarmup: Boolean,
  val isDropSet: Boolean,
  val isFailure: Boolean,
  val isFinisher: Boolean,
  val isRestPause: Boolean,
  val note: String?,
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
  val note: String?,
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

@Immutable
data class ScrimSetEditDialogState(
  val setId: String,
  val anchorInput: String,
  val reactiveInput: String,
  val markCompleted: Boolean,
  val error: String? = null,
)

@Immutable
data class ScrimSetNoteDialogState(
  val setId: String,
  val noteInput: String,
)

@Immutable
data class ScrimSetSplitDialogState(
  val setId: String,
  val enabled: Boolean,
  val leftInput: String,
  val rightInput: String,
  val error: String? = null,
)

/** All user & lifecycle events handled by [ExerciseScrimViewModel]. */
sealed interface ExerciseScrimUiEvent {
  data class LoadExercise(val draftExerciseId: String) : ExerciseScrimUiEvent
  data object RetryLoad : ExerciseScrimUiEvent
  data object DismissScrimClicked : ExerciseScrimUiEvent

  // Header controls
  data object OpenRestPicker : ExerciseScrimUiEvent
  data object DismissRestPicker : ExerciseScrimUiEvent
  data class ConfirmDraftRestOverride(val restSeconds: Int) : ExerciseScrimUiEvent
  data object OpenStationSheet : ExerciseScrimUiEvent
  data class SetupNotesChanged(val text: String) : ExerciseScrimUiEvent
  data object SaveSetupNotes : ExerciseScrimUiEvent
  data object ToggleCutShort : ExerciseScrimUiEvent
  data object OpenEditExercise : ExerciseScrimUiEvent
  data object OpenQuickBodyweight : ExerciseScrimUiEvent

  // Set builder: today's sets
  data class ToggleSetComplete(val setId: String) : ExerciseScrimUiEvent
  data class OpenEditSetMetrics(val setId: String) : ExerciseScrimUiEvent
  data class EditSetDialogAnchorChanged(val text: String) : ExerciseScrimUiEvent
  data class EditSetDialogReactiveChanged(val text: String) : ExerciseScrimUiEvent
  data object ConfirmEditSetMetrics : ExerciseScrimUiEvent
  data object DismissEditSetMetrics : ExerciseScrimUiEvent
  data class ToggleSetAttribute(val setId: String, val attribute: SetAttribute) : ExerciseScrimUiEvent
  data class OpenSetNoteDialog(val setId: String) : ExerciseScrimUiEvent
  data class SetNoteDialogChanged(val text: String) : ExerciseScrimUiEvent
  data object ConfirmSetNote : ExerciseScrimUiEvent
  data object DismissSetNoteDialog : ExerciseScrimUiEvent
  data class OpenSetSplitDialog(val setId: String) : ExerciseScrimUiEvent
  data class SetSplitDialogEnabledChanged(val enabled: Boolean) : ExerciseScrimUiEvent
  data class SetSplitDialogLeftChanged(val text: String) : ExerciseScrimUiEvent
  data class SetSplitDialogRightChanged(val text: String) : ExerciseScrimUiEvent
  data object ConfirmSetSplit : ExerciseScrimUiEvent
  data object DismissSetSplitDialog : ExerciseScrimUiEvent
  data class DeleteSet(val setId: String) : ExerciseScrimUiEvent
  data object UndoDeleteSet : ExerciseScrimUiEvent
  data class ApplyLiveAdjustment(val setId: String) : ExerciseScrimUiEvent
  data class DismissLiveAdjustment(val setId: String) : ExerciseScrimUiEvent
  data class OpenSmartSwap(val setId: String) : ExerciseScrimUiEvent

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
  data class OpenStationPresetSheet(
    val mode: StationSheetMode,
    val draftExerciseId: String,
  ) : ExerciseScrimUiEffect

  data class OpenExerciseEditor(
    val exerciseId: String,
    val isMidWorkout: Boolean,
  ) : ExerciseScrimUiEffect

  data class OpenBodyweightModal(
    val callerContext: BodyweightCallerContext = BodyweightCallerContext.ACTIVE_WORKOUT,
  ) : ExerciseScrimUiEffect

  data class OpenSmartSwap(val draftSetId: String) : ExerciseScrimUiEffect
  data class ShowToast(val message: String) : ExerciseScrimUiEffect
}
