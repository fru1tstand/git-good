package me.fru1t.gitgood.debug

import android.content.Context
import java.io.File
import java.io.FileNotFoundException
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.seedloader.CatalogSeedLoader
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension

/**
 * Resets Room tables and seeds `default_catalog.json` (and optionally `default_starter_plans.json`)
 * or minimal synthetic fallback exercises for [DebugScenarioSeeder].
 */
internal class DebugScenarioCatalogHelper(
  private val context: Context,
  private val database: GitGoodDatabase,
  private val catalogSeedLoader: CatalogSeedLoader,
  private val exerciseStore: ExerciseStore,
  private val clockProvider: ClockProvider,
) {
  suspend fun resetDatabaseWithCatalog(seedStarterPlans: Boolean) {
    database.clearAllTables()
    if (seedStarterPlans) {
      catalogSeedLoader.seedFromAssetsIfPresent(context)
    } else {
      readAssetOrNull(CatalogSeedLoader.DEFAULT_ASSET_PATH)?.let { catalogJson ->
        catalogSeedLoader.seedFromJson(catalogJson, starterPlansJson = null)
      }
    }
    if (exerciseStore.getAllExercises().isEmpty()) {
      val catalogFile = resolveAssetFile(CatalogSeedLoader.DEFAULT_ASSET_PATH)
      if (catalogFile != null) {
        val starterJson = if (seedStarterPlans) {
          resolveAssetFile(CatalogSeedLoader.DEFAULT_STARTER_PLANS_ASSET_PATH)?.readText(Charsets.UTF_8)
        } else {
          null
        }
        catalogSeedLoader.seedFromJson(
          rawJson = catalogFile.readText(Charsets.UTF_8),
          starterPlansJson = starterJson,
        )
      }
    }
    if (exerciseStore.getAllExercises().isEmpty()) {
      seedMinimalSyntheticExercises()
    }
  }

  private fun readAssetOrNull(assetPath: String): String? =
    try {
      context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
    } catch (_: FileNotFoundException) {
      null
    }

  private fun resolveAssetFile(assetPath: String): File? =
    File("../core/database/src/main/assets/$assetPath")
      .takeIf { it.isFile }
      ?: File("core/database/src/main/assets/$assetPath").takeIf { it.isFile }

  private suspend fun seedMinimalSyntheticExercises() {
    val nowUtc = clockProvider.nowUtcMillis()
    val pressFamily = exerciseStore.createFamily(
      name = "Synthetic Press",
      primaryMuscle = MajorMuscleGroup.CHEST,
      reactiveDimension = ReactiveDimension.REPS,
    )
    val rowFamily = exerciseStore.createFamily(
      name = "Synthetic Row",
      primaryMuscle = MajorMuscleGroup.BACK,
      reactiveDimension = ReactiveDimension.REPS,
    )
    val profile = MeasurementProfile.P01

    exerciseStore.upsertExerciseAndVersion(
      Exercise(
        uuid = "debug_ex_press",
        canonicalName = "Synthetic Press",
        activeVersionId = "debug_ex_press_v1",
        movementVerb = MovementVerb.PRESS,
        equipmentType = EquipmentType.BARBELL,
        defaultLoadMode = LoadMode.COMBINED_BILATERAL,
        bodyweightFraction = 0.0,
        fixtures = emptyList(),
        createdAtUtc = nowUtc,
      ),
      ExerciseVersion(
        id = "debug_ex_press_v1",
        exerciseId = "debug_ex_press",
        versionNum = 1,
        majorSubregionRatios = MajorSubregionRatios(
          majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0),
        ),
        measurementProfile = profile,
        familyId = pressFamily.id,
        systemicCostFactor = 1.0,
        createdAtUtc = nowUtc,
      ),
    )
    exerciseStore.upsertExerciseAndVersion(
      Exercise(
        uuid = "debug_ex_row",
        canonicalName = "Synthetic Row",
        activeVersionId = "debug_ex_row_v1",
        movementVerb = MovementVerb.ROW,
        equipmentType = EquipmentType.BARBELL,
        defaultLoadMode = LoadMode.COMBINED_BILATERAL,
        bodyweightFraction = 0.0,
        fixtures = emptyList(),
        createdAtUtc = nowUtc,
      ),
      ExerciseVersion(
        id = "debug_ex_row_v1",
        exerciseId = "debug_ex_row",
        versionNum = 1,
        majorSubregionRatios = MajorSubregionRatios(
          majorWeights = mapOf(MajorMuscleGroup.BACK to 1.0),
        ),
        measurementProfile = profile,
        familyId = rowFamily.id,
        systemicCostFactor = 1.0,
        createdAtUtc = nowUtc,
      ),
    )
  }
}
