package me.fru1t.gitgood.core.database.store.planning

import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ExerciseDetail
import me.fru1t.gitgood.core.contracts.library.ExerciseListItem
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.library.StationPresetUsage
import me.fru1t.gitgood.core.contracts.library.StationTemplateRef
import me.fru1t.gitgood.core.database.converter.RoomJsonCodec
import me.fru1t.gitgood.core.database.dao.CatalogDao
import me.fru1t.gitgood.core.database.entity.SoftConsolidationDismissalEntity
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot

/** Room-backed [ExerciseStore] implementation for catalog, family, dismissal, and station preset persistence. */
@Singleton
class ExerciseStoreImpl @Inject constructor(
  private val catalogDao: CatalogDao,
  private val clockProvider: ClockProvider,
  private val dispatcherProvider: DispatcherProvider,
) : ExerciseStore {

  override fun observeCatalog(filter: CatalogFilter): Flow<List<ExerciseListItem>> =
    combine(
      catalogDao.observeAllExercises(),
      catalogDao.observeAllExerciseVersions(),
      catalogDao.observeAllFamilies(),
      catalogDao.observeExerciseCommitCounts(),
      catalogDao.observeExerciseTemplateReferences(),
    ) { exercises, versions, families, commitCounts, templateRefs ->
      val versionsByExercise = versions.map { it.toDomain() }.groupBy { it.exerciseId }
      val familiesById = families.associate { it.id to it.toDomain() }
      val commitCountMap = commitCounts.associate { it.exerciseId to it.commitCount }
      val templateRefsMap = templateRefs.groupBy({ it.exerciseId }, { it.templateId })

      exercises.mapNotNull { entity ->
        val ex = entity.toDomain()
        val active = resolveActiveVersion(ex, versionsByExercise[ex.uuid].orEmpty())
          ?: return@mapNotNull null
        val family = familiesById[active.familyId] ?: return@mapNotNull null
        if (!matchesCatalogFilter(ex, active, filter)) return@mapNotNull null
        ExerciseListItem(
          exercise = ex,
          activeVersion = active,
          familyName = family.name,
          totalCommitsCount = commitCountMap[ex.uuid] ?: 0,
          referencedByTemplateIds = templateRefsMap[ex.uuid].orEmpty(),
        )
      }.sortedForCatalog()
    }.flowOn(dispatcherProvider.default)

  override suspend fun getExerciseWithVersions(exerciseId: String): ExerciseDetail? =
    withContext(dispatcherProvider.io) {
      val exercise = catalogDao.getExerciseById(exerciseId)?.toDomain() ?: return@withContext null
      val versions = catalogDao.getVersionsForExercise(exerciseId)
        .map { it.toDomain() }
        .sortedBy { it.versionNum }
      val active = resolveActiveVersion(exercise, versions) ?: return@withContext null
      val family = catalogDao.getFamilyById(active.familyId)?.toDomain() ?: return@withContext null
      val versionCommits = catalogDao.getCommitCountsPerVersion(exerciseId)
        .associate { it.versionId to it.commitCount }
      val totalCommits = catalogDao.observeExerciseCommitCounts().first()
        .firstOrNull { it.exerciseId == exerciseId }?.commitCount ?: 0
      val templateIds = catalogDao.getTemplateIdsForExercise(exerciseId)

      ExerciseDetail(
        exercise = exercise,
        activeVersion = active,
        family = family,
        versions = versions,
        totalCommitsCount = totalCommits,
        commitsPerVersionId = versions.associate { it.id to (versionCommits[it.id] ?: 0) },
        referencedByTemplateIds = templateIds,
      )
    }

  override suspend fun getAllExercises(): List<ExerciseWithActiveVersion> =
    withContext(dispatcherProvider.io) {
      val exercises = catalogDao.getAllExercises().map { it.toDomain() }
      val versionsByExercise = catalogDao.getAllVersions().map { it.toDomain() }.groupBy { it.exerciseId }
      val familiesById = catalogDao.getAllFamilies().associate { it.id to it.toDomain() }

      exercises.mapNotNull { ex ->
        val active = resolveActiveVersion(ex, versionsByExercise[ex.uuid].orEmpty())
          ?: return@mapNotNull null
        val family = familiesById[active.familyId] ?: return@mapNotNull null
        ExerciseWithActiveVersion(
          exercise = ex,
          activeVersion = active,
          family = family,
        )
      }.sortedWith(
        compareBy<ExerciseWithActiveVersion> { it.exercise.canonicalName.lowercase() }
          .thenBy { it.exercise.uuid },
      )
    }

  override suspend fun findLocalDuplicates(
    name: String,
    muscleIds: Set<MajorMuscleGroup>,
  ): List<ExerciseListItem> = withContext(dispatcherProvider.io) {
    val exercises = catalogDao.getAllExercises().map { it.toDomain() }
    val versionsByExercise = catalogDao.getAllVersions().map { it.toDomain() }.groupBy { it.exerciseId }
    val familiesById = catalogDao.getAllFamilies().associate { it.id to it.toDomain() }
    val commitCountMap = catalogDao.observeExerciseCommitCounts().first()
      .associate { it.exerciseId to it.commitCount }
    val templateRefsMap = catalogDao.observeExerciseTemplateReferences().first()
      .groupBy({ it.exerciseId }, { it.templateId })

    exercises.mapNotNull { ex ->
      val active = resolveActiveVersion(ex, versionsByExercise[ex.uuid].orEmpty())
        ?: return@mapNotNull null
      val family = familiesById[active.familyId] ?: return@mapNotNull null
      if (!matchesDuplicateCandidate(ex, active, name, muscleIds)) return@mapNotNull null
      ExerciseListItem(
        exercise = ex,
        activeVersion = active,
        familyName = family.name,
        totalCommitsCount = commitCountMap[ex.uuid] ?: 0,
        referencedByTemplateIds = templateRefsMap[ex.uuid].orEmpty(),
      )
    }.sortedForCatalog()
  }

  override fun observeFamilies(): Flow<List<ExerciseFamily>> =
    catalogDao.observeAllFamilies()
      .map { list -> list.map { it.toDomain() }.sortedBy { it.name.lowercase() } }
      .flowOn(dispatcherProvider.default)

  override suspend fun createFamily(
    name: String,
    primaryMuscle: MajorMuscleGroup,
    reactiveDimension: ReactiveDimension,
    defaultSubRegionShares: Map<MuscleSubRegion, Double>,
  ): ExerciseFamily = withContext(dispatcherProvider.io) {
    val family = ExerciseFamily(
      id = "fam_${UUID.randomUUID()}",
      name = name,
      primaryMuscle = primaryMuscle,
      reactiveDimension = reactiveDimension,
      defaultSubRegionShares = defaultSubRegionShares,
    )
    catalogDao.upsertFamily(family.toEntity())
    family
  }

  override suspend fun upsertExerciseAndVersion(
    exercise: Exercise,
    version: ExerciseVersion,
  ) {
    withContext(dispatcherProvider.io) {
      catalogDao.upsertExerciseAndVersion(exercise.toEntity(), version.toEntity())
    }
  }

  override suspend fun bulkSetHidden(exerciseIds: Set<String>, hidden: Boolean) {
    if (exerciseIds.isEmpty()) return
    withContext(dispatcherProvider.io) {
      exerciseIds.toList().chunked(SQLITE_MAX_BIND_CHUNK).forEach { chunk ->
        catalogDao.setHiddenForIds(chunk, hidden)
      }
    }
  }

  override fun observeConsolidationDismissals(): Flow<Set<String>> =
    catalogDao.observeConsolidationDismissedExerciseIds()
      .map { it.toSet() }
      .flowOn(dispatcherProvider.default)

  override suspend fun dismissConsolidation(
    exerciseId: String,
    suggestedCanonicalName: String,
  ) {
    withContext(dispatcherProvider.io) {
      catalogDao.upsertConsolidationDismissal(
        SoftConsolidationDismissalEntity(
          id = "dismiss_${UUID.randomUUID()}",
          exerciseId = exerciseId,
          suggestedCanonicalName = suggestedCanonicalName,
          dismissedAtUtc = clockProvider.nowUtcMillis(),
        ),
      )
    }
  }

  override suspend fun migrateExerciseReferences(
    sourceExerciseId: String,
    targetExerciseId: String,
    targetActiveVersionId: String,
  ) {
    if (sourceExerciseId == targetExerciseId) return
    withContext(dispatcherProvider.io) {
      catalogDao.migrateExerciseReferences(
        sourceExerciseId = sourceExerciseId,
        targetExerciseId = targetExerciseId,
        targetActiveVersionId = targetActiveVersionId,
      )
    }
  }

  override suspend fun deleteExercise(exerciseId: String) {
    withContext(dispatcherProvider.io) {
      catalogDao.deleteExerciseById(exerciseId)
    }
  }

  override fun observeStationPresets(): Flow<List<StationPreset>> =
    catalogDao.observeStationPresets()
      .map { list -> list.map { it.toDomain() }.sortedBy { it.name.lowercase() } }
      .flowOn(dispatcherProvider.default)

  override suspend fun getAllStationPresets(): List<StationPreset> =
    withContext(dispatcherProvider.io) {
      catalogDao.getAllStationPresets().map { it.toDomain() }.sortedBy { it.name.lowercase() }
    }

  override suspend fun getStationPresetUsage(presetId: String): StationPresetUsage =
    withContext(dispatcherProvider.io) {
      val loggedSetCount = catalogDao.getCommitSetStationSnapshotsLike(presetId).count { raw ->
        runCatching { RoomJsonCodec.json.decodeFromString<StationSnapshot>(raw).presetId == presetId }
          .getOrDefault(false)
      }
      val exercises = catalogDao.getExercisesUsingDefaultStation(presetId)
      val templateRefs = catalogDao.getTemplatesUsingStationOverride(presetId).map {
        StationTemplateRef(templateId = it.templateId, templateName = it.templateName)
      }
      StationPresetUsage(
        presetId = presetId,
        loggedSetCount = loggedSetCount,
        defaultExerciseIds = exercises.map { it.uuid },
        defaultExerciseNames = exercises.map { it.canonicalName },
        templateOverrideRefs = templateRefs,
      )
    }

  override suspend fun upsertStationPreset(preset: StationPreset) {
    withContext(dispatcherProvider.io) {
      catalogDao.upsertStationPreset(preset.toEntity())
    }
  }

  override suspend fun hideStationPresetAndClearDefaults(presetId: String) {
    withContext(dispatcherProvider.io) {
      catalogDao.hideStationPresetAndClearDefaults(presetId)
    }
  }

  override suspend fun unhideStationPreset(presetId: String) {
    withContext(dispatcherProvider.io) {
      catalogDao.setStationPresetHidden(presetId, hidden = false)
    }
  }

  override suspend fun deleteStationPresetAndClearDefaults(presetId: String) {
    withContext(dispatcherProvider.io) {
      catalogDao.deleteStationPresetAndClearDefaults(presetId)
    }
  }

  override suspend fun updateExerciseDefaultStation(
    exerciseId: String,
    presetId: String?,
    clearPrompt: Boolean,
  ) {
    withContext(dispatcherProvider.io) {
      catalogDao.updateExerciseDefaultStation(exerciseId, presetId, clearPrompt)
    }
  }

  override suspend fun deleteStationPreset(presetId: String) {
    withContext(dispatcherProvider.io) {
      catalogDao.deleteStationPresetById(presetId)
    }
  }

  private companion object {
    const val SQLITE_MAX_BIND_CHUNK = 500
  }
}
