package me.fru1t.gitgood.core.database.store.planning

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.BranchWithTemplates
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.database.dao.PlanningDao
import me.fru1t.gitgood.core.database.entity.BranchTemplateLinkEntity
import me.fru1t.gitgood.core.model.Branch
import me.fru1t.gitgood.core.model.TemplateMuscleBaseline

/** Room-backed [BranchTemplateStore] preserving ordered branch links, template items, cycles, and baselines. */
@Singleton
class BranchTemplateStoreImpl @Inject constructor(
  private val planningDao: PlanningDao,
  private val dispatcherProvider: DispatcherProvider,
) : BranchTemplateStore {

  override fun observeBranches(): Flow<List<BranchWithTemplates>> =
    combine(
      planningDao.observeBranches(),
      planningDao.observeAllBranchTemplateLinks(),
      planningDao.observeAllTemplates(),
      planningDao.observeAllTemplateItems(),
      planningDao.observeCompletedCycleCountsByBranch(),
    ) { branches, links, templates, items, completedCounts ->
      val itemsByTemplate = items
        .groupBy { it.templateId }
        .mapValues { (_, list) -> list.sortedBy { it.sortOrder }.map { it.toDomain() } }
      val templatesById = templates.associate { t ->
        t.id to WorkoutTemplateWithItems(t.toDomain(), itemsByTemplate[t.id].orEmpty())
      }
      val linksByBranch = links.groupBy { it.branchId }
      val completedByBranch = completedCounts.associate { it.branchId to it.completedCount }

      branches.map { branch ->
        assembleBranchWithTemplates(
          branch = branch,
          links = linksByBranch[branch.id].orEmpty(),
          templatesById = templatesById,
          completedCyclesCount = completedByBranch[branch.id] ?: 0,
        )
      }.sortedWith(
        compareBy<BranchWithTemplates> { it.branch.name.lowercase() }
          .thenBy { it.branch.id },
      )
    }.flowOn(dispatcherProvider.default)

  override fun observeStandaloneTemplates(): Flow<List<WorkoutTemplateWithItems>> =
    combine(
      planningDao.observeAllTemplates(),
      planningDao.observeAllTemplateItems(),
      planningDao.observeAllBranchTemplateLinks(),
    ) { templates, items, links ->
      val linkedTemplateIds = links.mapTo(HashSet()) { it.templateId }
      val itemsByTemplate = items
        .groupBy { it.templateId }
        .mapValues { (_, list) -> list.sortedBy { it.sortOrder }.map { it.toDomain() } }

      templates
        .filterNot { it.id in linkedTemplateIds }
        .map { t -> WorkoutTemplateWithItems(t.toDomain(), itemsByTemplate[t.id].orEmpty()) }
        .sortedWith(
          compareBy<WorkoutTemplateWithItems> { it.template.name.lowercase() }
            .thenBy { it.template.id },
        )
    }.flowOn(dispatcherProvider.default)

  override suspend fun getBranch(branchId: String): BranchWithTemplates? =
    withContext(dispatcherProvider.io) {
      val branch = planningDao.getBranchById(branchId) ?: return@withContext null
      val links = planningDao.getLinksForBranch(branchId)
      val templateIds = links.map { it.templateId }.distinct()
      val templatesById = if (templateIds.isEmpty()) {
        emptyMap()
      } else {
        val templates = planningDao.getTemplatesByIds(templateIds)
        val itemsByTemplate = planningDao.getItemsForTemplates(templateIds)
          .groupBy { it.templateId }
          .mapValues { (_, list) -> list.sortedBy { it.sortOrder }.map { it.toDomain() } }
        templates.associate { t ->
          t.id to WorkoutTemplateWithItems(t.toDomain(), itemsByTemplate[t.id].orEmpty())
        }
      }
      val completedCount = planningDao.getCompletedCycleCountForBranch(branchId)
      assembleBranchWithTemplates(
        branch = branch,
        links = links,
        templatesById = templatesById,
        completedCyclesCount = completedCount,
      )
    }

  override suspend fun getTemplate(templateId: String): WorkoutTemplateWithItems? =
    withContext(dispatcherProvider.io) {
      val template = planningDao.getTemplateById(templateId) ?: return@withContext null
      val items = planningDao.getItemsForTemplate(templateId)
        .sortedBy { it.sortOrder }
        .map { it.toDomain() }
      WorkoutTemplateWithItems(template.toDomain(), items)
    }

  override suspend fun upsertTemplate(template: WorkoutTemplateWithItems) {
    withContext(dispatcherProvider.io) {
      planningDao.replaceTemplateAndItems(
        template = template.template.toEntity(),
        items = template.items.map { it.toEntity(templateIdOverride = template.template.id) },
      )
    }
  }

  override suspend fun deleteTemplate(templateId: String) {
    withContext(dispatcherProvider.io) {
      planningDao.deleteTemplateById(templateId)
    }
  }

  override suspend fun upsertBranch(
    branch: Branch,
    orderedTemplateIds: List<String>,
  ) {
    withContext(dispatcherProvider.io) {
      val links = orderedTemplateIds.mapIndexed { index, templateId ->
        BranchTemplateLinkEntity(
          branchId = branch.id,
          templateId = templateId,
          sortOrder = index,
        )
      }
      planningDao.replaceBranchAndLinks(
        branch = branch.toEntity(),
        links = links,
      )
    }
  }

  override suspend fun deleteBranch(branchId: String) {
    withContext(dispatcherProvider.io) {
      planningDao.deleteBranchById(branchId)
    }
  }

  @OptIn(ExperimentalCoroutinesApi::class)
  override fun observeOpenCycle(branchId: String): Flow<BranchCycleWithStates?> =
    planningDao.observeOpenCycle(branchId)
      .flatMapLatest { cycleEntity ->
        if (cycleEntity == null) {
          flowOf(null)
        } else {
          planningDao.observeCycleTemplateStates(cycleEntity.id).map { states ->
            assembleCycleWithStates(cycleEntity, states)
          }
        }
      }
      .flowOn(dispatcherProvider.default)

  override suspend fun getOpenCycle(branchId: String): BranchCycleWithStates? =
    withContext(dispatcherProvider.io) {
      val cycle = planningDao.getOpenCycle(branchId) ?: return@withContext null
      val states = planningDao.getCycleTemplateStates(cycle.id)
      assembleCycleWithStates(cycle, states)
    }

  override suspend fun upsertCycle(cycle: BranchCycleWithStates) {
    withContext(dispatcherProvider.io) {
      planningDao.replaceCycleAndStates(
        cycle = cycle.cycle.toEntity(),
        states = cycle.templateStates.map { it.toEntity(cycleIdOverride = cycle.cycle.id) },
      )
    }
  }

  override suspend fun deleteCycle(cycleId: String) {
    withContext(dispatcherProvider.io) {
      planningDao.deleteCycleAndStates(cycleId)
    }
  }

  override suspend fun clearTemplateItemStationPrompt(
    templateItemId: String,
    newStationPresetOverrideId: String?,
  ) {
    withContext(dispatcherProvider.io) {
      planningDao.clearTemplateItemStationPrompt(templateItemId, newStationPresetOverrideId)
    }
  }

  override suspend fun getTemplateMuscleBaselines(templateId: String): List<TemplateMuscleBaseline> =
    withContext(dispatcherProvider.io) {
      planningDao.getTemplateMuscleBaselines(templateId).map { it.toDomain() }
    }

  override suspend fun upsertTemplateMuscleBaselines(
    templateId: String,
    baselines: List<TemplateMuscleBaseline>,
  ) {
    withContext(dispatcherProvider.io) {
      planningDao.replaceTemplateMuscleBaselines(
        templateId = templateId,
        baselines = baselines.map { it.toEntity(templateIdOverride = templateId) },
      )
    }
  }
}
