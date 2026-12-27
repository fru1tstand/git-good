package me.fru1t.gitgood.core.database.seedloader

import android.content.Context
import androidx.room.withTransaction
import java.io.FileNotFoundException
import java.io.InputStream
import javax.inject.Inject
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.database.dao.CatalogDao
import me.fru1t.gitgood.core.database.dao.PlanningDao
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.entity.AppMetadataEntity
import me.fru1t.gitgood.core.database.entity.BranchEntity
import me.fru1t.gitgood.core.database.entity.BranchTemplateLinkEntity
import me.fru1t.gitgood.core.database.entity.ExerciseEntity
import me.fru1t.gitgood.core.database.entity.ExerciseVersionEntity
import me.fru1t.gitgood.core.database.entity.TemplateItemEntity
import me.fru1t.gitgood.core.database.entity.WorkoutTemplateEntity
import me.fru1t.gitgood.core.database.store.planning.toEntity
import me.fru1t.gitgood.core.model.DefaultCatalogParser
import me.fru1t.gitgood.core.model.DefaultCatalogPayload
import me.fru1t.gitgood.core.model.DefaultStarterPlansPayload
import me.fru1t.gitgood.core.model.MeasurementProfile

data class SeedLoadResult(
  val loaded: Boolean,
  val stationPresetsInserted: Int = 0,
  val familiesInserted: Int = 0,
  val exercisesInserted: Int = 0,
  val starterWorkoutsInserted: Int = 0,
  val starterRotationsInserted: Int = 0,
)

/**
 * Idempotently seeds `StationPreset`, `ExerciseFamily`, `Exercise`, `ExerciseVersion (v1)`,
 * and once-only starter `WorkoutTemplate` / `Branch` rows from bundled SSoT JSON assets
 * without overwriting user edits.
 */
class CatalogSeedLoader @Inject constructor(
  private val db: GitGoodDatabase,
  private val catalogDao: CatalogDao,
  private val planningDao: PlanningDao,
  private val clockProvider: ClockProvider,
  private val dispatcherProvider: DispatcherProvider,
) {
  suspend fun seedFromAssetsIfPresent(
    context: Context,
    assetPath: String = DEFAULT_ASSET_PATH,
    starterPlansAssetPath: String = DEFAULT_STARTER_PLANS_ASSET_PATH,
  ): SeedLoadResult {
    val (rawCatalog, rawStarterPlans) = withContext(dispatcherProvider.io) {
      val catalog = readAssetOrNull(context, assetPath)
      val starter = if (catalog != null) readAssetOrNull(context, starterPlansAssetPath) else null
      catalog to starter
    }
    if (rawCatalog == null) return SeedLoadResult(loaded = false)
    return seedFromJson(rawCatalog, rawStarterPlans)
  }

  suspend fun seedFromStream(
    inputStream: InputStream,
    starterPlansStream: InputStream? = null,
  ): SeedLoadResult {
    val (rawCatalog, rawStarterPlans) = withContext(dispatcherProvider.io) {
      val catalog = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
      val starter = starterPlansStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
      catalog to starter
    }
    return seedFromJson(rawCatalog, rawStarterPlans)
  }

  suspend fun seedFromJson(
    rawJson: String,
    starterPlansJson: String? = null,
  ): SeedLoadResult {
    val (payload, starterPayload) = withContext(dispatcherProvider.default) {
      DefaultCatalogParser.parseCatalog(rawJson) to
        starterPlansJson?.let(DefaultCatalogParser::parseStarterPlans)
    }

    return db.withTransaction {
      val appliedVersion = catalogDao.getMetadata(KEY_APPLIED_CATALOG_VERSION)?.toIntOrNull() ?: 0
      val starterSeeded = catalogDao.getMetadata(KEY_STARTER_PLANS_SEEDED) == "true"

      if (appliedVersion >= payload.schemaVersion && (starterPayload == null || starterSeeded)) {
        return@withTransaction SeedLoadResult(loaded = true)
      }

      val nowUtc = clockProvider.nowUtcMillis()
      val (presetsInserted, familiesInserted, exercisesInserted) =
        if (appliedVersion < payload.schemaVersion) {
          seedCatalog(payload, nowUtc)
        } else {
          Triple(0, 0, 0)
        }

      val (workoutsInserted, rotationsInserted) =
        if (!starterSeeded && starterPayload != null) {
          seedStarterPlansOnce(starterPayload, nowUtc)
        } else {
          0 to 0
        }

      SeedLoadResult(
        loaded = true,
        stationPresetsInserted = presetsInserted,
        familiesInserted = familiesInserted,
        exercisesInserted = exercisesInserted,
        starterWorkoutsInserted = workoutsInserted,
        starterRotationsInserted = rotationsInserted,
      )
    }
  }

  private suspend fun seedCatalog(
    payload: DefaultCatalogPayload,
    nowUtc: Long,
  ): Triple<Int, Int, Int> {
    val existingPresetIds = catalogDao.getAllStationPresets().mapTo(HashSet()) { it.id }
    val presetEntities = payload.stationPresets.map { it.toDomain().toEntity() }
    if (presetEntities.isNotEmpty()) {
      catalogDao.upsertStationPresets(presetEntities)
    }
    val presetsInserted = presetEntities.count { it.id !in existingPresetIds }

    val existingFamilyIds = catalogDao.getAllFamilies().mapTo(HashSet()) { it.id }
    val families = payload.exerciseFamilies.map { it.toDomain() }
    val familyEntities = families.map { it.toEntity() }
    if (familyEntities.isNotEmpty()) {
      catalogDao.upsertFamilies(familyEntities)
    }
    val familiesInserted = familyEntities.count { it.id !in existingFamilyIds }

    val familiesById = families.associateBy { it.id }
    val profilesById = payload.measurementProfiles.associateBy { it.id }
    val existingExercisesById = catalogDao.getAllExercises().associateBy { it.uuid }

    val newExercises = ArrayList<ExerciseEntity>()
    val newVersions = ArrayList<ExerciseVersionEntity>()
    val refreshedExercises = ArrayList<ExerciseEntity>()

    for (entry in payload.exercises) {
      val family = familiesById[entry.familyId]
        ?: error("Unknown familyId '${entry.familyId}' on catalog exercise '${entry.id}'")
      val profile = profilesById[entry.measurementProfileId]
        ?: MeasurementProfile.byId(entry.measurementProfileId)
        ?: error("Unknown measurementProfileId '${entry.measurementProfileId}' on '${entry.id}'")

      val existing = existingExercisesById[entry.uuid]
      if (existing == null) {
        val (exercise, version) = entry.toExerciseAndVersion(family, profile, createdAtUtc = nowUtc)
        newExercises += exercise.toEntity()
        newVersions += version.toEntity()
      } else if (!existing.isUserEdited) {
        val (refreshed, _) = entry.toExerciseAndVersion(family, profile, createdAtUtc = existing.createdAtUtc)
        refreshedExercises += refreshed.toEntity().copy(
          activeVersionId = existing.activeVersionId,
          isHidden = existing.isHidden,
          isUserEdited = false,
          createdAtUtc = existing.createdAtUtc,
        )
      }
    }

    // Insert parent ExerciseEntity rows before ExerciseVersionEntity rows (non-circular FK order).
    if (newExercises.isNotEmpty()) {
      catalogDao.insertExercisesIfAbsent(newExercises)
      catalogDao.insertVersionsIfAbsent(newVersions)
    }
    if (refreshedExercises.isNotEmpty()) {
      catalogDao.upsertExercises(refreshedExercises)
    }

    catalogDao.upsertMetadata(
      AppMetadataEntity(KEY_APPLIED_CATALOG_VERSION, payload.schemaVersion.toString()),
    )
    return Triple(presetsInserted, familiesInserted, newExercises.size)
  }

  private suspend fun seedStarterPlansOnce(
    starterPayload: DefaultStarterPlansPayload,
    nowUtc: Long,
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

    catalogDao.upsertMetadata(AppMetadataEntity(KEY_STARTER_PLANS_SEEDED, "true"))
    return workoutsInserted to rotationsInserted
  }

  private fun readAssetOrNull(context: Context, assetPath: String): String? =
    try {
      context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (_: FileNotFoundException) {
      null
    }

  companion object {
    const val DEFAULT_ASSET_PATH = "catalog/default_catalog.json"
    const val DEFAULT_STARTER_PLANS_ASSET_PATH = "catalog/default_starter_plans.json"
    private const val KEY_APPLIED_CATALOG_VERSION = "applied_catalog_version"
    private const val KEY_STARTER_PLANS_SEEDED = "starter_plans_seeded"
  }
}
