package me.fru1t.gitgood.feature.workout.station

import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.UnitSystem

/** State-building and derived-preview helpers extracted from [StationPresetViewModel]. */
internal object StationPresetStateHelpers {

  fun buildInitialContent(
    mode: StationSheetMode,
    draftExerciseId: String?,
    draftInfo: StationPresetActionsHandler.DraftStationContext?,
    bwEffKg: Double?,
    bwLabel: String?,
    unitSystem: UnitSystem,
    presets: List<StationPreset>,
  ): StationPresetContent {
    val snap = draftInfo?.snapshot
    val matchedPreset = snap?.presetId?.let { id -> presets.firstOrNull { it.id == id } }
    val unit = snap?.inputUnit ?: if (unitSystem == UnitSystem.METRIC) InputUnit.KG else InputUnit.LB
    val baseWeight = snap?.let { SiConversions.siToInput(it.baseWeightSi, it.inputUnit) } ?: 0.0
    val step = snap?.incrementStep ?: if (unit == InputUnit.KG) 2.5 else 5.0
    val largeStep = snap?.largeIncrementStep
    val bwFraction = draftInfo?.bodyweightFraction ?: 0.0
    val previewAnchor = draftInfo?.previewRawAnchor ?: if (bwFraction > 0.0) 0.0 else 45.0
    val initialStepsMap = buildStepsMap(matchedPreset, unit, step, largeStep)
    return StationPresetContent(
      mode = mode,
      draftExerciseId = draftExerciseId,
      selectedPresetId = snap?.presetId,
      presetNameInput = snap?.presetName.orEmpty(),
      implementCount = snap?.implementCount ?: matchedPreset?.implementCount ?: 1,
      pulleyRatioInput = StationPresetUiMapper.formatDecimal(snap?.pulleyRatio ?: 1.0),
      baseWeightInput = StationPresetUiMapper.formatDecimal(baseWeight),
      incrementStepInput = StationPresetUiMapper.formatDecimal(step),
      largeIncrementStepInput = largeStep?.let(StationPresetUiMapper::formatDecimal).orEmpty(),
      inputUnit = unit,
      stepsByUnit = initialStepsMap,
      exerciseLoadMode = draftInfo?.loadMode ?: LoadMode.COMBINED_BILATERAL,
      exerciseBodyweightFraction = bwFraction,
      previewRawInput = StationPresetUiMapper.formatDecimal(previewAnchor),
      isBodyweightRelative = bwFraction > 0.0,
      isBodyweightToggleAllowed = draftInfo == null,
      bwEffKg = bwEffKg,
      bwEffLabel = bwLabel,
      selectedBarWeight = if (baseWeight > 0.0) 0.0 else StationPresetUiMapper.defaultBarWeight(unit),
      presets = presets.map { StationPresetUiMapper.mapPresetRow(it, snap?.presetId) },
    )
  }

  private fun buildStepsMap(
    preset: StationPreset?,
    activeUnit: InputUnit,
    activeFine: Double,
    activeLarge: Double?,
  ): Map<InputUnit, UnitStepInputs> {
    val map = LinkedHashMap<InputUnit, UnitStepInputs>()
    preset?.stepsByUnit?.forEach { (unit, steps) ->
      map[unit] = UnitStepInputs(
        fineInput = StationPresetUiMapper.formatDecimal(steps.fine),
        largeInput = steps.large?.let(StationPresetUiMapper::formatDecimal).orEmpty(),
      )
    }
    if (!map.containsKey(activeUnit)) {
      map[activeUnit] = UnitStepInputs(
        fineInput = StationPresetUiMapper.formatDecimal(activeFine),
        largeInput = activeLarge?.let(StationPresetUiMapper::formatDecimal).orEmpty(),
      )
    }
    return map
  }

  fun withStandardDefault(
    content: StationPresetContent,
    unitSystem: UnitSystem,
    presets: List<StationPreset>,
  ): StationPresetContent {
    val unit = if (unitSystem == UnitSystem.METRIC) InputUnit.KG else InputUnit.LB
    val step = if (unit == InputUnit.KG) "2.5" else "5"
    val large = if (unit == InputUnit.KG) "20" else "50"
    return content.copy(
      editingPresetId = null,
      selectedPresetId = null,
      presetNameInput = "Standard (1:1, Single)",
      implementCount = 1,
      pulleyRatioInput = "1.0",
      baseWeightInput = "0",
      incrementStepInput = step,
      largeIncrementStepInput = large,
      inputUnit = unit,
      stepsByUnit = mapOf(
        InputUnit.LB to UnitStepInputs("5", "50"),
        InputUnit.KG to UnitStepInputs("2.5", "20"),
      ),
      selectedBarWeight = StationPresetUiMapper.defaultBarWeight(unit),
      presets = presets.map { p -> StationPresetUiMapper.mapPresetRow(p, null) },
    )
  }

  fun withAppliedPreset(
    content: StationPresetContent,
    preset: StationPreset,
    forEdit: Boolean,
    presets: List<StationPreset>,
  ): StationPresetContent {
    val preferredUnit = if (preset.stepsByUnit.containsKey(content.inputUnit)) {
      content.inputUnit
    } else {
      preset.stepsByUnit.keys.firstOrNull() ?: InputUnit.LB
    }
    val activeSteps = preset.stepsFor(preferredUnit)
    val baseInUnit = SiConversions.siToInput(preset.baseWeightSi, preferredUnit)
    val stepsMap = preset.stepsByUnit.mapValues { (_, steps) ->
      UnitStepInputs(
        fineInput = StationPresetUiMapper.formatDecimal(steps.fine),
        largeInput = steps.large?.let(StationPresetUiMapper::formatDecimal).orEmpty(),
      )
    }
    return content.copy(
      editingPresetId = if (forEdit) preset.id else null,
      selectedPresetId = preset.id,
      presetNameInput = preset.name,
      implementCount = preset.implementCount,
      pulleyRatioInput = StationPresetUiMapper.formatDecimal(preset.pulleyRatio),
      baseWeightInput = StationPresetUiMapper.formatDecimal(baseInUnit),
      incrementStepInput = StationPresetUiMapper.formatDecimal(activeSteps.fine),
      largeIncrementStepInput = activeSteps.large?.let(StationPresetUiMapper::formatDecimal).orEmpty(),
      inputUnit = preferredUnit,
      stepsByUnit = stepsMap,
      selectedBarWeight = if (baseInUnit > 0.0) 0.0 else StationPresetUiMapper.defaultBarWeight(preferredUnit),
      presetNameError = null,
      presets = presets.map { p -> StationPresetUiMapper.mapPresetRow(p, preset.id) },
    )
  }

  fun recomputeDerived(
    content: StationPresetContent,
    unitSystem: UnitSystem,
  ): StationPresetContent {
    val form = StationPresetUiMapper.validateStationForm(
      content.pulleyRatioInput,
      content.baseWeightInput,
      content.incrementStepInput,
      content.largeIncrementStepInput,
    )
    val preview = StationPresetUiMapper.computeEffectiveLoadPreview(
      previewRawText = content.previewRawInput,
      pulleyRatio = form.pulleyRatio ?: 1.0,
      implementCount = content.implementCount,
      baseWeight = form.baseWeight ?: 0.0,
      loadMode = content.exerciseLoadMode,
      inputUnit = content.inputUnit,
      bodyweightFraction = content.exerciseBodyweightFraction,
      bwEffKg = content.bwEffKg,
      unitSystem = unitSystem,
    )
    val plateBreakdown = StationPresetUiMapper.computePlateBreakdown(
      previewRawText = content.previewRawInput,
      baseWeightText = content.baseWeightInput,
      selectedBarWeight = content.selectedBarWeight,
      inputUnit = content.inputUnit,
    )
    return content.copy(
      pulleyRatioError = form.pulleyRatioError,
      baseWeightError = form.baseWeightError,
      incrementStepError = form.incrementStepError,
      effectiveLoadSi = preview.effectiveLoadSi,
      perSideEffectiveLoadSi = preview.perSideEffectiveLoadSi,
      effectiveLoadDisplay = preview.effectiveLoadDisplay,
      perSideEffectiveLoadDisplay = preview.perSideEffectiveLoadDisplay,
      isClampedToZero = preview.isClampedToZero,
      previewRawError = preview.previewRawError,
      plateBreakdown = plateBreakdown,
      submitError = null,
    )
  }
}
