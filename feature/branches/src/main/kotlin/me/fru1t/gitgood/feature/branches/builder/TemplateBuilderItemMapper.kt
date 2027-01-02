package me.fru1t.gitgood.feature.branches.builder

import kotlin.math.max
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.displayLabel
import me.fru1t.gitgood.core.ui.shortLabel

/** Maps individual [EditableTemplateItem] instances to [TemplateBuilderItemUi] for View 14. */
internal object TemplateBuilderItemMapper {

  fun mapItem(
    item: EditableTemplateItem,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
    defaultRestSeconds: Int,
    stationPresetsById: Map<String, StationPreset> = emptyMap(),
    stationLabelsFallback: Map<String, String> = emptyMap(),
  ): TemplateBuilderItemUi {
    val exerciseWithVersion = item.exerciseId?.let { exercisesById[it] }
    val family = item.slotFamilyId?.let { familiesById[it] } ?: exerciseWithVersion?.family
    val reactive = resolveReactiveDimension(
      itemType = item.itemType,
      exerciseId = item.exerciseId,
      slotFamilyId = item.slotFamilyId,
      slotMajorMuscle = item.slotMajorMuscle,
      exercisesById = exercisesById,
      familiesById = familiesById,
    )
    val isSteadyCardio = when (item.itemType) {
      TemplateItemType.EXACT_EXERCISE ->
        exerciseWithVersion?.activeVersion?.measurementProfile?.isSteadyStateCardio == true ||
          (exerciseWithVersion?.activeVersion?.majorSubregionRatios?.primaryMuscleOrNull() == MajorMuscleGroup.CARDIO &&
            reactive == ReactiveDimension.DURATION)
      TemplateItemType.FAMILY_SLOT ->
        family?.primaryMuscle == MajorMuscleGroup.CARDIO && reactive == ReactiveDimension.DURATION
      TemplateItemType.MUSCLE_SLOT -> item.slotMajorMuscle == MajorMuscleGroup.CARDIO
    }

    val title = when (item.itemType) {
      TemplateItemType.EXACT_EXERCISE ->
        exerciseWithVersion?.exercise?.canonicalName ?: "Unknown Exercise (${item.exerciseId ?: "?"})"
      TemplateItemType.FAMILY_SLOT ->
        "Family Slot: ${family?.name ?: item.slotFamilyId ?: "UNSET"}"
      TemplateItemType.MUSCLE_SLOT ->
        "Muscle Slot: ${item.slotMajorMuscle?.displayName ?: "Unset"}"
    }
    val subtitle = formatSubtitle(item, exerciseWithVersion, family)

    val minVal = TemplateDurationEstimator.parseReactiveGoal(item.reactiveGoalMinText, reactive)
    val maxVal = TemplateDurationEstimator.parseReactiveGoal(item.reactiveGoalMaxText, reactive)
    val reactiveRangeError = buildRangeError(reactive, minVal, maxVal)
    val setCountError = if (item.targetSetCount < 1) "Working sets must be >= 1." else null
    val effectiveRest = item.restSecondsOverride
      ?: exerciseWithVersion?.exercise?.defaultRestSeconds
      ?: defaultRestSeconds
    val canonicalEx = exerciseWithVersion?.exercise
    val isStationOverridden = item.itemType == TemplateItemType.EXACT_EXERCISE &&
      item.stationPresetOverrideId != null
    val needsStationDefaultPrompt = item.itemType == TemplateItemType.EXACT_EXERCISE &&
      (item.needsStationDefaultPrompt || (item.stationPresetOverrideId == null && canonicalEx?.needsStationDefaultPrompt == true))
    val stationLabel = if (item.itemType == TemplateItemType.EXACT_EXERCISE) {
      resolveStationLabel(
        overrideId = item.stationPresetOverrideId,
        defaultId = canonicalEx?.defaultStationPresetId,
        stationPresetsById = stationPresetsById,
        stationLabelsFallback = stationLabelsFallback,
      )
    } else {
      "None"
    }
    val inheritedSetupNotesHint = if (item.itemType == TemplateItemType.EXACT_EXERCISE) {
      canonicalEx?.setupNotes?.takeIf { it.isNotBlank() }
    } else {
      null
    }
    val isSetupNotesOverridden = item.itemType == TemplateItemType.EXACT_EXERCISE &&
      item.setupNotesOverride != null
    val setupNotesText = item.setupNotesOverride.orEmpty()

    val totalRows = max(1, item.targetSetCount) + max(0, item.warmupSetCount)
    var warmupNum = 0
    var workingNum = 0
    val goalLabel = formatGoalRangeLabel(reactive, minVal, maxVal)
    val plannedRows = List(totalRows) { idx ->
      val isWarmup = item.warmupFlags.getOrElse(idx) { idx < item.warmupSetCount }
      val label = if (isWarmup) "W${++warmupNum}" else "Set ${++workingNum}"
      PlannedSetRowPreviewUi(
        rowIndex = idx,
        label = label,
        isWarmup = isWarmup,
        goalLabel = if (isWarmup) "Warmup" else goalLabel,
      )
    }

    return TemplateBuilderItemUi(
      localId = item.localId,
      persistedId = item.persistedId,
      itemType = item.itemType,
      exerciseId = item.exerciseId,
      slotFamilyId = item.slotFamilyId,
      title = title,
      subtitle = subtitle,
      reactiveDimension = reactive,
      isSteadyStateCardio = isSteadyCardio,
      targetZone = item.targetZone,
      stationLabel = stationLabel,
      isStationOverridden = isStationOverridden,
      setupNotesText = setupNotesText,
      inheritedSetupNotesHint = inheritedSetupNotesHint,
      isSetupNotesOverridden = isSetupNotesOverridden,
      isHiddenExercise = exerciseWithVersion?.exercise?.isHidden == true,
      slotMajorMuscle = item.slotMajorMuscle,
      slotSubRegion = item.slotSubRegion,
      slotMovementVerb = item.slotMovementVerb,
      customSectionTitle = item.customSectionTitle,
      targetSetCount = item.targetSetCount,
      setCountError = setCountError,
      reactiveGoalMinText = item.reactiveGoalMinText,
      reactiveGoalMaxText = item.reactiveGoalMaxText,
      reactiveRangeError = reactiveRangeError,
      warmupSetCount = item.warmupSetCount,
      plannedSetRows = plannedRows,
      restSecondsOverride = item.restSecondsOverride,
      effectiveRestSeconds = effectiveRest,
      needsStationDefaultPrompt = needsStationDefaultPrompt,
    )
  }

  fun resolveReactiveDimension(
    itemType: TemplateItemType,
    exerciseId: String?,
    slotFamilyId: String?,
    slotMajorMuscle: MajorMuscleGroup?,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
  ): ReactiveDimension = when (itemType) {
    TemplateItemType.EXACT_EXERCISE ->
      exerciseId?.let { exercisesById[it]?.activeVersion?.measurementProfile?.reactiveDimension }
        ?: ReactiveDimension.REPS
    TemplateItemType.FAMILY_SLOT ->
      slotFamilyId?.let { familiesById[it]?.reactiveDimension } ?: ReactiveDimension.REPS
    TemplateItemType.MUSCLE_SLOT ->
      if (slotMajorMuscle == MajorMuscleGroup.CARDIO) ReactiveDimension.DURATION else ReactiveDimension.REPS
  }

  fun formatGoalInput(value: Int, reactive: ReactiveDimension): String =
    if (reactive == ReactiveDimension.DURATION) {
      UnitFormatters.formatDurationMmSs(value)
    } else {
      value.toString()
    }

  private fun formatSubtitle(
    item: EditableTemplateItem,
    exerciseWithVersion: ExerciseWithActiveVersion?,
    family: ExerciseFamily?,
  ): String = when (item.itemType) {
    TemplateItemType.EXACT_EXERCISE -> {
      val ex = exerciseWithVersion?.exercise
      if (ex == null) {
        "Missing catalog entry"
      } else {
        val zoneSuffix = item.targetZone?.let { " · ${it.shortLabel()}" } ?: ""
        "${ex.movementVerb.name.lowercase().replaceFirstChar(Char::uppercase)} · ${ex.equipmentType.displayLabel()}$zoneSuffix"
      }
    }
    TemplateItemType.FAMILY_SLOT -> {
      val zoneSuffix = item.targetZone?.let { " · ${it.shortLabel()}" } ?: ""
      if (family == null) {
        "Movement Family Slot$zoneSuffix"
      } else {
        "${family.primaryMuscle.displayName} · ${reactiveLabel(family.reactiveDimension)}$zoneSuffix"
      }
    }
    TemplateItemType.MUSCLE_SLOT -> listOfNotNull(
      item.slotMajorMuscle?.displayName,
      item.slotSubRegion?.name,
      item.slotMovementVerb?.name?.lowercase()?.replaceFirstChar(Char::uppercase),
    ).joinToString(" · ")
  }

  private fun formatGoalRangeLabel(
    reactive: ReactiveDimension,
    minVal: Int?,
    maxVal: Int?,
  ): String {
    if (minVal == null || maxVal == null || minVal > maxVal) return "Invalid range"
    return when (reactive) {
      ReactiveDimension.DURATION -> {
        val minStr = UnitFormatters.formatDurationMmSs(minVal)
        if (minVal == maxVal) minStr else "$minStr–${UnitFormatters.formatDurationMmSs(maxVal)}"
      }
      ReactiveDimension.DISTANCE -> if (minVal == maxVal) "$minVal m" else "$minVal–$maxVal m"
      ReactiveDimension.CYCLES -> if (minVal == maxVal) "$minVal cycles" else "$minVal–$maxVal cycles"
      ReactiveDimension.REPS -> if (minVal == maxVal) "$minVal reps" else "$minVal–$maxVal reps"
    }
  }

  private fun buildRangeError(
    reactive: ReactiveDimension,
    minVal: Int?,
    maxVal: Int?,
  ): String? {
    val noun = when (reactive) {
      ReactiveDimension.REPS -> "reps"
      ReactiveDimension.DURATION -> "duration"
      ReactiveDimension.DISTANCE -> "distance"
      ReactiveDimension.CYCLES -> "cycles"
    }
    return when {
      minVal == null || maxVal == null -> if (reactive == ReactiveDimension.DURATION) {
        "Enter duration (mm:ss or seconds) for min and max."
      } else {
        "Enter whole numbers for min and max $noun."
      }
      minVal < 1 || maxVal < 1 -> "Min and max $noun must be >= 1."
      minVal > maxVal -> "Min $noun ($minVal) cannot exceed max $noun ($maxVal)."
      else -> null
    }
  }

  private fun reactiveLabel(dim: ReactiveDimension): String = when (dim) {
    ReactiveDimension.REPS -> "Reps"
    ReactiveDimension.DURATION -> "Duration"
    ReactiveDimension.DISTANCE -> "Distance"
    ReactiveDimension.CYCLES -> "Cycles"
  }

  private fun resolveStationLabel(
    overrideId: String?,
    defaultId: String?,
    stationPresetsById: Map<String, StationPreset>,
    stationLabelsFallback: Map<String, String>,
  ): String {
    fun lookup(id: String): String =
      stationPresetsById[id]?.name ?: stationLabelsFallback[id] ?: id
    return when {
      overrideId != null -> lookup(overrideId)
      defaultId != null -> "${lookup(defaultId)} (Default)"
      else -> "None"
    }
  }
}
