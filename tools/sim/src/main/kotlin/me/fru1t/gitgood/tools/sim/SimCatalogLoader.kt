package me.fru1t.gitgood.tools.sim

import java.io.File
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.StationPreset

@Serializable
internal data class SimSeedCatalogPayload(
  val catalogVersion: Int = 1,
  val stationPresets: List<StationPreset> = emptyList(),
  val families: List<ExerciseFamily> = emptyList(),
  val exercises: List<SimSeedExerciseEntry> = emptyList(),
)

@Serializable
internal data class SimSeedExerciseEntry(
  val uuid: String,
  val canonicalName: String,
  val synonyms: List<String> = emptyList(),
  val familyId: String,
  val movementVerb: MovementVerb,
  val equipmentType: EquipmentType,
  val isHidden: Boolean = false,
  val isBodyweightRelative: Boolean = false,
  val setupNotes: String? = null,
  val defaultRestSeconds: Int? = null,
  val defaultStationPresetId: String? = null,
  val systemicCostFactor: Double,
  val measurementProfile: MeasurementProfile,
  val majorSubregionRatios: MajorSubregionRatios,
)

internal data class SimCatalogSeedResult(
  val catalogPath: String,
  val curatedCount: Int,
  val matchedExactCount: Int,
  val matchedSynonymCount: Int,
  val createdCustomCount: Int,
  val exerciseIdByFitNotesName: Map<String, String>,
)

/**
 * Loads `curated_exercises.json` read-only onto pure JVM, seeds an [ExerciseStore], and
 * auto-maps FitNotes exercise names (exact canonical -> synonym -> deterministic custom exercise).
 */
internal object SimCatalogLoader {
  private val json = Json { ignoreUnknownKeys = true }

  fun resolveCatalogFile(explicitPath: String? = null): File {
    val candidates = buildList {
      if (!explicitPath.isNullOrBlank()) add(File(explicitPath))
      System.getProperty("gitgood.catalog.path")?.takeIf { it.isNotBlank() }?.let { add(File(it)) }
      add(File("core/database/src/main/assets/catalog/curated_exercises.json"))
      add(File("../../core/database/src/main/assets/catalog/curated_exercises.json"))
      add(File("../core/database/src/main/assets/catalog/curated_exercises.json"))
    }
    return candidates.firstOrNull { it.isFile }
      ?: error(
        "Could not locate curated_exercises.json. Pass --catalog <path>. Tried: " +
          candidates.joinToString(", ") { it.path },
      )
  }

  suspend fun mapAndCreateCustomExercises(
    exerciseStore: ExerciseStore,
    loadedSeed: LoadedSeedCatalog,
    bundle: FitNotesParsedBundle,
    createdAtUtc: Long,
  ): SimCatalogSeedResult {
    val familiesById = loadedSeed.families.associateBy { it.id }
    val seedFamiliesByDim = loadedSeed.families.groupBy { it.reactiveDimension }
    val allExercises = exerciseStore.getAllExercises()
    val metaByName = bundle.exerciseMetadata.associateBy { normalizeName(it.name) }
    val uniqueNames = bundle.workoutRows.map { it.exerciseName.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    val hasCardioByName = bundle.workoutRows.groupBy { it.exerciseName.trim() }.mapValues { (_, rows) ->
      rows.any { (it.distance ?: 0.0) > 0.0 || (it.durationSeconds ?: 0) > 0 } &&
        rows.all { (it.reps ?: 0) == 0 }
    }

    val mapping = LinkedHashMap<String, String>()
    var exactMatches = 0
    var synonymMatches = 0
    var createdCustom = 0

    for (rawName in uniqueNames) {
      val norm = normalizeName(rawName)
      val exact = allExercises.firstOrNull { normalizeName(it.exercise.canonicalName) == norm }
      if (exact != null) {
        mapping[rawName] = exact.exercise.uuid
        exactMatches++
        continue
      }
      val synonym = allExercises.firstOrNull { ex ->
        ex.exercise.synonyms.any { normalizeName(it) == norm }
      }
      if (synonym != null) {
        mapping[rawName] = synonym.exercise.uuid
        synonymMatches++
        continue
      }

      val meta = metaByName[norm]
      val isCardio = hasCardioByName[rawName] == true ||
        meta?.category?.lowercase(Locale.ROOT)?.contains("cardio") == true
      val (customEx, customVer) = SimCatalogClassifier.buildCustomExercise(
        rawName = rawName,
        meta = meta,
        isCardio = isCardio,
        familiesById = familiesById,
        seedFamiliesByDim = seedFamiliesByDim,
        createdAtUtc = createdAtUtc,
      )
      exerciseStore.upsertExerciseAndVersion(customEx, customVer)
      mapping[rawName] = customEx.uuid
      createdCustom++
    }

    return SimCatalogSeedResult(
      catalogPath = loadedSeed.catalogFile.path,
      curatedCount = loadedSeed.exercises.size,
      matchedExactCount = exactMatches,
      matchedSynonymCount = synonymMatches,
      createdCustomCount = createdCustom,
      exerciseIdByFitNotesName = mapping,
    )
  }

  fun loadSeedRecords(
    explicitCatalogPath: String? = null,
    createdAtUtc: Long = 0L,
  ): LoadedSeedCatalog {
    val file = resolveCatalogFile(explicitCatalogPath)
    val payload = json.decodeFromString<SimSeedCatalogPayload>(file.readText(Charsets.UTF_8))
    val exercises = ArrayList<Exercise>(payload.exercises.size)
    val versions = ArrayList<ExerciseVersion>(payload.exercises.size)
    for (entry in payload.exercises) {
      val versionId = "${entry.uuid}_v1"
      exercises += Exercise(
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
        createdAtUtc = createdAtUtc,
      )
      versions += ExerciseVersion(
        id = versionId,
        exerciseId = entry.uuid,
        versionNum = 1,
        majorSubregionRatios = entry.majorSubregionRatios,
        measurementProfile = entry.measurementProfile,
        familyId = entry.familyId,
        systemicCostFactor = entry.systemicCostFactor,
        createdAtUtc = createdAtUtc,
      )
    }
    return LoadedSeedCatalog(
      catalogFile = file,
      stationPresets = payload.stationPresets,
      families = payload.families,
      exercises = exercises,
      versions = versions,
    )
  }

  private fun normalizeName(raw: String): String =
    raw.trim().lowercase(Locale.ROOT).replace(Regex("""\s+"""), " ")

  internal fun slugify(raw: String): String =
    raw.trim().lowercase(Locale.ROOT)
      .replace(Regex("""[^a-z0-9]+"""), "_")
      .trim('_')
      .ifEmpty { "exercise" }
}

internal data class LoadedSeedCatalog(
  val catalogFile: File,
  val stationPresets: List<StationPreset>,
  val families: List<ExerciseFamily>,
  val exercises: List<Exercise>,
  val versions: List<ExerciseVersion>,
) {
  fun asExerciseIndex(): Map<String, ExerciseWithActiveVersion> {
    val fams = families.associateBy { it.id }
    val vers = versions.associateBy { it.id }
    return exercises.mapNotNull { ex ->
      val v = vers[ex.activeVersionId] ?: return@mapNotNull null
      val f = fams[v.familyId] ?: return@mapNotNull null
      ex.uuid to ExerciseWithActiveVersion(ex, v, f)
    }.toMap()
  }
}
