package me.fru1t.gitgood.core.database.seedloader

import me.fru1t.gitgood.core.database.dao.CatalogDao
import me.fru1t.gitgood.core.database.dao.PlanningDao
import me.fru1t.gitgood.core.database.entity.AppMetadataEntity
import me.fru1t.gitgood.core.database.entity.BranchEntity
import me.fru1t.gitgood.core.database.entity.BranchTemplateLinkEntity
import me.fru1t.gitgood.core.database.entity.TemplateItemEntity
import me.fru1t.gitgood.core.database.entity.WorkoutTemplateEntity
import me.fru1t.gitgood.core.model.DefaultStarterPlansPayload

/** Seeds bundled starter workouts and rotations once when planning tables are empty. */
internal object StarterPlanSeeder {

  suspend fun seedStarterPlansOnce(
    catalogDao: CatalogDao,
    planningDao: PlanningDao,
    starterPayload: DefaultStarterPlansPayload,
    nowUtc: Long,
    starterPlansSeededKey: String,
  ): Pair<Int, Int> {
    var workoutsInserted = 0
    var rotationsInserted = 0

    if (planningDao.countTemplates() == 0 && planningDao.countBranches() == 0) {
      val allExercises = catalogDao.getAllExercises()
      val slugToUuid = HashMap<String, String>(allExercises.size * 2)
      for (ex in allExercises) {
        slugToUuid[ex.uuid] = ex.uuid
        ex.catalogSlug?.let { slug -> slugToUuid[slug] = ex.uuid }
      }

      for (workout in starterPayload.workouts) {
        val templateEntity = WorkoutTemplateEntity(
          id = workout.id,
          name = workout.name,
          createdAtUtc = nowUtc,
          updatedAtUtc = nowUtc,
        )
        val itemEntities = workout.items.mapIndexed { index, item ->
          val resolvedExerciseId = item.exerciseSlug?.let { slug ->
            slugToUuid[slug] ?: error("Unknown starter workout exerciseSlug '$slug' in '${workout.id}'")
          }
          TemplateItemEntity(
            id = "${workout.id}_item_$index",
            templateId = workout.id,
            sortOrder = index,
            itemType = item.itemType,
            exerciseId = resolvedExerciseId,
            slotFamilyId = item.slotFamilyId,
            slotMajorMuscleId = item.slotMajorMuscleId,
            slotSubRegionId = item.slotSubRegionId,
            slotMovementVerb = item.slotMovementVerb,
            customSectionTitle = item.customSectionTitle,
            targetSetCount = item.targetSetCount,
            reactiveGoalMin = item.reactiveGoalMin,
            reactiveGoalMax = item.reactiveGoalMax,
            warmupSetCount = item.warmupSetCount,
            warmupFlags = List(item.warmupSetCount) { true } + List(item.targetSetCount) { false },
            restSecondsOverride = item.restSecondsOverride,
            supersetGroupId = item.supersetGroupId,
            targetZone = item.targetZone,
          )
        }
        planningDao.replaceTemplateAndItems(templateEntity, itemEntities)
        workoutsInserted++
      }

      for (rotation in starterPayload.rotations) {
        if (!rotation.enabledByDefault) continue
        val branchEntity = BranchEntity(
          id = rotation.id,
          name = rotation.name,
          perMuscleFocusOverrides = rotation.perMuscleFocusOverrides,
          createdAtUtc = nowUtc,
          updatedAtUtc = nowUtc,
        )
        val links = rotation.workoutIds.mapIndexed { index, workoutId ->
          BranchTemplateLinkEntity(
            branchId = rotation.id,
            templateId = workoutId,
            sortOrder = index,
          )
        }
        planningDao.replaceBranchAndLinks(branchEntity, links)
        rotationsInserted++
      }
    }

    catalogDao.upsertMetadata(AppMetadataEntity(starterPlansSeededKey, "true"))
    return workoutsInserted to rotationsInserted
  }
}
