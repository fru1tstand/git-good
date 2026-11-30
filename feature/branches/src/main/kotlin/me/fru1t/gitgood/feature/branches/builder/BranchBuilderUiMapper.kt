package me.fru1t.gitgood.feature.branches.builder

import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType

internal object BranchBuilderUiMapper {

  const val MIN_TEMPLATES = 2
  const val MAX_TEMPLATES = 7

  private const val SECONDS_PER_SET = 45
  private const val TRANSITION_SECONDS_PER_EX = 120

  fun mapContent(
    name: String,
    orderedTemplateIds: List<String>,
    templatesById: Map<String, WorkoutTemplateWithItems>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    defaultRestSeconds: Int,
    isEditingActiveBranch: Boolean,
    focusOverrides: Map<MajorMuscleGroup, FocusPriority>,
    balancePreview: BalancePreview?,
    isComputingPreview: Boolean,
    hasUnsavedChanges: Boolean,
    isSubmitting: Boolean,
  ): BranchBuilderContent {
    val nameError = if (name.isBlank()) "Branch name is required." else null
    val attached = orderedTemplateIds.mapNotNull { id -> templatesById[id] }
    val count = attached.size
    val templateCountError = when {
      count < MIN_TEMPLATES ->
        "Add between $MIN_TEMPLATES and $MAX_TEMPLATES Workout Templates ($count/$MIN_TEMPLATES minimum)."

      count > MAX_TEMPLATES ->
        "Branch can contain at most $MAX_TEMPLATES Workout Templates ($count/$MAX_TEMPLATES maximum)."

      else -> null
    }

    val attachedRows = attached.mapIndexed { idx, tpl ->
      val muscles = deriveTargetedMuscles(tpl.items, exercisesById)
      val duration = estimateDurationMinutes(tpl.items, exercisesById, defaultRestSeconds)
      BranchBuilderTemplateRowUi(
        templateId = tpl.template.id,
        orderNumber = idx + 1,
        name = tpl.template.name,
        exerciseCountLabel = "${tpl.items.size} exercises",
        targetedMusclesLabel = formatMuscles(muscles),
        estimatedDurationLabel = "~$duration min",
      )
    }

    val attachedSet = orderedTemplateIds.toSet()
    val attachable = templatesById.values
      .filterNot { it.template.id in attachedSet }
      .sortedBy { it.template.name.lowercase() }
      .map { tpl ->
        val muscles = deriveTargetedMuscles(tpl.items, exercisesById)
        AttachableTemplateOptionUi(
          templateId = tpl.template.id,
          name = tpl.template.name,
          exerciseCountLabel = "${tpl.items.size} exercises",
          targetedMusclesLabel = formatMuscles(muscles),
        )
      }

    val isSaveEnabled = nameError == null &&
      templateCountError == null &&
      !isSubmitting

    return BranchBuilderContent(
      name = name,
      nameError = nameError,
      attachedTemplates = attachedRows,
      availableTemplatesToAttach = attachable,
      templateCountError = templateCountError,
      canAddMoreTemplates = count < MAX_TEMPLATES,
      isEditingActiveBranchCycleNote = isEditingActiveBranch,
      focusOverrides = focusOverrides,
      balancePreview = mapBalancePreview(balancePreview, isComputingPreview),
      hasUnsavedChanges = hasUnsavedChanges,
      isSaveEnabled = isSaveEnabled,
    )
  }

  fun toTemplateDrafts(
    orderedTemplateIds: List<String>,
    templatesById: Map<String, WorkoutTemplateWithItems>,
  ): List<TemplateDraft> = orderedTemplateIds.mapNotNull { id ->
    val tpl = templatesById[id] ?: return@mapNotNull null
    TemplateDraft(
      templateId = tpl.template.id,
      name = tpl.template.name,
      items = tpl.items.map { item ->
        TemplateItemDraft(
          id = item.id,
          itemType = item.itemType,
          exerciseId = item.exerciseId,
          slotMajorMuscleId = item.slotMajorMuscleId,
          slotSubRegionId = item.slotSubRegionId,
          slotMovementVerb = item.slotMovementVerb,
          customSectionTitle = item.customSectionTitle,
          targetSetCount = item.targetSetCount,
          reactiveGoalMin = item.reactiveGoalMin,
          reactiveGoalMax = item.reactiveGoalMax,
          warmupSetCount = item.warmupSetCount,
          warmupFlags = item.warmupFlags,
          restSecondsOverride = item.restSecondsOverride,
          supersetGroupId = item.supersetGroupId,
        )
      },
    )
  }

  fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> "${error.field}: ${error.reason}"
    is AppError.InvariantBlocked -> error.reason
    is AppError.NotFound -> "${error.entity} not found"
    else -> "Failed to save branch."
  }

  private fun mapBalancePreview(
    preview: BalancePreview?,
    isComputing: Boolean,
  ): BalancePreviewUi {
    if (preview == null) {
      return BalancePreviewUi(isComputing = isComputing)
    }
    val nonagonRows = MajorMuscleGroup.entries.map { muscle ->
      val projPct = ((preview.projectedMuscleShares[muscle] ?: 0.0) * 100.0).roundToInt()
      val tgtPct = ((preview.targetMuscleShares[muscle] ?: muscle.defaultNonagonShare) * 100.0).roundToInt()
      val score = (preview.nonagonProjectedScores[muscle] ?: 0.0).coerceIn(0.0, 2.0)
      NonagonMusclePreviewRowUi(
        muscle = muscle,
        projectedPercentLabel = "$projPct%",
        targetPercentLabel = "$tgtPct%",
        scoreNormalized = score.toFloat(),
        scoreLabel = String.format(Locale.US, "%.2fx", score),
      )
    }
    val subRegionGroups = MajorMuscleGroup.entries.mapNotNull { muscle ->
      val items = preview.subRegionPreviews[muscle].orEmpty()
      if (items.isEmpty()) return@mapNotNull null
      SubRegionGroupPreviewUi(
        muscle = muscle,
        rows = items.map { item ->
          SubRegionRowUi(
            subRegion = item.subRegion,
            projectedPercentLabel = "${(item.projectedShare * 100.0).roundToInt()}%",
            targetPercentLabel = "${(item.targetShare * 100.0).roundToInt()}%",
          )
        },
      )
    }
    return BalancePreviewUi(
      isComputing = isComputing,
      nonagonRows = nonagonRows,
      subRegionGroups = subRegionGroups,
      suggestions = preview.suggestions,
    )
  }

  private fun deriveTargetedMuscles(
    items: List<TemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): List<MajorMuscleGroup> {
    val result = LinkedHashSet<MajorMuscleGroup>()
    for (item in items) {
      when (item.itemType) {
        TemplateItemType.EXACT_EXERCISE -> {
          val version = item.exerciseId?.let { exercisesById[it]?.activeVersion } ?: continue
          result.addAll(version.majorSubregionRatios.primaryMuscles())
        }

        TemplateItemType.MUSCLE_SLOT -> item.slotMajorMuscleId?.let { result.add(it) }
      }
    }
    return result.toList()
  }

  private fun estimateDurationMinutes(
    items: List<TemplateItem>,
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

  private fun formatMuscles(muscles: List<MajorMuscleGroup>): String =
    if (muscles.isEmpty()) {
      "General"
    } else {
      muscles.joinToString(", ") { it.name.lowercase().replaceFirstChar { ch -> ch.uppercaseChar() } }
    }
}
