package me.fru1t.gitgood.feature.workout.entry

import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.PaceUnit
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.is500mErgDefault

/** Pure mapping and validation helpers for View 7 (Metric Editor and Attributes Popover). */
object SetEntryUiMapper {

  fun buildMetricEditor(
    set: ActiveDraftSetItem,
    exercise: ActiveDraftExerciseItem,
    isCustomAchievedCompletion: Boolean,
    initialField: MetricTargetField,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    equipmentType: EquipmentType? = null,
    bwEffKg: Double? = null,
    isEffortLocked: Boolean = false,
    effortSlider: Int = EffortLevelSpec.DEFAULT,
    effortPreview: MetricEffortPreviewUi? = null,
  ): SetEntryOverlayState.MetricEditor {
    val profile = exercise.measurementProfile
    val paceUnit = UnitFormatters.defaultPaceUnit(unitSystem, equipmentType)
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
      val v = set.pinnedValues[dim]
      when {
        v == null -> ""
        dim == MetricDimension.DURATION -> NumpadValidator.durationInputFromSeconds(v.roundToInt())
        else -> NumpadValidator.formatNumber(v)
      }
    }

    val resolvedInitialField = when {
      initialField == MetricTargetField.ANCHOR -> MetricTargetField.ANCHOR
      set.isUnilateralSplit -> MetricTargetField.LEFT_REACTIVE
      else -> MetricTargetField.REACTIVE
    }

    val bwFraction = exercise.bodyweightFraction
    val largeStep = (set.largeIncrementStep ?: set.stationSnapshot.largeIncrementStep)
      ?.takeIf { it > 0.0 && it != (set.stationSnapshot.incrementStep.takeIf { s -> s > 0.0 } ?: 1.0) }
    val (resolvedRangeMin, resolvedRangeMax) = if (set.attributes.warmup) {
      null to null
    } else {
      val (defMin, defMax) = when (profile.reactiveDimension) {
        ReactiveDimension.REPS -> 8 to 12
        ReactiveDimension.DURATION -> if (profile.isSteadyStateCardio) 720 to 720 else 45 to 60
        ReactiveDimension.DISTANCE -> 40 to 40
        ReactiveDimension.CYCLES -> 3 to 3
      }
      val minVal = (set.targetReactiveMin ?: defMin).coerceAtLeast(1)
      val maxVal = (set.targetReactiveMax ?: defMax).coerceAtLeast(minVal)
      minVal to maxVal
    }

    return SetEntryOverlayState.MetricEditor(
      setId = set.setId,
      exerciseName = exercise.customSectionTitle ?: exercise.canonicalName,
      setNumber = setNumber,
      isCustomAchievedCompletion = isCustomAchievedCompletion,
      isCompleted = set.isCompleted,
      attributes = set.attributes,
      isWarmup = set.attributes.warmup,
      isDropSet = set.attributes.dropSet,
      isBodyweightRelative = bwFraction > 0.0,
      bodyweightFraction = bwFraction,
      bwEffKg = bwEffKg,
      stationSnapshot = set.stationSnapshot,
      unitSystem = unitSystem,
      loadMode = exercise.defaultLoadMode,
      supportsLrSplit = exercise.defaultLoadMode.supportsLrSplit || set.isUnilateralSplit,
      allowNegativeAnchor = bwFraction > 0.0 && profile.anchorDimension == AnchorDimension.WEIGHT,
      anchorDimension = profile.anchorDimension,
      anchorUnitLabel = anchorUnitLabel(
        dimension = profile.anchorDimension,
        inputUnit = set.stationSnapshot.inputUnit,
        unitSystem = unitSystem,
        is500mErg = equipmentType?.is500mErgDefault() == true,
      ),
      incrementStep = set.stationSnapshot.incrementStep.takeIf { it > 0.0 } ?: 1.0,
      largeIncrementStep = largeStep,
      defaultPaceUnit = paceUnit,
      reactiveDimension = profile.reactiveDimension,
      reactiveUnitLabel = reactiveUnitLabel(profile.reactiveDimension),
      isSteadyStateCardio = profile.isSteadyStateCardio,
      showTargetZoneSelector = profile.isSteadyStateCardio || profile.isCycleConditioning,
      targetZone = set.targetZone ?: exercise.targetZone,
      isUnilateralSplit = set.isUnilateralSplit,
      plannedAnchor = set.plannedAnchor,
      plannedReactive = set.plannedReactive,
      plannedReactiveLeft = set.plannedReactiveLeft ?: set.plannedReactive,
      plannedReactiveRight = set.plannedReactiveRight ?: set.plannedReactive,
      initialField = resolvedInitialField,
      initialAnchorText = formatAnchorInputText(anchorSource, profile.anchorDimension, paceUnit),
      initialReactiveText = formatReactiveInputText(reactiveSource, profile.reactiveDimension),
      initialReactiveLeftText = formatReactiveInputText(leftSource, profile.reactiveDimension),
      initialReactiveRightText = formatReactiveInputText(rightSource, profile.reactiveDimension),
      targetReactiveMin = resolvedRangeMin,
      targetReactiveMax = resolvedRangeMax,
      initialReactiveMinText = formatReactiveInputText(resolvedRangeMin, profile.reactiveDimension),
      initialReactiveMaxText = formatReactiveInputText(resolvedRangeMax, profile.reactiveDimension),
      pinnedDimensions = profile.pinnedTrackedDimensions,
      initialPinnedValues = pinnedStrings,
      isAnchorPinned = set.isAnchorPinned,
      isReactivePinned = set.isReactivePinned,
      isEffortLocked = isEffortLocked,
      effortSlider = effortSlider,
      predictionTier = set.predictionTier,
      effortPreview = effortPreview,
    )
  }

  private fun formatAnchorInputText(
    anchorSource: Double?,
    dimension: AnchorDimension,
    paceUnit: PaceUnit,
  ): String {
    if (anchorSource == null) {
      return when (dimension) {
        AnchorDimension.WEIGHT,
        AnchorDimension.INTENSITY,
        AnchorDimension.PRESSURE -> "0"
        else -> ""
      }
    }
    return when (dimension) {
      AnchorDimension.SPEED -> NumpadValidator.paceInputFromSpeedMps(anchorSource, paceUnit)
      AnchorDimension.DURATION -> NumpadValidator.durationInputFromSeconds(anchorSource.roundToInt())
      else -> NumpadValidator.formatNumber(anchorSource)
    }
  }

  private fun formatReactiveInputText(
    reactiveSource: Int?,
    dimension: ReactiveDimension,
  ): String {
    if (reactiveSource == null) return ""
    return when (dimension) {
      ReactiveDimension.DURATION -> NumpadValidator.durationInputFromSeconds(reactiveSource)
      else -> reactiveSource.toString()
    }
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

  fun anchorUnitLabel(
    dimension: AnchorDimension,
    inputUnit: InputUnit,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    is500mErg: Boolean = false,
  ): String = UnitFormatters.anchorUnitLabel(
    dimension = dimension,
    inputUnit = inputUnit,
    unitSystem = unitSystem,
    is500mErg = is500mErg,
  )

  fun reactiveUnitLabel(dimension: ReactiveDimension): String = when (dimension) {
    ReactiveDimension.REPS -> "reps"
    ReactiveDimension.DURATION -> "mm:ss"
    ReactiveDimension.DISTANCE -> "m"
    ReactiveDimension.CYCLES -> "cycles"
  }

  fun pinnedDimensionLabel(dimension: MetricDimension): String = when (dimension) {
    MetricDimension.WEIGHT -> "Weight (kg)"
    MetricDimension.PRESSURE -> "Pressure (psi)"
    MetricDimension.INTENSITY -> "Intensity"
    MetricDimension.REPS -> "Reps"
    MetricDimension.DURATION -> "Duration (mm:ss)"
    MetricDimension.DISTANCE -> "Distance (m)"
    MetricDimension.SPEED -> "Speed (m/s)"
    MetricDimension.INCLINE -> "Incline (%)"
    MetricDimension.TEMPO -> "Tempo (s)"
    MetricDimension.CYCLES -> "Cycles"
  }

  fun formatBodyweightFractionBadge(fraction: Double): String {
    val pct = (fraction * 100.0).roundToInt()
    return "$pct% BW"
  }
}
