package me.fru1t.gitgood.feature.branches.builder

import androidx.lifecycle.SavedStateHandle
import androidx.navigation.toRoute
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.ReactiveDimension

/** Resolves rotation context and computes live single-workout + rotation balance previews. */
internal object TemplateBuilderRotationHelper {

  data class RouteArgs(
    val templateId: String?,
    val branchId: String?,
    val contextTemplateIds: List<String>,
    val fromRotationBuilder: Boolean = false,
    val contextRotationName: String? = null,
  )

  data class RotationContext(
    val branchId: String?,
    val name: String,
    val otherTemplates: List<WorkoutTemplateWithItems>,
    val focusOverrides: Map<MajorMuscleGroup, FocusPriority>,
  )

  fun parseRouteArgs(savedStateHandle: SavedStateHandle): RouteArgs {
    val route = runCatching { savedStateHandle.toRoute<NavRoute.ManualTemplateBuilder>() }.getOrNull()
    val templateId = savedStateHandle.get<String>("templateId") ?: route?.templateId
    val branchId = savedStateHandle.get<String>("branchId") ?: route?.branchId
    val csv = savedStateHandle.get<String>("contextTemplateIdsCsv") ?: route?.contextTemplateIdsCsv
    val fromRotationBuilder = savedStateHandle.get<Boolean>("fromRotationBuilder")
      ?: route?.fromRotationBuilder
      ?: false
    val contextRotationName = savedStateHandle.get<String>("contextRotationName")
      ?: route?.contextRotationName
    val contextIds = csv.orEmpty()
      .split(',')
      .map { it.trim() }
      .filter { it.isNotEmpty() }
    return RouteArgs(
      templateId = templateId,
      branchId = branchId,
      contextTemplateIds = contextIds,
      fromRotationBuilder = fromRotationBuilder,
      contextRotationName = contextRotationName,
    )
  }

  suspend fun resolveRotationContext(
    args: RouteArgs,
    branchTemplateStore: BranchTemplateStore,
    preferencesStore: PreferencesStore,
  ): RotationContext? {
    val branches = branchTemplateStore.observeBranches().first()
    val standalone = branchTemplateStore.observeStandaloneTemplates().first()
    val prefs = preferencesStore.getPreferences()

    val allTemplatesById = LinkedHashMap<String, WorkoutTemplateWithItems>()
    branches.flatMap { it.templates }.forEach { allTemplatesById[it.template.id] = it }
    standalone.forEach { allTemplatesById[it.template.id] = it }

    if (args.fromRotationBuilder || args.contextTemplateIds.isNotEmpty()) {
      val targetBranch = args.branchId?.let { id ->
        branches.firstOrNull { it.branch.id == id } ?: branchTemplateStore.getBranch(id)
      }
      val otherTemplates = args.contextTemplateIds
        .filter { it != args.templateId }
        .mapNotNull { allTemplatesById[it] }
      val name = args.contextRotationName?.takeIf { it.isNotBlank() }
        ?: targetBranch?.branch?.name
        ?: "New Rotation"
      return RotationContext(
        branchId = targetBranch?.branch?.id ?: args.branchId,
        name = name,
        otherTemplates = otherTemplates,
        focusOverrides = targetBranch?.branch?.perMuscleFocusOverrides.orEmpty(),
      )
    }

    if (args.branchId != null) {
      val targetBranch = branches.firstOrNull { it.branch.id == args.branchId }
        ?: branchTemplateStore.getBranch(args.branchId)
      if (targetBranch != null) {
        return RotationContext(
          branchId = targetBranch.branch.id,
          name = targetBranch.branch.name,
          otherTemplates = targetBranch.templates.filter { it.template.id != args.templateId },
          focusOverrides = targetBranch.branch.perMuscleFocusOverrides,
        )
      }
    }

    if (args.templateId != null) {
      val owningBranches = branches.filter { b ->
        b.templates.any { it.template.id == args.templateId }
      }
      val preferred = owningBranches.firstOrNull { it.branch.id == prefs.activeBranchId }
        ?: owningBranches.firstOrNull()
      if (preferred != null) {
        return RotationContext(
          branchId = preferred.branch.id,
          name = preferred.branch.name,
          otherTemplates = preferred.templates.filter { it.template.id != args.templateId },
          focusOverrides = preferred.branch.perMuscleFocusOverrides,
        )
      }
    }

    val activeBranch = prefs.activeBranchId?.let { activeId ->
      branches.firstOrNull { it.branch.id == activeId } ?: branchTemplateStore.getBranch(activeId)
    } ?: return null

    return RotationContext(
      branchId = activeBranch.branch.id,
      name = activeBranch.branch.name,
      otherTemplates = activeBranch.templates.filter { it.template.id != args.templateId },
      focusOverrides = activeBranch.branch.perMuscleFocusOverrides,
    )
  }

  fun toLenientDraft(
    templateId: String?,
    name: String,
    items: List<EditableTemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
  ): TemplateDraft {
    val draftItems = items.map { item ->
      val reactive = TemplateBuilderItemMapper.resolveReactiveDimension(
        itemType = item.itemType,
        exerciseId = item.exerciseId,
        slotFamilyId = item.slotFamilyId,
        slotMajorMuscle = item.slotMajorMuscle,
        exercisesById = exercisesById,
        familiesById = familiesById,
      )
      val defaultMin = if (reactive == ReactiveDimension.DURATION) 60 else 8
      val parsedMin = TemplateDurationEstimator.parseReactiveGoal(item.reactiveGoalMinText, reactive)
        ?.takeIf { it >= 1 } ?: defaultMin
      val parsedMax = TemplateDurationEstimator.parseReactiveGoal(item.reactiveGoalMaxText, reactive)
        ?.takeIf { it >= parsedMin } ?: parsedMin
      val targetSets = item.targetSetCount.coerceAtLeast(1)
      val totalRows = targetSets + item.warmupSetCount.coerceAtLeast(0)
      TemplateItemDraft(
        id = item.persistedId,
        itemType = item.itemType,
        exerciseId = item.exerciseId,
        slotFamilyId = item.slotFamilyId,
        slotMajorMuscleId = item.slotMajorMuscle,
        slotSubRegionId = item.slotSubRegion,
        slotMovementVerb = item.slotMovementVerb,
        customSectionTitle = item.customSectionTitle.trim().takeIf { it.isNotEmpty() },
        targetSetCount = targetSets,
        reactiveGoalMin = parsedMin,
        reactiveGoalMax = parsedMax,
        warmupSetCount = item.warmupSetCount.coerceAtLeast(0),
        warmupFlags = List(totalRows) { idx ->
          item.warmupFlags.getOrElse(idx) { idx < item.warmupSetCount }
        },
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
      name = name.trim().ifEmpty { "Workout" },
      items = draftItems,
    )
  }

  suspend fun computePreviews(
    templateId: String?,
    name: String,
    items: List<EditableTemplateItem>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
    rotationContext: RotationContext?,
    manageBranchCycleUseCase: ManageBranchCycleUseCase,
  ): Pair<BalancePreview?, BalancePreview?> {
    val currentDraft = toLenientDraft(templateId, name, items, exercisesById, familiesById)
    val workoutPreview = if (currentDraft.items.isEmpty()) {
      null
    } else {
      manageBranchCycleUseCase.computeBalancePreview(templates = listOf(currentDraft))
    }
    val rotationPreview = if (rotationContext == null) {
      null
    } else {
      val otherById = rotationContext.otherTemplates.associateBy { it.template.id }
      val otherDrafts = BranchBuilderUiMapper.toTemplateDrafts(
        orderedTemplateIds = rotationContext.otherTemplates.map { it.template.id },
        templatesById = otherById,
      )
      val combined = if (currentDraft.items.isEmpty()) otherDrafts else otherDrafts + currentDraft
      manageBranchCycleUseCase.computeBalancePreview(
        templates = combined,
        focusOverrides = rotationContext.focusOverrides,
      )
    }
    return workoutPreview to rotationPreview
  }
}
