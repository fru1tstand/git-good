package me.fru1t.gitgood.feature.datalab.deepdive

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.ui.UiLoadState

/** Top-level tab selection inside `View 19`. */
enum class DeepDiveTab {
  MUSCLE_OVERVIEW,
  PER_EXERCISE,
}

/** Toggleable series lines on the Muscle Deep-Dive Hero Combination Chart. */
enum class HeroMetricToggle(val label: String) {
  MSI("MSI"),
  CAPACITY("Weekly Capacity"),
  VOLUME("Volume"),
  EFFORT("Effort"),
}

@Immutable
data class HeroSeriesPointUi(
  val dateLabel: String,
  val valueLabel: String,
)

@Immutable
data class HeroSeriesSectionUi(
  val timeframe: ChartTimeframe,
  val isNormalized: Boolean,
  val activeMetrics: Set<HeroMetricToggle>,
  val overlayBodyweight: Boolean,
  val hasBodyweightRecords: Boolean,
  val msiPoints: List<HeroSeriesPointUi>,
  val capacityPoints: List<HeroSeriesPointUi>,
  val volumePoints: List<HeroSeriesPointUi>,
  val effortPoints: List<HeroSeriesPointUi>,
  val bodyweightPoints: List<HeroSeriesPointUi>,
)

@Immutable
data class DecayPointUi(
  val reactive: Int,
  val projectedLabel: String,
)

@Immutable
data class DecayScatterUi(
  val reactive: Int,
  val anchorLabel: String,
  val dateLabel: String,
  val excludedFromCurveFit: Boolean,
)

@Immutable
data class DecayCurveSectionUi(
  val referenceExerciseName: String?,
  val a1eLabel: String?,
  val keLabel: String?,
  val curvePoints: List<DecayPointUi>,
  val scatterPoints: List<DecayScatterUi>,
)

@Immutable
data class SubRegionRowUi(
  val subRegion: MuscleSubRegion,
  val label: String,
  val targetPct: Double,
  val actualPct: Double,
  val deltaLabel: String,
  val isBonusOnly: Boolean = false,
)

@Immutable
data class SubRegionTargetInputUi(
  val subRegion: MuscleSubRegion,
  val label: String,
  val pctText: String,
  val fieldError: String? = null,
)

@Immutable
data class SubRegionEditorUi(
  val inputs: List<SubRegionTargetInputUi>,
  val totalPct: Double,
  val sumError: String? = null,
  val canSave: Boolean = true,
)

@Immutable
data class SubRegionSectionUi(
  val window: SubRegionWindow,
  val l1ErrorLabel: String,
  val recentBalanceBonusEarned: Boolean,
  val rows: List<SubRegionRowUi>,
  val editor: SubRegionEditorUi? = null,
)

@Immutable
data class ContenderUi(
  val exerciseId: String,
  val canonicalName: String,
  val unitClass: AnchorUnitClass,
  val qualifyingSessionCount: Int,
  val totalWorkingSets: Int,
  val isCurrentReference: Boolean,
  val isManualOverride: Boolean,
  val hysteresisLabel: String,
)

@Immutable
data class RotationSliceUi(
  val exerciseId: String,
  val canonicalName: String,
  val sharePctLabel: String,
  val shareFraction: Float,
)

@Immutable
data class LrAsymmetryUi(
  val totalSplitSets: Int,
  val summaryLabel: String,
  val deltaLabel: String,
)

@Immutable
data class TopExerciseRowUi(
  val exerciseId: String,
  val canonicalName: String,
  val roleLabel: String,
  val sessionCount: Int,
  val latestA1eLabel: String?,
)

@Immutable
data class CalibrationRowUi(
  val exerciseId: String,
  val canonicalName: String,
  val pinnedTupleLabel: String,
  val semLabel: String,
  val keLabel: String,
  val sessionCount: Int,
  val clampLabel: String,
  val confidenceLabel: String,
)

@Immutable
data class CalibrationInspectorUi(
  val muscleId: MajorMuscleGroup,
  val unitClass: AnchorUnitClass,
  val msiLabel: String?,
  val currentReferenceExerciseId: String?,
  val currentReferenceExerciseName: String?,
  val isManualOverride: Boolean,
  val exerciseParams: List<CalibrationRowUi>,
)

@Immutable
data class ExerciseSearchOptionUi(
  val exerciseId: String,
  val canonicalName: String,
  val roleLabel: String,
)

@Immutable
data class PerExercisePrRowUi(
  val repLabel: String,
  val bestAnchorLabel: String,
  val effectiveLoadLabel: String,
  val dateLabel: String,
)

@Immutable
data class PerExerciseHistoryDayUi(
  val commitId: String,
  val dateLabel: String,
  val setsSummary: String,
)

@Immutable
data class PerExerciseVersionUi(
  val versionNum: Int,
  val systemicCostLabel: String,
  val ratiosSummary: String,
)

@Immutable
data class PerExerciseDetailUi(
  val exerciseId: String,
  val canonicalName: String,
  val metadataLabel: String,
  val latestA1eLabel: String?,
  val availablePinnedTuples: List<String>,
  val selectedPinnedTupleKey: String,
  val prTable: List<PerExercisePrRowUi>,
  val est1RmTrend: List<HeroSeriesPointUi>,
  val volumeTrend: List<HeroSeriesPointUi>,
  val commitHistory: List<PerExerciseHistoryDayUi>,
  val versionHistory: List<PerExerciseVersionUi>,
  val calibrationRow: CalibrationRowUi?,
)

@Immutable
data class MuscleDeepDiveContentUi(
  val selectedMuscle: MajorMuscleGroup,
  val activeTab: DeepDiveTab,
  val capacityLabel: String,
  val acuteLabel: String,
  val freshnessLabel: String,
  val neglectLabel: String,
  val neglectState: NeglectState,
  val isColdStart: Boolean,
  val coldStartSessionsCount: Int,
  val populationFloorLabel: String?,
  val activeInjuryNote: String?,
  val heroSeries: HeroSeriesSectionUi,
  val decayCurve: DecayCurveSectionUi,
  val subRegion: SubRegionSectionUi,
  val top3Contenders: List<ContenderUi>,
  val rotationMix: List<RotationSliceUi>,
  val lrAsymmetry: LrAsymmetryUi?,
  val densityPoints: List<HeroSeriesPointUi>,
  val topExercises: List<TopExerciseRowUi>,
  val calibrationInspector: CalibrationInspectorUi,
  val searchQuery: String,
  val filteredExercises: List<ExerciseSearchOptionUi>,
  val selectedExerciseId: String?,
  val perExerciseDetail: PerExerciseDetailUi?,
  val isCalibrationInspectorOpen: Boolean,
  val isSubmitting: Boolean,
)

@Immutable
data class MuscleDeepDiveUiState(
  val loadState: UiLoadState<MuscleDeepDiveContentUi> = UiLoadState.Loading,
  val actionErrorMessage: String? = null,
)

sealed interface MuscleDeepDiveUiEvent {
  data object BackClicked : MuscleDeepDiveUiEvent
  data object RetryObserve : MuscleDeepDiveUiEvent
  data object DismissActionError : MuscleDeepDiveUiEvent
  data class SelectMuscle(val muscleId: MajorMuscleGroup) : MuscleDeepDiveUiEvent
  data class SelectTab(val tab: DeepDiveTab) : MuscleDeepDiveUiEvent

  data class ToggleHeroMetric(val metric: HeroMetricToggle) : MuscleDeepDiveUiEvent
  data object ToggleNormalized : MuscleDeepDiveUiEvent
  data class SelectTimeframe(val timeframe: ChartTimeframe) : MuscleDeepDiveUiEvent
  data object ToggleOverlayBodyweight : MuscleDeepDiveUiEvent
  data class BodyweightSavedResult(val saved: Boolean) : MuscleDeepDiveUiEvent

  data class SelectSubRegionWindow(val window: SubRegionWindow) : MuscleDeepDiveUiEvent
  data object OpenSubRegionEditor : MuscleDeepDiveUiEvent
  data object CloseSubRegionEditor : MuscleDeepDiveUiEvent
  data class UpdateSubRegionPct(val subRegion: MuscleSubRegion, val pctText: String) : MuscleDeepDiveUiEvent
  data object SaveSubRegionTargets : MuscleDeepDiveUiEvent
  data object ResetSubRegionTargetsToDefaults : MuscleDeepDiveUiEvent

  data class SetManualReferenceOverride(val exerciseId: String) : MuscleDeepDiveUiEvent
  data object ClearManualReferenceOverride : MuscleDeepDiveUiEvent
  data class OpenCalibrationInspector(val open: Boolean) : MuscleDeepDiveUiEvent

  data class ExerciseSearchQueryChanged(val query: String) : MuscleDeepDiveUiEvent
  data class SelectExercise(val exerciseId: String, val switchToTab: Boolean = true) : MuscleDeepDiveUiEvent
  data class SelectPinnedTuple(val tupleKey: String) : MuscleDeepDiveUiEvent
}

sealed interface MuscleDeepDiveUiEffect {
  data class Navigate(val route: NavRoute) : MuscleDeepDiveUiEffect
  data object NavigateBack : MuscleDeepDiveUiEffect
}
