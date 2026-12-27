package me.fru1t.gitgood.tools.sim

import java.io.File
import java.util.Locale
import me.fru1t.gitgood.core.contracts.history.FitNotesParsedBundle
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.DefaultCatalogParser
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.StationPreset

internal data class SimCatalogSeedResult(
  val catalogPath: String,
  val curatedCount: Int,
  val matchedExactCount: Int,
  val matchedSynonymCount: Int,
  val createdCustomCount: Int,
  val exerciseIdByFitNotesName: Map<String, String>,
)

/**
 * Loads `default_catalog.json` read-only onto pure JVM via [DefaultCatalogParser], seeds an
 * [ExerciseStore], and auto-maps FitNotes exercise names (exact -> synonym -> deterministic custom).
 */
internal object SimCatalogLoader {

  fun resolveCatalogFile(explicitPath: String? = null): File {
    val candidates = buildList {
      if (!explicitPath.isNullOrBlank()) add(File(explicitPath))
      System.getProperty("gitgood.catalog.path")?.takeIf { it.isNotBlank() }?.let { add(File(it)) }
      add(File("core/database/src/main/assets/catalog/default_catalog.json"))
      add(File("../../core/database/src/main/assets/catalog/default_catalog.json"))
      add(File("../core/database/src/main/assets/catalog/default_catalog.json"))
    }
    return candidates.firstOrNull { it.isFile }
      ?: error(
        "Could not locate default_catalog.json. Pass --catalog <path>. Tried: " +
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
      rows.any { it.exerciseTypeId == 1 } ||
        (rows.any { (it.distance ?: 0.0) > 0.0 || (it.durationSeconds ?: 0) > 0 } &&
          rows.all { (it.reps ?: 0) == 0 })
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
    val payload = DefaultCatalogParser.parseCatalog(file.readText(Charsets.UTF_8))
    val stationPresets = payload.stationPresets.map { it.toDomain() }
    val families = payload.exerciseFamilies.map { it.toDomain() }
    val familiesById = families.associateBy { it.id }
    val profilesById = payload.measurementProfiles.associateBy { it.id }

    val exercises = ArrayList<Exercise>(payload.exercises.size)
    val versions = ArrayList<ExerciseVersion>(payload.exercises.size)
    for (entry in payload.exercises) {
      val family = familiesById[entry.familyId]
        ?: error("Unknown familyId '${entry.familyId}' on catalog exercise '${entry.id}'")
      val profile = profilesById[entry.measurementProfileId]
        ?: MeasurementProfile.byId(entry.measurementProfileId)
        ?: error("Unknown measurementProfileId '${entry.measurementProfileId}' on '${entry.id}'")
      val (exercise, version) = entry.toExerciseAndVersion(
        family = family,
        profile = profile,
        createdAtUtc = createdAtUtc,
      )
      exercises += exercise
      versions += version
    }
    return LoadedSeedCatalog(
      catalogFile = file,
      stationPresets = stationPresets,
      families = families,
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
