package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem

/** Metric field focus hint passed when opening View 7 Metric Editor. */
enum class MetricTargetField {
  ANCHOR,
  REACTIVE,
  LEFT_REACTIVE,
  RIGHT_REACTIVE,
}

/** Live effort-recomputed preview values delivered to [SetEntryOverlayState.MetricEditor]. */
@Immutable
data class MetricEffortPreviewUi(
  val requestId: Int,
  val anchor: Double? = null,
  val reactive: Int? = null,
  val leftReactive: Int? = null,
  val rightReactive: Int? = null,
)

/** Descriptor for an attribute toggle row inside View 7 Attributes Popover. */
@Immutable
data class AttributeOption(
  val attribute: SetAttribute,
  val code: String,
  val title: String,
  val effectSummary: String,
  val checked: Boolean,
)

/** Active View 7 overlay hosted over the Active Workout Canvas. */
@Immutable
sealed interface SetEntryOverlayState {
  data object None : SetEntryOverlayState

  data class MetricEditor(
    val setId: String,
    val exerciseId: String = "",
    val exerciseName: String,
    val setNumber: Int = 1,
    val isCustomAchievedCompletion: Boolean,
    val isCompleted: Boolean,
    val attributes: SetAttributes = SetAttributes(),
    val isWarmup: Boolean = attributes.warmup,
    val isDropSet: Boolean = attributes.dropSet,
    val isBodyweightRelative: Boolean,
    val bodyweightFraction: Double = if (isBodyweightRelative) 1.0 else 0.0,
    val bwEffKg: Double? = null,
    val stationSnapshot: StationSnapshot = StationSnapshot(),
    val unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    val loadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
    val supportsLrSplit: Boolean = loadMode.supportsLrSplit,
    val allowNegativeAnchor: Boolean,
    val anchorDimension: AnchorDimension,
    val anchorUnitLabel: String,
    val incrementStep: Double,
    val largeIncrementStep: Double? = null,
    val defaultSpeedUnit: SpeedDisplayUnit = SpeedDisplayUnit.MIN_PER_MILE,
    val reactiveDimension: ReactiveDimension,
    val reactiveUnitLabel: String,
    val isSteadyStateCardio: Boolean = false,
    val showTargetZoneSelector: Boolean = false,
    val targetZone: CardioZone? = null,
    val isUnilateralSplit: Boolean,
    val plannedAnchor: Double? = null,
    val plannedReactive: Int? = null,
    val plannedReactiveLeft: Int? = null,
    val plannedReactiveRight: Int? = null,
    val initialField: MetricTargetField,
    val initialAnchorText: String,
    val initialReactiveText: String,
    val initialReactiveLeftText: String,
    val initialReactiveRightText: String,
    val targetReactiveMin: Int? = null,
    val targetReactiveMax: Int? = null,
    val initialReactiveMinText: String = "",
    val initialReactiveMaxText: String = "",
    val pinnedDimensions: List<MetricDimension> = emptyList(),
    val initialPinnedValues: Map<MetricDimension, String> = emptyMap(),
    val isAnchorPinned: Boolean = false,
    val isReactivePinned: Boolean = false,
    val isEffortLocked: Boolean = false,
    val effortSlider: Int = EffortLevelSpec.DEFAULT,
    val predictionTier: Int = 1,
    val effortPreview: MetricEffortPreviewUi? = null,
    val validationError: String? = null,
  ) : SetEntryOverlayState

  data class AttributesPopover(
    val setId: String,
    val draftExerciseId: String,
    val exerciseName: String,
    val attributes: SetAttributes,
    val isCutShort: Boolean,
    val options: List<AttributeOption>,
  ) : SetEntryOverlayState
}

/** User events dispatched by View 7 overlays (Metric Editor and Attributes Popover). */
sealed interface SetEntryUiEvent {
  data object Dismiss : SetEntryUiEvent

  data class SaveMetrics(
    val setId: String,
    val isCustomAchievedCompletion: Boolean,
    val anchorValue: Double?,
    val reactiveValue: Int?,
    val leftReactive: Int?,
    val rightReactive: Int?,
    val pinnedValues: Map<MetricDimension, Double>?,
    val targetZone: CardioZone? = null,
    val clearTargetZone: Boolean = false,
    val selectedSpeedUnit: SpeedDisplayUnit? = null,
  ) : SetEntryUiEvent

  data class SavePlannedTarget(
    val setId: String,
    val anchorValue: Double?,
    val reactiveValue: Int?,
    val leftReactive: Int?,
    val rightReactive: Int?,
    val pinAnchor: Boolean,
    val pinReactive: Boolean,
    val unpinAnchor: Boolean = false,
    val unpinReactive: Boolean = false,
    val pinnedValues: Map<MetricDimension, Double>? = null,
    val targetReactiveMin: Int? = null,
    val targetReactiveMax: Int? = null,
    val selectedSpeedUnit: SpeedDisplayUnit? = null,
  ) : SetEntryUiEvent

  data class RequestEffortPreview(
    val requestId: Int,
    val setId: String,
    val anchorValue: Double?,
    val reactiveValue: Int?,
    val leftReactive: Int?,
    val rightReactive: Int?,
    val isAnchorManual: Boolean,
    val isReactiveManual: Boolean,
    val targetReactiveMin: Int? = null,
    val targetReactiveMax: Int? = null,
  ) : SetEntryUiEvent

  data class ToggleLrSplit(val setId: String) : SetEntryUiEvent

  data class UpdateTargetZone(
    val setId: String,
    val targetZone: CardioZone?,
  ) : SetEntryUiEvent

  data class ToggleAttribute(
    val setId: String,
    val attribute: SetAttribute,
  ) : SetEntryUiEvent

  data class ToggleCutShort(
    val draftExerciseId: String,
    val cutShort: Boolean,
  ) : SetEntryUiEvent
}
