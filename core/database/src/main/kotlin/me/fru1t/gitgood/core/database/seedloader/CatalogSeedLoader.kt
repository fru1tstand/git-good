package me.fru1t.gitgood.core.database.seedloader

import android.content.Context
import androidx.room.withTransaction
import java.io.FileNotFoundException
import java.io.InputStream
import javax.inject.Inject
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.database.dao.CatalogDao
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.entity.ExerciseEntity
import me.fru1t.gitgood.core.database.entity.ExerciseFamilyEntity
import me.fru1t.gitgood.core.database.entity.ExerciseVersionEntity
import me.fru1t.gitgood.core.database.entity.StationPresetEntity

data class SeedLoadResult(
  val loaded: Boolean,
  val stationPresetsInserted: Int = 0,
  val familiesInserted: Int = 0,
  val exercisesInserted: Int = 0,
)

/**
 * Idempotently seeds `StationPreset`, `ExerciseFamily`, `Exercise`, and `ExerciseVersion (v1)`
 * rows from `assets/catalog/curated_exercises.json` without overwriting user edits.
 */
class CatalogSeedLoader @Inject constructor(
  private val db: GitGoodDatabase,
  private val catalogDao: CatalogDao,
  private val clockProvider: ClockProvider,
  private val dispatcherProvider: DispatcherProvider,
) {
  private val json = Json { ignoreUnknownKeys = true }

  suspend fun seedFromAssetsIfPresent(
    context: Context,
    assetPath: String = DEFAULT_ASSET_PATH,
  ): SeedLoadResult {
    val rawJson = withContext(dispatcherProvider.io) {
      try {
        context.assets.open(assetPath).bufferedReader(Charsets.UTF_8).use { it.readText() }
      } catch (_: FileNotFoundException) {
        null
      }
    } ?: return SeedLoadResult(loaded = false)

    return seedFromJson(rawJson)
  }

  suspend fun seedFromStream(inputStream: InputStream): SeedLoadResult {
    val rawJson = withContext(dispatcherProvider.io) {
      inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
    return seedFromJson(rawJson)
  }

  suspend fun seedFromJson(rawJson: String): SeedLoadResult {
    val payload = withContext(dispatcherProvider.default) {
      json.decodeFromString<SeedCatalogPayload>(rawJson)
    }

    return db.withTransaction {
      val presetEntities = payload.stationPresets.map { preset ->
        StationPresetEntity(
          id = preset.id,
          name = preset.name,
          pulleyRatio = preset.pulleyRatio,
          loadMode = preset.loadMode,
          baseWeight = preset.baseWeight,
          incrementStep = preset.incrementStep,
          inputUnit = preset.inputUnit,
        )
      }
      val presetsInserted = if (presetEntities.isNotEmpty()) {
        catalogDao.insertStationPresetsIfAbsent(presetEntities).count { it != -1L }
      } else {
        0
      }

      val familyEntities = payload.families.map { family ->
        ExerciseFamilyEntity(
          id = family.id,
          name = family.name,
          reactiveDimension = family.reactiveDimension,
        )
      }
      val familiesInserted = if (familyEntities.isNotEmpty()) {
        catalogDao.insertFamiliesIfAbsent(familyEntities).count { it != -1L }
      } else {
        0
      }

      val existingUuids = catalogDao.getExistingExerciseUuids().toHashSet()
      val missingEntries = payload.exercises.filter { it.uuid !in existingUuids }

      if (missingEntries.isNotEmpty()) {
        val nowUtc = clockProvider.nowUtcMillis()
        val newExercises = ArrayList<ExerciseEntity>(missingEntries.size)
        val newVersions = ArrayList<ExerciseVersionEntity>(missingEntries.size)

        for (entry in missingEntries) {
          val versionId = "${entry.uuid}_v1"
          newExercises += ExerciseEntity(
            uuid = entry.uuid,
            canonicalName = entry.canonicalName,
            synonyms = entry.synonyms,
            activeVersionId = versionId,
            movementVerb = entry.movementVerb,
            equipmentType = entry.equipmentType,
            isHidden = entry.isHidden,
            setupNotes = entry.setupNotes,
            defaultRestSeconds = entry.defaultRestSeconds,
            defaultStationPresetId = entry.defaultStationPresetId,
            isBodyweightRelative = entry.isBodyweightRelative,
            createdAtUtc = nowUtc,
          )
          newVersions += ExerciseVersionEntity(
            id = versionId,
            exerciseId = entry.uuid,
            versionNum = 1,
            majorSubregionRatios = entry.majorSubregionRatios,
            measurementProfile = entry.measurementProfile,
            familyId = entry.familyId,
            systemicCostFactor = entry.systemicCostFactor,
            createdAtUtc = nowUtc,
          )
        }

        // Insert parent ExerciseEntity rows before ExerciseVersionEntity rows (non-circular FK order).
        catalogDao.insertExercisesIfAbsent(newExercises)
        catalogDao.insertVersionsIfAbsent(newVersions)
      }

      SeedLoadResult(
        loaded = true,
        stationPresetsInserted = presetsInserted,
        familiesInserted = familiesInserted,
        exercisesInserted = missingEntries.size,
      )
    }
  }

  companion object {
    const val DEFAULT_ASSET_PATH = "catalog/curated_exercises.json"
  }
}
