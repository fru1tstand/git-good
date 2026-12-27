package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.ui.PaceUnit

/** Metric field focus hint passed when opening View 7 Metric Editor. */
enum class MetricTargetField {
  ANCHOR,
  REACTIVE,
  LEFT_REACTIVE,
  RIGHT_REACTIVE,
}

/** Which field is currently open in the optional `SweatyThumbNumpad` sub-sheet inside View 7. */
enum class ActiveNumpadTarget {
  ANCHOR,
  REACTIVE,
  LEFT_REACTIVE,
  RIGHT_REACTIVE,
}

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
    val exerciseName: String,
    val setNumber: Int = 1,
    val isCustomAchievedCompletion: Boolean,
    val isCompleted: Boolean,
    val isWarmup: Boolean = false,
    val isDropSet: Boolean = false,
    val isBodyweightRelative: Boolean,
    val bodyweightFraction: Double = if (isBodyweightRelative) 1.0 else 0.0,
    val loadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
    val supportsLrSplit: Boolean = loadMode.supportsLrSplit,
    val allowNegativeAnchor: Boolean,
    val anchorDimension: AnchorDimension,
    val anchorUnitLabel: String,
    val incrementStep: Double,
    val largeIncrementStep: Double? = null,
    val defaultPaceUnit: PaceUnit = PaceUnit.MIN_PER_MILE,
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
    val pinnedDimensions: List<MetricDimension> = emptyList(),
    val initialPinnedValues: Map<MetricDimension, String> = emptyMap(),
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

  data class NoteEditor(
    val setId: String,
    val exerciseName: String,
    val initialNote: String,
  ) : SetEntryOverlayState
}

/** User events dispatched by View 7 overlays (Metric Editor, Attributes Popover, Note Modal). */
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
  ) : SetEntryUiEvent

  data class SavePlannedTarget(
    val setId: String,
    val anchorValue: Double?,
    val reactiveValue: Int?,
    val leftReactive: Int?,
    val rightReactive: Int?,
    val pinAnchor: Boolean,
    val pinReactive: Boolean,
    val pinnedValues: Map<MetricDimension, Double>? = null,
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

  data class SaveNote(
    val setId: String,
    val note: String?,
  ) : SetEntryUiEvent
}
