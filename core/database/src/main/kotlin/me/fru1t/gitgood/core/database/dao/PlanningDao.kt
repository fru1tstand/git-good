package me.fru1t.gitgood.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import me.fru1t.gitgood.core.database.entity.BranchCycleEntity
import me.fru1t.gitgood.core.database.entity.BranchEntity
import me.fru1t.gitgood.core.database.entity.BranchTemplateLinkEntity
import me.fru1t.gitgood.core.database.entity.CycleTemplateStateEntity
import me.fru1t.gitgood.core.database.entity.TemplateItemEntity
import me.fru1t.gitgood.core.database.entity.TemplateMuscleBaselineEntity
import me.fru1t.gitgood.core.database.entity.WorkoutTemplateEntity

data class BranchCycleCountRow(
  val branchId: String,
  val completedCount: Int,
)

@Dao
interface PlanningDao {
  @Query("SELECT * FROM branches ORDER BY created_at_utc ASC")
  fun observeBranches(): Flow<List<BranchEntity>>

  @Query("SELECT * FROM branch_template_links ORDER BY branch_id ASC, sort_order ASC")
  fun observeAllBranchTemplateLinks(): Flow<List<BranchTemplateLinkEntity>>

  @Query("SELECT * FROM workout_templates ORDER BY created_at_utc ASC")
  fun observeAllTemplates(): Flow<List<WorkoutTemplateEntity>>

  @Query("SELECT * FROM template_items ORDER BY template_id ASC, sort_order ASC")
  fun observeAllTemplateItems(): Flow<List<TemplateItemEntity>>

  @Query(
    """
    SELECT branch_id AS branchId, COUNT(*) AS completedCount
    FROM branch_cycles
    WHERE status = 'CLOSED'
    GROUP BY branch_id
    """,
  )
  fun observeCompletedCycleCountsByBranch(): Flow<List<BranchCycleCountRow>>

  @Query("SELECT * FROM branches WHERE id = :branchId LIMIT 1")
  suspend fun getBranchById(branchId: String): BranchEntity?

  @Query("SELECT * FROM branch_template_links WHERE branch_id = :branchId ORDER BY sort_order ASC")
  suspend fun getLinksForBranch(branchId: String): List<BranchTemplateLinkEntity>

  @Query("SELECT * FROM workout_templates WHERE id = :templateId LIMIT 1")
  suspend fun getTemplateById(templateId: String): WorkoutTemplateEntity?

  @Query("SELECT * FROM template_items WHERE template_id = :templateId ORDER BY sort_order ASC")
  suspend fun getItemsForTemplate(templateId: String): List<TemplateItemEntity>

  @Query("SELECT * FROM workout_templates WHERE id IN (:templateIds)")
  suspend fun getTemplatesByIds(templateIds: List<String>): List<WorkoutTemplateEntity>

  @Query("SELECT * FROM template_items WHERE template_id IN (:templateIds) ORDER BY template_id ASC, sort_order ASC")
  suspend fun getItemsForTemplates(templateIds: List<String>): List<TemplateItemEntity>

  @Query("SELECT COUNT(*) FROM workout_templates")
  suspend fun countTemplates(): Int

  @Query("SELECT COUNT(*) FROM branches")
  suspend fun countBranches(): Int

  @Query("SELECT COUNT(*) FROM branch_cycles WHERE branch_id = :branchId AND status = 'CLOSED'")
  suspend fun getCompletedCycleCountForBranch(branchId: String): Int

  @Upsert
  suspend fun upsertTemplate(template: WorkoutTemplateEntity)

  @Query("DELETE FROM template_items WHERE template_id = :templateId")
  suspend fun deleteItemsForTemplate(templateId: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTemplateItems(items: List<TemplateItemEntity>)

  @Transaction
  suspend fun replaceTemplateAndItems(
    template: WorkoutTemplateEntity,
    items: List<TemplateItemEntity>,
  ) {
    upsertTemplate(template)
    deleteItemsForTemplate(template.id)
    if (items.isNotEmpty()) {
      insertTemplateItems(items)
    }
  }

  @Query("DELETE FROM workout_templates WHERE id = :templateId")
  suspend fun deleteTemplateById(templateId: String)

  @Upsert
  suspend fun upsertBranch(branch: BranchEntity)

  @Query("DELETE FROM branch_template_links WHERE branch_id = :branchId")
  suspend fun deleteLinksForBranch(branchId: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertBranchTemplateLinks(links: List<BranchTemplateLinkEntity>)

  @Transaction
  suspend fun replaceBranchAndLinks(
    branch: BranchEntity,
    links: List<BranchTemplateLinkEntity>,
  ) {
    upsertBranch(branch)
    deleteLinksForBranch(branch.id)
    if (links.isNotEmpty()) {
      insertBranchTemplateLinks(links)
    }
  }

  @Query("DELETE FROM branches WHERE id = :branchId")
  suspend fun deleteBranchById(branchId: String)

  @Query("SELECT * FROM branch_cycles WHERE branch_id = :branchId AND status = 'OPEN' LIMIT 1")
  fun observeOpenCycle(branchId: String): Flow<BranchCycleEntity?>

  @Query("SELECT * FROM branch_cycles WHERE branch_id = :branchId AND status = 'OPEN' LIMIT 1")
  suspend fun getOpenCycle(branchId: String): BranchCycleEntity?

  @Query("SELECT * FROM branch_cycles ORDER BY started_local_date ASC")
  suspend fun getAllCycles(): List<BranchCycleEntity>

  @Query("SELECT * FROM cycle_template_states WHERE cycle_id = :cycleId")
  fun observeCycleTemplateStates(cycleId: String): Flow<List<CycleTemplateStateEntity>>

  @Query("SELECT * FROM cycle_template_states WHERE cycle_id = :cycleId")
  suspend fun getCycleTemplateStates(cycleId: String): List<CycleTemplateStateEntity>

  @Upsert
  suspend fun upsertCycle(cycle: BranchCycleEntity)

  @Query("DELETE FROM cycle_template_states WHERE cycle_id = :cycleId")
  suspend fun deleteCycleTemplateStates(cycleId: String)

  @Query("DELETE FROM branch_cycles WHERE id = :cycleId")
  suspend fun deleteCycleById(cycleId: String)

  @Transaction
  suspend fun deleteCycleAndStates(cycleId: String) {
    deleteCycleTemplateStates(cycleId)
    deleteCycleById(cycleId)
  }

  @Query("UPDATE template_items SET station_preset_override_id = :newStationPresetOverrideId, needs_station_default_prompt = 0 WHERE id = :templateItemId")
  suspend fun clearTemplateItemStationPrompt(
    templateItemId: String,
    newStationPresetOverrideId: String?,
  )

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCycleTemplateStates(states: List<CycleTemplateStateEntity>)

  @Transaction
  suspend fun replaceCycleAndStates(
    cycle: BranchCycleEntity,
    states: List<CycleTemplateStateEntity>,
  ) {
    upsertCycle(cycle)
    deleteCycleTemplateStates(cycle.id)
    if (states.isNotEmpty()) {
      insertCycleTemplateStates(states)
    }
  }

  @Query("SELECT * FROM template_muscle_baselines WHERE template_id = :templateId")
  suspend fun getTemplateMuscleBaselines(templateId: String): List<TemplateMuscleBaselineEntity>

  @Query("DELETE FROM template_muscle_baselines WHERE template_id = :templateId")
  suspend fun deleteTemplateMuscleBaselines(templateId: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTemplateMuscleBaselines(baselines: List<TemplateMuscleBaselineEntity>)

  @Transaction
  suspend fun replaceTemplateMuscleBaselines(
    templateId: String,
    baselines: List<TemplateMuscleBaselineEntity>,
  ) {
    deleteTemplateMuscleBaselines(templateId)
    if (baselines.isNotEmpty()) {
      insertTemplateMuscleBaselines(baselines)
    }
  }
}
