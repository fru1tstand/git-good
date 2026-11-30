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
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ReactiveDimension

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

    return combine(
      branchTemplateStore.observeBranches(),
      branchTemplateStore.observeStandaloneTemplates(),
      preferencesStore.observePreferences(),
      activeCycleFlow,
      exerciseStore.observeCatalog(CatalogFilter(showHidden = true)),
    ) { branches, standalone, prefs, openCycle, catalog ->
      val exercisesById = catalog.associate { item ->
        item.exercise.uuid to ExerciseWithActiveVersion(
          exercise = item.exercise,
          activeVersion = item.activeVersion,
          family = ExerciseFamily(
            id = item.activeVersion.familyId,
            name = item.familyName,
            reactiveDimension = ReactiveDimension.REPS,
          ),
        )
      }

      val activeBranch = prefs.activeBranchId?.let { id ->
        branches.firstOrNull { it.branch.id == id }
      }

      val activeDetail = if (activeBranch != null && openCycle != null) {
        val statusByTpl = openCycle.templateStates.associateBy { it.templateId }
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
            ),
            exerciseCount = tplWithItems.items.size,
            estimatedDurationMinutes = BranchBalanceCalculator.estimateTemplateDurationMinutes(
              items = tplWithItems.items,
              exercisesById = exercisesById,
              defaultRestSeconds = prefs.defaultRestSeconds,
            ),
          )
        }
        val nextExpectedId = templatesWithStatus
          .firstOrNull { it.status == CycleTemplateStatus.PENDING }
          ?.templateId

        ActiveBranchHubDetail(
          branch = activeBranch.branch,
          openCycle = openCycle.cycle,
          templatesWithStatus = templatesWithStatus,
          nextExpectedTemplateId = nextExpectedId,
        )
      } else {
        null
      }

      val inactiveBranches = branches
        .filter { it.branch.id != activeBranch?.branch?.id }
        .map { branch ->
          InactiveBranchSummary(
            branch = branch.branch,
            templateCount = branch.templates.size,
            completedCyclesCount = branch.completedCyclesCount,
            templateNames = branch.templates.map { it.template.name },
          )
        }

      val standaloneSummaries = standalone.map { tplWithItems ->
        StandaloneTemplateSummary(
          templateId = tplWithItems.template.id,
          name = tplWithItems.template.name,
          targetedMuscleIds = BranchBalanceCalculator.deriveTargetedMuscles(
            items = tplWithItems.items,
            exercisesById = exercisesById,
          ),
          exerciseCount = tplWithItems.items.size,
          estimatedDurationMinutes = BranchBalanceCalculator.estimateTemplateDurationMinutes(
            items = tplWithItems.items,
            exercisesById = exercisesById,
            defaultRestSeconds = prefs.defaultRestSeconds,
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
}
