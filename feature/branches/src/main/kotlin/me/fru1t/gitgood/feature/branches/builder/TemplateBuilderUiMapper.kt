package me.fru1t.gitgood.feature.branches.builder

import java.util.Locale
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.UnitFormatters

internal data class EditableTemplateItem(
  val localId: String,
  val persistedId: String? = null,
  val itemType: TemplateItemType,
  val exerciseId: String? = null,
  val slotFamilyId: String? = null,
  val slotMajorMuscle: MajorMuscleGroup? = null,
  val slotSubRegion: MuscleSubRegion? = null,
  val slotMovementVerb: MovementVerb? = null,
  val customSectionTitle: String = "",
  val targetSetCount: Int = 3,
  val reactiveGoalMinText: String = "8",
  val reactiveGoalMaxText: String = "12",
  val warmupSetCount: Int = 0,
  val warmupFlags: List<Boolean> = emptyList(),
  val restSecondsOverride: Int? = null,
  val targetZone: CardioZone? = null,
  val stationPresetOverrideId: String? = null,
  val setupNotesOverride: String? = null,
  val needsStationDefaultPrompt: Boolean = false,
  val originSlotMajorMuscle: MajorMuscleGroup? = null,
)

internal object TemplateBuilderUiMapper {

  fun fromStoredItem(
    item: TemplateItem,
    localId: String,
    exercisesById: Map<String, ExerciseWithActiveVersion> = emptyMap(),
    familiesById: Map<String, ExerciseFamily> = emptyMap(),
  ): EditableTemplateItem {
    val reactive = TemplateBuilderItemMapper.resolveReactiveDimension(
      itemType = item.itemType,
      exerciseId = item.exerciseId,
      slotFamilyId = item.slotFamilyId,
      slotMajorMuscle = item.slotMajorMuscleId,
      exercisesById = exercisesById,
      familiesById = familiesById,
    )
    return EditableTemplateItem(
      localId = localId,
      persistedId = item.id,
      itemType = item.itemType,
      exerciseId = item.exerciseId,
      slotFamilyId = item.slotFamilyId,
      slotMajorMuscle = item.slotMajorMuscleId,
      slotSubRegion = item.slotSubRegionId,
      slotMovementVerb = item.slotMovementVerb,
      customSectionTitle = item.customSectionTitle.orEmpty(),
      targetSetCount = item.targetSetCount,
      reactiveGoalMinText = TemplateBuilderItemMapper.formatGoalInput(item.reactiveGoalMin, reactive),
      reactiveGoalMaxText = TemplateBuilderItemMapper.formatGoalInput(item.reactiveGoalMax, reactive),
      warmupSetCount = item.warmupSetCount,
      warmupFlags = item.warmupFlags,
      restSecondsOverride = item.restSecondsOverride,
      targetZone = item.targetZone,
      stationPresetOverrideId = item.stationPresetOverrideId,
      setupNotesOverride = item.setupNotesOverride,
      needsStationDefaultPrompt = item.needsStationDefaultPrompt,
    )
  }

  fun mapContent(
    name: String,
    items: List<EditableTemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily> = emptyMap(),
    defaultRestSeconds: Int,
    hasUnsavedChanges: Boolean,
    isSubmitting: Boolean,
    workoutBalancePreview: BalancePreview? = null,
    rotationBalancePreview: BalancePreview? = null,
    rotationContextName: String? = null,
    hasRotationContext: Boolean = false,
    isComputingPreview: Boolean = false,
    stationPresetsById: Map<String, StationPreset> = emptyMap(),
    stationLabelsFallback: Map<String, String> = emptyMap(),
  ): TemplateBuilderContent {
    val nameError = if (name.isBlank()) "Workout name is required." else null
    val mappedItems = items.map { item ->
      TemplateBuilderItemMapper.mapItem(
        item = item,
        exercisesById = exercisesById,
        familiesById = familiesById,
        defaultRestSeconds = defaultRestSeconds,
        stationPresetsById = stationPresetsById,
        stationLabelsFallback = stationLabelsFallback,
      )
    }
    val targetedMuscles = deriveTargetedMuscles(items, exercisesById, familiesById)
    val timeEstimate = TemplateDurationEstimator.estimateDetailsFromEditable(
      items = items,
      exercisesById = exercisesById,
      familiesById = familiesById,
      defaultRestSeconds = defaultRestSeconds,
    )

    val itemError = mappedItems.firstNotNullOfOrNull { it.setCountError ?: it.reactiveRangeError }
    val validationSummary = when {
      items.isEmpty() -> "Add at least 1 exercise or slot."
      itemError != null -> itemError
      nameError != null -> nameError
      else -> null
    }
    val isSaveEnabled = items.isNotEmpty() && itemError == null && !isSubmitting

    val mappedWorkoutBalance = if (items.isEmpty()) {
      BalancePreviewUi(isComputing = isComputingPreview)
    } else {
      BranchBuilderUiMapper.mapBalancePreview(workoutBalancePreview, isComputingPreview)
    }
    val mappedRotationBalance = if (hasRotationContext) {
      BranchBuilderUiMapper.mapBalancePreview(rotationBalancePreview, isComputingPreview)
    } else {
      null
    }

    return TemplateBuilderContent(
      name = name,
      nameError = nameError,
      items = mappedItems,
      targetedMuscles = targetedMuscles,
      estimatedDurationMinutes = timeEstimate.totalMinutes,
      estimatedTotalRestSeconds = timeEstimate.totalRestSeconds,
      estimatedTimeLabel = formatEstimatedTimeLabel(timeEstimate.totalMinutes),
      totalRestTimeLabel = UnitFormatters.formatDuration(timeEstimate.totalRestSeconds),
      workoutBalancePreview = mappedWorkoutBalance,
      rotationBalancePreview = mappedRotationBalance,
      rotationContextName = rotationContextName,
      hasRotationContext = hasRotationContext,
      hasUnsavedChanges = hasUnsavedChanges,
      validationErrorSummary = validationSummary,
      isSaveEnabled = isSaveEnabled,
    )
  }

  fun formatEstimatedTimeLabel(minutes: Int): String {
    if (minutes <= 0) return "0m"
    if (minutes < 60) return "~${minutes}m"
    val hours = minutes / 60
    val rem = minutes % 60
    return String.format(Locale.US, "~%02d:%02d", hours, rem)
  }

  fun toDraft(
    templateId: String?,
    name: String,
    items: List<EditableTemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion> = emptyMap(),
    familiesById: Map<String, ExerciseFamily> = emptyMap(),
  ): TemplateDraft? {
    if (name.isBlank() || items.isEmpty()) return null
    val draftItems = mutableListOf<TemplateItemDraft>()
    for (item in items) {
      val reactive = TemplateBuilderItemMapper.resolveReactiveDimension(
        itemType = item.itemType,
        exerciseId = item.exerciseId,
        slotFamilyId = item.slotFamilyId,
        slotMajorMuscle = item.slotMajorMuscle,
        exercisesById = exercisesById,
        familiesById = familiesById,
      )
      val minVal = TemplateDurationEstimator.parseReactiveGoal(item.reactiveGoalMinText, reactive) ?: return null
      val maxVal = TemplateDurationEstimator.parseReactiveGoal(item.reactiveGoalMaxText, reactive) ?: return null
      if (item.targetSetCount < 1 || minVal < 1 || minVal > maxVal) return null
      val totalRows = item.targetSetCount + item.warmupSetCount
      val normalizedFlags = List(totalRows) { idx ->
        item.warmupFlags.getOrElse(idx) { idx < item.warmupSetCount }
      }
      draftItems += TemplateItemDraft(
        id = item.persistedId,
        itemType = item.itemType,
        exerciseId = item.exerciseId,
        slotFamilyId = item.slotFamilyId,
        slotMajorMuscleId = item.slotMajorMuscle,
        slotSubRegionId = item.slotSubRegion,
        slotMovementVerb = item.slotMovementVerb,
        customSectionTitle = item.customSectionTitle.trim().takeIf { it.isNotEmpty() },
        targetSetCount = item.targetSetCount,
        reactiveGoalMin = minVal,
        reactiveGoalMax = maxVal,
        warmupSetCount = item.warmupSetCount,
        warmupFlags = normalizedFlags,
        restSecondsOverride = item.restSecondsOverride,
        supersetGroupId = null,
        targetZone = item.targetZone,
        stationPresetOverrideId = item.stationPresetOverrideId,
        setupNotesOverride = item.setupNotesOverride?.trim()?.takeIf { it.isNotEmpty() },
        needsStationDefaultPrompt = item.needsStationDefaultPrompt,
      )
    }
    return TemplateDraft(
      templateId = templateId,
      name = name.trim(),
      items = draftItems,
    )
  }

  fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> "${error.field}: ${error.reason}"
    is AppError.InvariantBlocked -> error.reason
    is AppError.NotFound -> "${error.entity} not found"
    else -> "Failed to save workout."
  }

  private fun deriveTargetedMuscles(
    items: List<EditableTemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
  ): List<MajorMuscleGroup> {
    val result = LinkedHashSet<MajorMuscleGroup>()
    for (item in items) {
      when (item.itemType) {
        TemplateItemType.EXACT_EXERCISE -> {
          val version = item.exerciseId?.let { exercisesById[it]?.activeVersion } ?: continue
          result.addAll(version.majorSubregionRatios.primaryMuscles())
        }
        TemplateItemType.FAMILY_SLOT -> {
          item.slotFamilyId?.let { familiesById[it]?.primaryMuscle }?.let { result.add(it) }
        }
        TemplateItemType.MUSCLE_SLOT -> {
          item.slotMajorMuscle?.let { result.add(it) }
        }
      }
    }
    return result.toList()
  }
}
