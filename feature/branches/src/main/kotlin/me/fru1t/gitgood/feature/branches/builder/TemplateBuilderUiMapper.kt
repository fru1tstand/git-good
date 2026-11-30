package me.fru1t.gitgood.feature.branches.builder

import kotlin.math.max
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType

internal data class EditableTemplateItem(
  val localId: String,
  val persistedId: String? = null,
  val itemType: TemplateItemType,
  val exerciseId: String? = null,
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
  val supersetGroupId: String? = null,
)

internal object TemplateBuilderUiMapper {

  private const val SECONDS_PER_SET = 45
  private const val TRANSITION_SECONDS_PER_EX = 120

  fun fromStoredItem(item: TemplateItem, localId: String): EditableTemplateItem =
    EditableTemplateItem(
      localId = localId,
      persistedId = item.id,
      itemType = item.itemType,
      exerciseId = item.exerciseId,
      slotMajorMuscle = item.slotMajorMuscleId,
      slotSubRegion = item.slotSubRegionId,
      slotMovementVerb = item.slotMovementVerb,
      customSectionTitle = item.customSectionTitle.orEmpty(),
      targetSetCount = item.targetSetCount,
      reactiveGoalMinText = item.reactiveGoalMin.toString(),
      reactiveGoalMaxText = item.reactiveGoalMax.toString(),
      warmupSetCount = item.warmupSetCount,
      warmupFlags = item.warmupFlags,
      restSecondsOverride = item.restSecondsOverride,
      supersetGroupId = item.supersetGroupId,
    )

  fun mapContent(
    name: String,
    items: List<EditableTemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    defaultRestSeconds: Int,
    hasUnsavedChanges: Boolean,
    isSubmitting: Boolean,
  ): TemplateBuilderContent {
    val nameError = if (name.isBlank()) "Template name is required." else null
    val mappedItems = items.mapIndexed { idx, item ->
      mapItem(
        item = item,
        hasNext = idx < items.lastIndex,
        exercisesById = exercisesById,
        defaultRestSeconds = defaultRestSeconds,
      )
    }
    val targetedMuscles = deriveTargetedMuscles(items, exercisesById)
    val estimatedMinutes = estimateDurationMinutes(items, exercisesById, defaultRestSeconds)

    val itemError = mappedItems.firstNotNullOfOrNull { it.setCountError ?: it.reactiveRangeError }
    val validationSummary = when {
      nameError != null -> nameError
      items.isEmpty() -> "Add at least 1 exercise or muscle slot."
      itemError != null -> itemError
      else -> null
    }
    val isSaveEnabled = validationSummary == null && !isSubmitting

    return TemplateBuilderContent(
      name = name,
      nameError = nameError,
      items = mappedItems,
      targetedMuscles = targetedMuscles,
      estimatedDurationMinutes = estimatedMinutes,
      hasUnsavedChanges = hasUnsavedChanges,
      validationErrorSummary = validationSummary,
      isSaveEnabled = isSaveEnabled,
    )
  }

  fun toDraft(
    templateId: String?,
    name: String,
    items: List<EditableTemplateItem>,
  ): TemplateDraft? {
    if (name.isBlank() || items.isEmpty()) return null
    val draftItems = mutableListOf<TemplateItemDraft>()
    for (item in items) {
      val minVal = item.reactiveGoalMinText.trim().toIntOrNull() ?: return null
      val maxVal = item.reactiveGoalMaxText.trim().toIntOrNull() ?: return null
      if (item.targetSetCount < 1 || minVal < 1 || minVal > maxVal) return null
      val totalRows = item.targetSetCount + item.warmupSetCount
      val normalizedFlags = List(totalRows) { idx ->
        item.warmupFlags.getOrElse(idx) { idx < item.warmupSetCount }
      }
      draftItems += TemplateItemDraft(
        id = item.persistedId,
        itemType = item.itemType,
        exerciseId = item.exerciseId,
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
        supersetGroupId = item.supersetGroupId,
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
    else -> "Failed to save workout template."
  }

  private fun mapItem(
    item: EditableTemplateItem,
    hasNext: Boolean,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    defaultRestSeconds: Int,
  ): TemplateBuilderItemUi {
    val exerciseWithVersion = item.exerciseId?.let { exercisesById[it] }
    val title = when (item.itemType) {
      TemplateItemType.EXACT_EXERCISE ->
        exerciseWithVersion?.exercise?.canonicalName ?: "Unknown Exercise (${item.exerciseId ?: "?"})"

      TemplateItemType.MUSCLE_SLOT ->
        "Muscle Slot: ${item.slotMajorMuscle?.name ?: "UNSET"}"
    }
    val subtitle = when (item.itemType) {
      TemplateItemType.EXACT_EXERCISE -> {
        val ex = exerciseWithVersion?.exercise
        if (ex == null) {
          "Missing catalog entry"
        } else {
          "${ex.movementVerb.name} · ${ex.equipmentType.name}"
        }
      }

      TemplateItemType.MUSCLE_SLOT -> {
        listOfNotNull(
          item.slotMajorMuscle?.name,
          item.slotSubRegion?.name,
          item.slotMovementVerb?.name,
        ).joinToString(" · ")
      }
    }

    val minVal = item.reactiveGoalMinText.trim().toIntOrNull()
    val maxVal = item.reactiveGoalMaxText.trim().toIntOrNull()
    val reactiveRangeError = when {
      minVal == null || maxVal == null -> "Enter whole numbers for min and max reps."
      minVal < 1 || maxVal < 1 -> "Min and max reps must be >= 1."
      minVal > maxVal -> "Min reps ($minVal) cannot exceed max reps ($maxVal)."
      else -> null
    }
    val setCountError = if (item.targetSetCount < 1) "Working sets must be >= 1." else null
    val effectiveRest = item.restSecondsOverride
      ?: exerciseWithVersion?.exercise?.defaultRestSeconds
      ?: defaultRestSeconds

    val totalRows = max(1, item.targetSetCount) + max(0, item.warmupSetCount)
    var warmupNum = 0
    var workingNum = 0
    val goalLabel = if (minVal != null && maxVal != null && minVal <= maxVal) {
      "$minVal–$maxVal"
    } else {
      "Invalid range"
    }
    val plannedRows = List(totalRows) { idx ->
      val isWarmup = item.warmupFlags.getOrElse(idx) { idx < item.warmupSetCount }
      val label = if (isWarmup) {
        warmupNum += 1
        "W$warmupNum"
      } else {
        workingNum += 1
        "Set $workingNum"
      }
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
      title = title,
      subtitle = subtitle,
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
      supersetGroupId = item.supersetGroupId,
      canPairWithNext = hasNext,
      isGroupedInSuperset = item.supersetGroupId != null,
    )
  }

  private fun deriveTargetedMuscles(
    items: List<EditableTemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): List<MajorMuscleGroup> {
    val result = LinkedHashSet<MajorMuscleGroup>()
    for (item in items) {
      when (item.itemType) {
        TemplateItemType.EXACT_EXERCISE -> {
          val version = item.exerciseId?.let { exercisesById[it]?.activeVersion } ?: continue
          result.addAll(version.majorSubregionRatios.primaryMuscles())
        }

        TemplateItemType.MUSCLE_SLOT -> {
          item.slotMajorMuscle?.let { result.add(it) }
        }
      }
    }
    return result.toList()
  }

  private fun estimateDurationMinutes(
    items: List<EditableTemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    defaultRestSeconds: Int,
  ): Int {
    if (items.isEmpty()) return 0
    val totalSeconds = items.sumOf { item ->
      val exRest = item.exerciseId?.let { exercisesById[it]?.exercise?.defaultRestSeconds }
      val restSec = item.restSecondsOverride ?: exRest ?: defaultRestSeconds
      val totalSets = max(0, item.targetSetCount) + max(0, item.warmupSetCount)
      val restIntervals = max(0, item.targetSetCount - 1)
      totalSets * SECONDS_PER_SET + restIntervals * max(0, restSec) + TRANSITION_SECONDS_PER_EX
    }
    return max(1, (totalSeconds / 60.0).roundToInt())
  }
}
