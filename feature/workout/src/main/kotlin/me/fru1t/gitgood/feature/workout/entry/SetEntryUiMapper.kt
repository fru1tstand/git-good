package me.fru1t.gitgood.feature.workout.entry

import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.ui.NumpadMode
import me.fru1t.gitgood.core.ui.NumpadValidationResult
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
    val leftSource = set.actualReactiveLeft ?: reactiveSource
    val rightSource = set.actualReactiveRight ?: reactiveSource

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
      isCustomAchievedCompletion = isCustomAchievedCompletion,
      isCompleted = set.isCompleted,
      isBodyweightRelative = exercise.isBodyweightRelative,
      allowNegativeAnchor = exercise.isBodyweightRelative &&
        profile.anchorDimension == AnchorDimension.LOAD,
      anchorDimension = profile.anchorDimension,
      anchorUnitLabel = anchorUnitLabel(profile.anchorDimension, set.stationSnapshot.inputUnit),
      incrementStep = set.stationSnapshot.incrementStep.takeIf { it > 0.0 } ?: 1.0,
      reactiveDimension = profile.reactiveDimension,
      reactiveUnitLabel = reactiveUnitLabel(profile.reactiveDimension),
      isUnilateralSplit = set.isUnilateralSplit,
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

  sealed interface ParsedMetricSave {
    data class Valid(val event: SetEntryUiEvent.SaveMetrics) : ParsedMetricSave
    data class Invalid(val error: String) : ParsedMetricSave
  }

  fun validateAndBuildMetricSave(
    state: SetEntryOverlayState.MetricEditor,
    anchorText: String,
    reactiveText: String,
    leftText: String,
    rightText: String,
    pinnedTexts: Map<MetricDimension, String>,
  ): ParsedMetricSave {
    val parsedAnchor: Double? = if (anchorText.isBlank()) {
      null
    } else {
      when (
        val res = NumpadValidator.validate(
          rawText = anchorText,
          mode = NumpadMode.ANCHOR_DECIMAL,
          allowNegativeLoad = state.allowNegativeAnchor,
        )
      ) {
        is NumpadValidationResult.Valid -> res.value
        is NumpadValidationResult.Invalid -> return ParsedMetricSave.Invalid(res.reason)
      }
    }

    val parsedReactive: Int?
    val parsedLeft: Int?
    val parsedRight: Int?
    if (state.isUnilateralSplit) {
      val leftVal = parseReactiveInt(leftText)
        ?: return ParsedMetricSave.Invalid("Enter valid Left ${state.reactiveUnitLabel} (>= 0)")
      val rightVal = parseReactiveInt(rightText)
        ?: return ParsedMetricSave.Invalid("Enter valid Right ${state.reactiveUnitLabel} (>= 0)")
      parsedLeft = leftVal
      parsedRight = rightVal
      parsedReactive = minOf(leftVal, rightVal)
    } else {
      if (reactiveText.isBlank()) {
        return ParsedMetricSave.Invalid("Enter ${state.reactiveUnitLabel} (>= 0)")
      }
      val rVal = parseReactiveInt(reactiveText)
        ?: return ParsedMetricSave.Invalid("Enter valid ${state.reactiveUnitLabel} (>= 0)")
      parsedReactive = rVal
      parsedLeft = null
      parsedRight = null
    }

    val parsedPinned: Map<MetricDimension, Double>? = if (state.pinnedDimensions.isEmpty()) {
      null
    } else {
      val map = LinkedHashMap<MetricDimension, Double>()
      for (dim in state.pinnedDimensions) {
        val raw = pinnedTexts[dim].orEmpty()
        if (raw.isNotBlank()) {
          val v = raw.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
            ?: return ParsedMetricSave.Invalid("Invalid ${pinnedDimensionLabel(dim)}")
          map[dim] = v
        }
      }
      map
    }

    return ParsedMetricSave.Valid(
      SetEntryUiEvent.SaveMetrics(
        setId = state.setId,
        isCustomAchievedCompletion = state.isCustomAchievedCompletion,
        anchorValue = parsedAnchor,
        reactiveValue = parsedReactive,
        leftReactive = parsedLeft,
        rightReactive = parsedRight,
        pinnedValues = parsedPinned,
      ),
    )
  }

  private fun parseReactiveInt(raw: String): Int? {
    return when (NumpadValidator.validate(raw, NumpadMode.REACTIVE_INTEGER, allowNegativeLoad = false)) {
      is NumpadValidationResult.Valid -> raw.trim().toIntOrNull()?.takeIf { it >= 0 }
      is NumpadValidationResult.Invalid -> null
    }
  }
}
