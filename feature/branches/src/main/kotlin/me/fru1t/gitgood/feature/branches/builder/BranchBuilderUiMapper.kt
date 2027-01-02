package me.fru1t.gitgood.feature.branches.builder

import java.util.Locale
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.displayName

internal object BranchBuilderUiMapper {

  const val MIN_TEMPLATES = 2
  const val MAX_TEMPLATES = 7

  fun mapContent(
    name: String,
    orderedTemplateIds: List<String>,
    templatesById: Map<String, WorkoutTemplateWithItems>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily> = emptyMap(),
    defaultRestSeconds: Int,
    isEditingActiveBranch: Boolean,
    balancePreview: BalancePreview?,
    isComputingPreview: Boolean,
    hasUnsavedChanges: Boolean,
    isSubmitting: Boolean,
  ): BranchBuilderContent {
    val nameError = if (name.isBlank()) "Rotation name is required." else null
    val attached = orderedTemplateIds.mapNotNull { id -> templatesById[id] }
    val count = attached.size
    val templateCountError = when {
      count < MIN_TEMPLATES ->
        "Add at least $MIN_TEMPLATES workouts to make a rotation"

      count > MAX_TEMPLATES ->
        "$MAX_TEMPLATES workouts max per rotation"

      else -> null
    }

    val attachedRows = attached.mapIndexed { idx, tpl ->
      val muscles = deriveTargetedMuscles(tpl.items, exercisesById, familiesById)
      val duration = TemplateDurationEstimator.estimateFromStored(
        items = tpl.items,
        exercisesById = exercisesById,
        familiesById = familiesById,
        defaultRestSeconds = defaultRestSeconds,
      )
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
        val muscles = deriveTargetedMuscles(tpl.items, exercisesById, familiesById)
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
          slotFamilyId = item.slotFamilyId,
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
          supersetGroupId = null,
          targetZone = item.targetZone,
          stationPresetOverrideId = item.stationPresetOverrideId,
          setupNotesOverride = item.setupNotesOverride,
          needsStationDefaultPrompt = item.needsStationDefaultPrompt,
        )
      },
    )
  }

  fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> "${error.field}: ${error.reason}"
    is AppError.InvariantBlocked -> error.reason
    is AppError.NotFound -> "${error.entity} not found"
    else -> "Failed to save rotation."
  }

  internal fun mapBalancePreview(
    preview: BalancePreview?,
    isComputing: Boolean,
  ): BalancePreviewUi {
    if (preview == null) {
      return defaultEmptyBalancePreview(isComputing = isComputing)
    }
    val nonagonRows = MajorMuscleGroup.entries.map { muscle ->
      val projected = (preview.projectedMuscleShares[muscle] ?: 0.0).toFloat()
      val target = (preview.targetMuscleShares[muscle] ?: muscle.defaultNonagonShare).toFloat()
      val score = (preview.nonagonProjectedScores[muscle] ?: 0.0).coerceIn(0.0, 2.0)
      NonagonMusclePreviewRowUi(
        muscle = muscle,
        projectedPercentLabel = "${(projected * 100f).roundToInt()}%",
        targetPercentLabel = "${(target * 100f).roundToInt()}%",
        projectedShare = projected,
        targetShare = target,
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
          val projected = item.projectedShare.toFloat()
          val target = item.targetShare.toFloat()
          SubRegionRowUi(
            subRegion = item.subRegion,
            displayName = item.subRegion.displayName,
            projectedPercentLabel = "${(projected * 100f).roundToInt()}%",
            targetPercentLabel = "${(target * 100f).roundToInt()}%",
            projectedShare = projected,
            targetShare = target,
            isBonusOnly = item.targetShare <= 1e-6,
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

  internal fun defaultEmptyBalancePreview(isComputing: Boolean): BalancePreviewUi {
    val nonagonRows = MajorMuscleGroup.entries.map { muscle ->
      val target = muscle.defaultNonagonShare.toFloat()
      NonagonMusclePreviewRowUi(
        muscle = muscle,
        projectedPercentLabel = "0%",
        targetPercentLabel = "${(target * 100f).roundToInt()}%",
        projectedShare = 0f,
        targetShare = target,
        scoreNormalized = 0f,
        scoreLabel = "0.00x",
      )
    }
    val subRegionGroups = MajorMuscleGroup.entries.map { muscle ->
      SubRegionGroupPreviewUi(
        muscle = muscle,
        rows = MuscleSubRegion.forGroup(muscle).map { sub ->
          val target = sub.defaultShare.toFloat()
          SubRegionRowUi(
            subRegion = sub,
            displayName = sub.displayName,
            projectedPercentLabel = "0%",
            targetPercentLabel = "${(target * 100f).roundToInt()}%",
            projectedShare = 0f,
            targetShare = target,
            isBonusOnly = sub.defaultShare <= 1e-6,
          )
        },
      )
    }
    return BalancePreviewUi(
      isComputing = isComputing,
      nonagonRows = nonagonRows,
      subRegionGroups = subRegionGroups,
    )
  }

  private fun deriveTargetedMuscles(
    items: List<TemplateItem>,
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
        TemplateItemType.MUSCLE_SLOT -> item.slotMajorMuscleId?.let { result.add(it) }
      }
    }
    return result.toList()
  }

  private fun formatMuscles(muscles: List<MajorMuscleGroup>): String =
    if (muscles.isEmpty()) {
      "General"
    } else {
      muscles.joinToString(", ") { it.displayName }
    }
}
