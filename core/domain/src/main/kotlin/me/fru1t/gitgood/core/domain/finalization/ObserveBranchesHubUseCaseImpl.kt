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
import me.fru1t.gitgood.core.contracts.branches.BranchesHubState
import me.fru1t.gitgood.core.contracts.branches.InactiveBranchSummary
import me.fru1t.gitgood.core.contracts.branches.ObserveBranchesHubUseCase
import me.fru1t.gitgood.core.contracts.branches.StandaloneTemplateSummary
import me.fru1t.gitgood.core.contracts.branches.TemplateWithCycleStatus
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup

/**
 * Streams active branch open cycle progress, inactive branches, and standalone templates
 * (`View 13`).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveBranchesHubUseCaseImpl @Inject constructor(
  private val branchTemplateStore: BranchTemplateStore,
  private val exerciseStore: ExerciseStore,
  private val preferencesStore: PreferencesStore,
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
    ) { branches, standalone, prefs, openCycle ->
      HubCoreInputs(branches, standalone, prefs, openCycle)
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
          InactiveBranchSummary(
            branch = branch.branch,
            templateCount = branch.templates.size,
            completedCyclesCount = branch.completedCyclesCount,
            templateNames = branch.templates.map { it.template.name },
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

      BranchesHubState(
        activeBranch = activeDetail,
        inactiveBranches = inactiveBranches,
        standaloneTemplates = standaloneSummaries,
      )
    }.flowOn(dispatchers.default)
  }

  private data class HubCoreInputs(
    val branches: List<me.fru1t.gitgood.core.contracts.branches.BranchWithTemplates>,
    val standalone: List<me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems>,
    val prefs: me.fru1t.gitgood.core.model.UserPreferences,
    val openCycle: BranchCycleWithStates?,
  )
}
