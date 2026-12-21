package me.fru1t.gitgood.feature.workout.entry

import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.ui.NumpadValidator

/** Pure mapping and validation helpers for View 7 (Metric Editor, Attributes Popover, Note Modal). */
object SetEntryUiMapper {

  fun buildMetricEditor(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem,
    isCustomAchievedCompletion: Boolean,
    initialField: MetricTargetField,
  ): SetEntryOverlayState.MetricEditor {
    val profile = exercise.measurementProfile
    val anchorSource = if (set.isCompleted) {
      set.actualAnchor ?: set.plannedAnchor
    } else {
      set.plannedAnchor
    }
    val reactiveSource = if (set.isCompleted) {
      set.actualReactive ?: set.plannedReactive
    } else {
      set.plannedReactive
    }
    val leftSource = if (set.isCompleted) {
      set.actualReactiveLeft ?: reactiveSource
    } else {
      set.plannedReactiveLeft ?: set.actualReactiveLeft ?: reactiveSource
    }
    val rightSource = if (set.isCompleted) {
      set.actualReactiveRight ?: reactiveSource
    } else {
      set.plannedReactiveRight ?: set.actualReactiveRight ?: reactiveSource
    }
    val setNumber = (exercise.sets.indexOfFirst { it.setId == set.setId }.takeIf { it >= 0 } ?: set.sequenceIndex) + 1

    val pinnedStrings = profile.pinnedTrackedDimensions.associateWith { dim ->
      set.pinnedValues[dim]?.let(NumpadValidator::formatNumber).orEmpty()
    }

    val resolvedInitialField = when {
      initialField == MetricTargetField.ANCHOR -> MetricTargetField.ANCHOR
      set.isUnilateralSplit -> MetricTargetField.LEFT_REACTIVE
      else -> MetricTargetField.REACTIVE
    }

    return SetEntryOverlayState.MetricEditor(
      setId = set.setId,
      exerciseName = exercise.customSectionTitle ?: exercise.canonicalName,
      setNumber = setNumber,
      isCustomAchievedCompletion = isCustomAchievedCompletion,
      isCompleted = set.isCompleted,
      isWarmup = set.attributes.warmup,
      isDropSet = set.attributes.dropSet,
      isBodyweightRelative = exercise.isBodyweightRelative,
      allowNegativeAnchor = exercise.isBodyweightRelative &&
        profile.anchorDimension == AnchorDimension.LOAD,
      anchorDimension = profile.anchorDimension,
      anchorUnitLabel = anchorUnitLabel(profile.anchorDimension, set.stationSnapshot.inputUnit),
      incrementStep = set.stationSnapshot.incrementStep.takeIf { it > 0.0 } ?: 1.0,
      reactiveDimension = profile.reactiveDimension,
      reactiveUnitLabel = reactiveUnitLabel(profile.reactiveDimension),
      isUnilateralSplit = set.isUnilateralSplit,
      plannedAnchor = set.plannedAnchor,
      plannedReactive = set.plannedReactive,
      plannedReactiveLeft = set.plannedReactiveLeft ?: set.plannedReactive,
      plannedReactiveRight = set.plannedReactiveRight ?: set.plannedReactive,
      initialField = resolvedInitialField,
      initialAnchorText = anchorSource?.let(NumpadValidator::formatNumber).orEmpty(),
      initialReactiveText = reactiveSource?.toString().orEmpty(),
      initialReactiveLeftText = leftSource?.toString().orEmpty(),
      initialReactiveRightText = rightSource?.toString().orEmpty(),
      pinnedDimensions = profile.pinnedTrackedDimensions,
      initialPinnedValues = pinnedStrings,
    )
  }

  fun buildAttributesPopover(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem,
  ): SetEntryOverlayState.AttributesPopover = SetEntryOverlayState.AttributesPopover(
    setId = set.setId,
    draftExerciseId = exercise.draftExerciseId,
    exerciseName = exercise.customSectionTitle ?: exercise.canonicalName,
    attributes = set.attributes,
    isCutShort = exercise.isCutShort,
    options = buildAttributeOptions(set.attributes),
  )

  fun buildNoteEditor(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem,
  ): SetEntryOverlayState.NoteEditor = SetEntryOverlayState.NoteEditor(
    setId = set.setId,
    exerciseName = exercise.customSectionTitle ?: exercise.canonicalName,
    initialNote = set.note.orEmpty(),
  )

  fun buildAttributeOptions(attributes: SetAttributes): List<AttributeOption> = listOf(
    AttributeOption(
      attribute = SetAttribute.WARMUP,
      code = "[W]",
      title = "Warmup",
      effectSummary = "0 Stimulus / 0 XP / No Rest Timer / Excluded from PR & Calibration",
      checked = attributes.warmup,
    ),
    AttributeOption(
      attribute = SetAttribute.DROP_SET,
      code = "[D]",
      title = "Drop Set",
      effectSummary = "0.75x Fatigue / Excluded from PR & Top-Set A1 Calibration",
      checked = attributes.dropSet,
    ),
    AttributeOption(
      attribute = SetAttribute.FAILURE,
      code = "[F]",
      title = "Failure",
      effectSummary = "Marks maximal effort at failure (always manually overridable)",
      checked = attributes.failure,
    ),
    AttributeOption(
      attribute = SetAttribute.FINISHER,
      code = "Finisher",
      title = "Finisher",
      effectSummary = "Excluded from PR, Top-Set A1 Calibration & Live Adjustment",
      checked = attributes.finisher,
    ),
    AttributeOption(
      attribute = SetAttribute.REST_PAUSE,
      code = "[RP]",
      title = "Rest-Pause",
      effectSummary = "Excluded from PR & Top-Set A1 Calibration",
      checked = attributes.restPause,
    ),
  )

  fun anchorUnitLabel(dimension: AnchorDimension, inputUnit: InputUnit): String = when (dimension) {
    AnchorDimension.LOAD -> when (inputUnit) {
      InputUnit.LB -> "lb"
      InputUnit.KG -> "kg"
      InputUnit.PSI -> "psi"
      InputUnit.LEVEL -> "Level"
    }
    AnchorDimension.DURATION -> "s"
    AnchorDimension.DISTANCE -> "m"
    AnchorDimension.SPEED -> "m/s"
    AnchorDimension.INCLINE -> "%"
    AnchorDimension.LEVEL -> "Level"
    AnchorDimension.RESISTANCE_PSI -> "psi"
    AnchorDimension.TEMPO -> "s"
    AnchorDimension.REPS -> "reps"
  }

  fun reactiveUnitLabel(dimension: ReactiveDimension): String = when (dimension) {
    ReactiveDimension.REPS -> "reps"
    ReactiveDimension.DURATION -> "s"
    ReactiveDimension.DISTANCE -> "m"
    ReactiveDimension.CYCLES -> "cycles"
  }

  fun pinnedDimensionLabel(dimension: MetricDimension): String = when (dimension) {
    MetricDimension.LOAD_KG -> "Load (kg)"
    MetricDimension.REPS -> "Reps"
    MetricDimension.DURATION_S -> "Duration (s)"
    MetricDimension.DISTANCE_M -> "Distance (m)"
    MetricDimension.INCLINE_PCT -> "Incline (%)"
    MetricDimension.SPEED_MPS -> "Speed (m/s)"
    MetricDimension.LEVEL -> "Level"
    MetricDimension.TEMPO_S -> "Tempo (s)"
    MetricDimension.PRESSURE_PSI -> "Pressure (psi)"
  }
}
