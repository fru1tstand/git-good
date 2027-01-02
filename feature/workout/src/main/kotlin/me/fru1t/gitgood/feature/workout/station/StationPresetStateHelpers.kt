package me.fru1t.gitgood.feature.workout.station

import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.defaultStationCategory
import me.fru1t.gitgood.core.ui.displayLabel

/** State-building, editor-transition, and derived-preview helpers for [StationPresetViewModel]. */
internal object StationPresetStateHelpers {

  data class StationExerciseContext(
    val exerciseId: String? = null,
    val exerciseName: String? = null,
    val equipmentType: EquipmentType? = null,
    val loadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
    val implementCount: Int = 1,
    val bodyweightFraction: Double = 0.0,
    val initialPresetId: String? = null,
    val needsDefaultPrompt: Boolean = false,
    val previewRawAnchor: Double? = null,
  )

  fun buildInitialContent(
    mode: StationSheetMode,
    draftExerciseId: String?,
    context: StationExerciseContext,
    bwEffKg: Double?,
    bwLabel: String?,
    unitSystem: UnitSystem,
    presets: List<StationPreset>,
  ): StationPresetContent {
    val activeView = if (mode == StationSheetMode.LIBRARY_MANAGE) {
      StationSheetView.MANAGE
    } else {
      StationSheetView.PICKER
    }
    val variantSetup = if (context.exerciseName != null || context.exerciseId != null || draftExerciseId != null) {
      VariantSetupUi(
        exerciseName = context.exerciseName ?: "Exercise",
        implementCount = context.implementCount.coerceIn(1, 2),
        loadModeLabel = context.loadMode.displayLabel(),
      )
    } else {
      null
    }
    val initialSelectedId = context.initialPresetId?.takeIf { id ->
      presets.any { it.id == id && !it.isHidden && (context.equipmentType == null || it.supportsEquipment(context.equipmentType)) }
    }
    val defaultUnit = if (unitSystem == UnitSystem.METRIC) InputUnit.KG else InputUnit.LB
    val previewAnchor = context.previewRawAnchor ?: if (context.bodyweightFraction > 0.0) 0.0 else 45.0
    val category = context.equipmentType?.defaultStationCategory() ?: StationEquipmentCategory.BARBELLS
    val supportedTypes = context.equipmentType?.let(::setOf)
      ?: StationPresetUiMapper.equipmentTypesForCategory(category)

    return StationPresetContent(
      mode = mode,
      activeView = activeView,
      editorReturnView = activeView,
      canReturnToPicker = mode != StationSheetMode.LIBRARY_MANAGE,
      draftExerciseId = draftExerciseId,
      exerciseId = context.exerciseId,
      exerciseEquipmentType = context.equipmentType,
      exerciseNeedsDefaultPrompt = context.needsDefaultPrompt,
      variantSetup = variantSetup,
      selectedPresetId = initialSelectedId,
      hiddenPresetsCount = presets.count { it.isHidden },
      equipmentGroups = StationPresetUiMapper.buildEquipmentGroups(
        presets = presets,
        activeView = activeView,
        equipmentType = context.equipmentType,
        showHidden = false,
        selectedPresetId = initialSelectedId,
        unitSystem = unitSystem,
      ),
      editorCategory = category,
      editorSupportedTypes = supportedTypes,
      inputUnit = defaultUnit,
      exerciseImplementCount = context.implementCount.coerceIn(1, 2),
      exerciseLoadMode = context.loadMode,
      exerciseBodyweightFraction = context.bodyweightFraction,
      previewRawInput = StationPresetUiMapper.formatDecimal(previewAnchor),
      isBodyweightRelative = context.bodyweightFraction > 0.0,
      isBodyweightToggleAllowed = draftExerciseId == null && context.exerciseId == null,
      bwEffKg = bwEffKg,
      bwEffLabel = bwLabel,
    )
  }

  fun refreshGroups(
    content: StationPresetContent,
    presets: List<StationPreset>,
    unitSystem: UnitSystem,
  ): StationPresetContent {
    val sanitizedSelected = content.selectedPresetId?.takeIf { id ->
      val found = presets.firstOrNull { it.id == id } ?: return@takeIf false
      when (content.activeView) {
        StationSheetView.MANAGE -> content.showHidden || !found.isHidden
        StationSheetView.PICKER,
        StationSheetView.EDITOR -> !found.isHidden &&
          (content.exerciseEquipmentType == null || found.supportsEquipment(content.exerciseEquipmentType))
      }
    }
    return content.copy(
      selectedPresetId = sanitizedSelected,
      hiddenPresetsCount = presets.count { it.isHidden },
      equipmentGroups = StationPresetUiMapper.buildEquipmentGroups(
        presets = presets,
        activeView = content.activeView,
        equipmentType = content.exerciseEquipmentType,
        showHidden = content.showHidden,
        selectedPresetId = sanitizedSelected,
        unitSystem = unitSystem,
      ),
    )
  }

  fun withNewStationEditor(
    content: StationPresetContent,
    unitSystem: UnitSystem,
  ): StationPresetContent {
    val unit = if (unitSystem == UnitSystem.METRIC) InputUnit.KG else InputUnit.LB
    val fine = if (unit == InputUnit.KG) "2.5" else "5"
    val large = if (unit == InputUnit.KG) "20" else "50"
    val category = content.exerciseEquipmentType?.defaultStationCategory() ?: StationEquipmentCategory.BARBELLS
    val supportedTypes = content.exerciseEquipmentType?.let(::setOf)
      ?: StationPresetUiMapper.equipmentTypesForCategory(category)
    return content.copy(
      activeView = StationSheetView.EDITOR,
      editorReturnView = if (content.activeView == StationSheetView.EDITOR) content.editorReturnView else content.activeView,
      editingPresetId = null,
      editorCategory = category,
      editorSupportedTypes = supportedTypes,
      editorShowAllEquipmentTypes = false,
      presetNameInput = "",
      pulleyRatioInput = "1.0",
      baseWeightInput = "0",
      incrementStepInput = fine,
      largeIncrementStepInput = large,
      inputUnit = unit,
      stepsByUnit = mapOf(
        InputUnit.LB to UnitStepInputs("5", "50"),
        InputUnit.KG to UnitStepInputs("2.5", "20"),
      ),
      presetNameError = null,
      supportedTypesError = null,
      submitError = null,
    )
  }

  fun withEditPresetEditor(
    content: StationPresetContent,
    preset: StationPreset,
    unitSystem: UnitSystem,
  ): StationPresetContent {
    val preferredUnit = StationPresetUiMapper.preferredInputUnit(preset, unitSystem)
    val activeSteps = preset.stepsFor(preferredUnit)
    val baseInUnit = SiConversions.siToInput(preset.baseWeightSi, preferredUnit)
    val stepsMap = preset.stepsByUnit.mapValues { (_, steps) ->
      UnitStepInputs(
        fineInput = StationPresetUiMapper.formatDecimal(steps.fine),
        largeInput = steps.large?.let(StationPresetUiMapper::formatDecimal).orEmpty(),
      )
    }
    val hasCrossCategoryTypes = preset.supportedEquipmentTypes.any {
      it.defaultStationCategory() != preset.equipmentCategory
    }
    return content.copy(
      activeView = StationSheetView.EDITOR,
      editorReturnView = if (content.activeView == StationSheetView.EDITOR) content.editorReturnView else content.activeView,
      editingPresetId = preset.id,
      editorCategory = preset.equipmentCategory,
      editorSupportedTypes = preset.supportedEquipmentTypes,
      editorShowAllEquipmentTypes = hasCrossCategoryTypes,
      presetNameInput = preset.name,
      pulleyRatioInput = StationPresetUiMapper.formatDecimal(preset.pulleyRatio),
      baseWeightInput = StationPresetUiMapper.formatDecimal(baseInUnit),
      incrementStepInput = StationPresetUiMapper.formatDecimal(activeSteps.fine),
      largeIncrementStepInput = activeSteps.large?.let(StationPresetUiMapper::formatDecimal).orEmpty(),
      inputUnit = preferredUnit,
      stepsByUnit = stepsMap,
      presetNameError = null,
      supportedTypesError = null,
      submitError = null,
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
      implementCount = content.exerciseImplementCount,
      baseWeight = form.baseWeight ?: 0.0,
      loadMode = content.exerciseLoadMode,
      inputUnit = content.inputUnit,
      bodyweightFraction = content.exerciseBodyweightFraction,
      bwEffKg = content.bwEffKg,
      unitSystem = unitSystem,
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
      submitError = null,
    )
  }
}
