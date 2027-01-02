package me.fru1t.gitgood.core.domain.finalization

import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import me.fru1t.gitgood.core.contracts.branches.ActiveBranchHubDetail
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.BranchWithTemplates
import me.fru1t.gitgood.core.contracts.branches.BranchesHubState
import me.fru1t.gitgood.core.contracts.branches.InactiveBranchSummary
import me.fru1t.gitgood.core.contracts.branches.LibraryWorkoutSummary
import me.fru1t.gitgood.core.contracts.branches.ObserveBranchesHubUseCase
import me.fru1t.gitgood.core.contracts.branches.StandaloneTemplateSummary
import me.fru1t.gitgood.core.contracts.branches.TemplateWithCycleStatus
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Streams active rotation open cycle progress, inactive rotations, standalone workouts, unified
 * workouts list, and active-draft status (`View 13`).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveBranchesHubUseCaseImpl @Inject constructor(
  private val branchTemplateStore: BranchTemplateStore,
  private val exerciseStore: ExerciseStore,
  private val preferencesStore: PreferencesStore,
  private val draftStore: DraftStore,
  private val dispatchers: DispatcherProvider,
) : ObserveBranchesHubUseCase {

  override fun observe(): Flow<BranchesHubState> {
    val activeCycleFlow: Flow<BranchCycleWithStates?> = preferencesStore.observePreferences()
      .flatMapLatest { prefs ->
        val activeId = prefs.activeBranchId
        if (activeId == null) flowOf(null) else branchTemplateStore.observeOpenCycle(activeId)
      }

    val baseFlow = combine(
      branchTemplateStore.observeBranches(),
      branchTemplateStore.observeStandaloneTemplates(),
      preferencesStore.observePreferences(),
      activeCycleFlow,
      draftStore.observeActiveDraft(),
    ) { branches, standalone, prefs, openCycle, activeDraft ->
      HubCoreInputs(branches, standalone, prefs, openCycle, activeDraft)
    }

    return combine(
      baseFlow,
      exerciseStore.observeCatalog(CatalogFilter(showHidden = true)),
      exerciseStore.observeFamilies(),
    ) { core, catalog, families ->
      val familiesById = families.associateBy { it.id }
      val exercisesById = catalog.associate { item ->
        val family = familiesById[item.activeVersion.familyId] ?: ExerciseFamily(
          id = item.activeVersion.familyId,
          name = item.familyName,
          primaryMuscle = item.activeVersion.majorSubregionRatios.primaryMuscleOrNull()
            ?: item.activeVersion.majorSubregionRatios.majorWeights.keys.firstOrNull()
            ?: MajorMuscleGroup.CHEST,
          reactiveDimension = item.activeVersion.measurementProfile.reactiveDimension,
        )
        item.exercise.uuid to ExerciseWithActiveVersion(
          exercise = item.exercise,
          activeVersion = item.activeVersion,
          family = family,
        )
      }

      val activeBranch = core.prefs.activeBranchId?.let { id ->
        core.branches.firstOrNull { it.branch.id == id }
      }

      val activeDetail = if (activeBranch != null && core.openCycle != null) {
        val statusByTpl = core.openCycle.templateStates.associateBy { it.templateId }
        val templatesWithStatus = activeBranch.templates.map { tplWithItems ->
          val tpl = tplWithItems.template
          val status = statusByTpl[tpl.id]?.status ?: CycleTemplateStatus.PENDING
          TemplateWithCycleStatus(
            templateId = tpl.id,
            name = tpl.name,
            status = status,
            targetedMuscleIds = BranchBalanceCalculator.deriveTargetedMuscles(
              items = tplWithItems.items,
              exercisesById = exercisesById,
              familiesById = familiesById,
            ),
            exerciseCount = tplWithItems.items.size,
            estimatedDurationMinutes = BranchBalanceCalculator.estimateTemplateDurationMinutes(
              items = tplWithItems.items,
              exercisesById = exercisesById,
              defaultRestSeconds = XpEconomyConfig.Default.fallbackRestSeconds,
              familiesById = familiesById,
            ),
            hasMuscleSlots = hasSlotItems(tplWithItems.items),
            muscleSetCounts = BranchBalanceCalculator.deriveMuscleSetCounts(
              items = tplWithItems.items,
              exercisesById = exercisesById,
              familiesById = familiesById,
            ),
          )
        }
        val nextExpectedId = templatesWithStatus
          .firstOrNull { it.status == CycleTemplateStatus.PENDING }
          ?.templateId

        ActiveBranchHubDetail(
          branch = activeBranch.branch,
          openCycle = core.openCycle.cycle,
          templatesWithStatus = templatesWithStatus,
          nextExpectedTemplateId = nextExpectedId,
        )
      } else {
        null
      }

      val inactiveBranches = core.branches
        .filter { it.branch.id != activeBranch?.branch?.id }
        .map { branch ->
          val branchWorkouts = branch.templates.map { tplWithItems ->
            toLibraryWorkoutSummary(
              tplWithItems = tplWithItems,
              exercisesById = exercisesById,
              familiesById = familiesById,
              branchId = branch.branch.id,
              branchName = branch.branch.name,
              isActiveBranch = false,
            )
          }
          InactiveBranchSummary(
            branch = branch.branch,
            templateCount = branch.templates.size,
            completedCyclesCount = branch.completedCyclesCount,
            templateNames = branch.templates.map { it.template.name },
            templates = branchWorkouts,
          )
        }

      val standaloneSummaries = core.standalone.map { tplWithItems ->
        StandaloneTemplateSummary(
          templateId = tplWithItems.template.id,
          name = tplWithItems.template.name,
          targetedMuscleIds = BranchBalanceCalculator.deriveTargetedMuscles(
            items = tplWithItems.items,
            exercisesById = exercisesById,
            familiesById = familiesById,
          ),
          exerciseCount = tplWithItems.items.size,
          estimatedDurationMinutes = BranchBalanceCalculator.estimateTemplateDurationMinutes(
            items = tplWithItems.items,
            exercisesById = exercisesById,
            defaultRestSeconds = XpEconomyConfig.Default.fallbackRestSeconds,
            familiesById = familiesById,
          ),
        )
      }

      val activeWorkouts = activeBranch?.templates.orEmpty().map { tplWithItems ->
        toLibraryWorkoutSummary(
          tplWithItems = tplWithItems,
          exercisesById = exercisesById,
          familiesById = familiesById,
          branchId = activeBranch?.branch?.id,
          branchName = activeBranch?.branch?.name,
          isActiveBranch = true,
        )
      }
      val inactiveWorkouts = inactiveBranches.flatMap { it.templates }
      val standaloneWorkouts = core.standalone.map { tplWithItems ->
        toLibraryWorkoutSummary(
          tplWithItems = tplWithItems,
          exercisesById = exercisesById,
          familiesById = familiesById,
          branchId = null,
          branchName = null,
          isActiveBranch = false,
        )
      }
      val allWorkouts = (activeWorkouts + inactiveWorkouts + standaloneWorkouts)
        .distinctBy { it.templateId }

      BranchesHubState(
        activeBranch = activeDetail,
        inactiveBranches = inactiveBranches,
        standaloneTemplates = standaloneSummaries,
        allWorkouts = allWorkouts,
        hasActiveDraft = core.activeDraft != null,
      )
    }.flowOn(dispatchers.default)
  }

  private fun toLibraryWorkoutSummary(
    tplWithItems: WorkoutTemplateWithItems,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    familiesById: Map<String, ExerciseFamily>,
    branchId: String?,
    branchName: String?,
    isActiveBranch: Boolean,
  ): LibraryWorkoutSummary = LibraryWorkoutSummary(
    templateId = tplWithItems.template.id,
    name = tplWithItems.template.name,
    targetedMuscleIds = BranchBalanceCalculator.deriveTargetedMuscles(
      items = tplWithItems.items,
      exercisesById = exercisesById,
      familiesById = familiesById,
    ),
    exerciseCount = tplWithItems.items.size,
    estimatedDurationMinutes = BranchBalanceCalculator.estimateTemplateDurationMinutes(
      items = tplWithItems.items,
      exercisesById = exercisesById,
      defaultRestSeconds = XpEconomyConfig.Default.fallbackRestSeconds,
      familiesById = familiesById,
    ),
    hasMuscleSlots = hasSlotItems(tplWithItems.items),
    muscleSetCounts = BranchBalanceCalculator.deriveMuscleSetCounts(
      items = tplWithItems.items,
      exercisesById = exercisesById,
      familiesById = familiesById,
    ),
    branchId = branchId,
    branchName = branchName,
    isActiveBranch = isActiveBranch,
  )

  private fun hasSlotItems(items: List<TemplateItem>): Boolean =
    items.any {
      it.itemType == TemplateItemType.MUSCLE_SLOT || it.itemType == TemplateItemType.FAMILY_SLOT
    }

  private data class HubCoreInputs(
    val branches: List<BranchWithTemplates>,
    val standalone: List<WorkoutTemplateWithItems>,
    val prefs: UserPreferences,
    val openCycle: BranchCycleWithStates?,
    val activeDraft: DraftAggregate?,
  )
}
