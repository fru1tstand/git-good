package me.fru1t.gitgood.core.testing.store

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ExerciseDetail
import me.fru1t.gitgood.core.contracts.library.ExerciseListItem
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.library.StationPresetUsage
import me.fru1t.gitgood.core.contracts.library.StationTemplateRef
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SoftConsolidationDismissal
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.SnapshotCapableFake

/** Recorded exercise reference migration event for verification in merge tests. */
data class MigratedExerciseReference(
  val sourceExerciseId: String,
  val targetExerciseId: String,
  val targetActiveVersionId: String,
)

/**
 * In-memory [ExerciseStore] supporting Two-Path catalog filtering, `showHidden`, reference
 * migrations, families, consolidation dismissals, and station presets.
 */
@Singleton
class FakeExerciseStore(
  initialExercises: List<Exercise> = emptyList(),
  initialVersions: List<ExerciseVersion> = emptyList(),
  initialFamilies: List<ExerciseFamily> = emptyList(),
  initialPresets: List<StationPreset> = emptyList(),
  private val clock: FakeClockProvider = FakeClockProvider(),
) : ExerciseStore, SnapshotCapableFake {
  @Inject
  constructor() : this(emptyList())

  private val exercisesFlow = MutableStateFlow(initialExercises.associateBy { it.uuid })
  private val versionsFlow = MutableStateFlow(initialVersions.groupBy { it.exerciseId })
  private val familiesFlow = MutableStateFlow(initialFamilies.associateBy { it.id })
  private val presetsFlow = MutableStateFlow(initialPresets.associateBy { it.id })
  private val dismissalsFlow = MutableStateFlow<List<SoftConsolidationDismissal>>(emptyList())
  private val commitCountsByExercise = MutableStateFlow<Map<String, Int>>(emptyMap())
  private val commitCountsByVersion = MutableStateFlow<Map<String, Int>>(emptyMap())
  private val templateRefsByExercise = MutableStateFlow<Map<String, List<String>>>(emptyMap())

  val migratedReferences = mutableListOf<MigratedExerciseReference>()
  val stationLoggedSetCounts = mutableMapOf<String, Int>()
  val stationTemplateRefs = mutableMapOf<String, List<StationTemplateRef>>()
  private var familyCounter = initialFamilies.size + 1

  fun setCommitUsageCounts(
    byExerciseId: Map<String, Int> = emptyMap(),
    byVersionId: Map<String, Int> = emptyMap(),
    templateRefs: Map<String, List<String>> = emptyMap(),
  ) {
    commitCountsByExercise.value = byExerciseId
    commitCountsByVersion.value = byVersionId
    templateRefsByExercise.value = templateRefs
  }

  override fun observeCatalog(filter: CatalogFilter): Flow<List<ExerciseListItem>> =
    combine(
      exercisesFlow,
      versionsFlow,
      familiesFlow,
      commitCountsByExercise,
      templateRefsByExercise,
    ) { exercises, versionsByEx, families, commitCounts, templateRefs ->
      exercises.values
        .mapNotNull { ex ->
          val versions = versionsByEx[ex.uuid].orEmpty()
          val active = versions.firstOrNull { it.id == ex.activeVersionId }
            ?: versions.maxByOrNull { it.versionNum }
          val family = active?.let { families[it.familyId] }
          if (active == null || family == null) return@mapNotNull null
          if (!exerciseMatchesCatalogFilter(ex, active, filter)) return@mapNotNull null
          ExerciseListItem(
            exercise = ex,
            activeVersion = active,
            familyName = family.name,
            totalCommitsCount = commitCounts[ex.uuid] ?: 0,
            referencedByTemplateIds = templateRefs[ex.uuid].orEmpty(),
          )
        }
        .sortedWith(
          compareBy<ExerciseListItem> { it.exercise.canonicalName.lowercase() }
            .thenBy { it.exercise.uuid },
        )
    }

  override suspend fun getExerciseWithVersions(exerciseId: String): ExerciseDetail? {
    val ex = exercisesFlow.value[exerciseId] ?: return null
    val versions = versionsFlow.value[exerciseId].orEmpty().sortedBy { it.versionNum }
    val active = versions.firstOrNull { it.id == ex.activeVersionId } ?: versions.lastOrNull() ?: return null
    val family = familiesFlow.value[active.familyId] ?: return null
    val verCounts = commitCountsByVersion.value
    return ExerciseDetail(
      exercise = ex,
      activeVersion = active,
      family = family,
      versions = versions,
      totalCommitsCount = commitCountsByExercise.value[exerciseId] ?: 0,
      commitsPerVersionId = versions.associate { it.id to (verCounts[it.id] ?: 0) },
      referencedByTemplateIds = templateRefsByExercise.value[exerciseId].orEmpty(),
    )
  }

  override suspend fun getAllExercises(): List<ExerciseWithActiveVersion> =
    exercisesFlow.value.values.mapNotNull { ex ->
      val versions = versionsFlow.value[ex.uuid].orEmpty()
      val active = versions.firstOrNull { it.id == ex.activeVersionId } ?: versions.maxByOrNull { it.versionNum }
      val family = active?.let { familiesFlow.value[it.familyId] }
      if (active != null && family != null) ExerciseWithActiveVersion(ex, active, family) else null
    }.sortedBy { it.exercise.canonicalName.lowercase() }

  override suspend fun findLocalDuplicates(
    name: String,
    muscleIds: Set<MajorMuscleGroup>,
  ): List<ExerciseListItem> = exercisesFlow.value.values.mapNotNull { ex ->
    val versions = versionsFlow.value[ex.uuid].orEmpty()
    val active = versions.firstOrNull { it.id == ex.activeVersionId } ?: return@mapNotNull null
    val family = familiesFlow.value[active.familyId] ?: return@mapNotNull null
    if (!exerciseMatchesDuplicateCandidate(ex, active, name, muscleIds)) return@mapNotNull null
    ExerciseListItem(
      exercise = ex,
      activeVersion = active,
      familyName = family.name,
      totalCommitsCount = commitCountsByExercise.value[ex.uuid] ?: 0,
      referencedByTemplateIds = templateRefsByExercise.value[ex.uuid].orEmpty(),
    )
  }

  override fun observeFamilies(): Flow<List<ExerciseFamily>> =
    familiesFlow.map { it.values.sortedBy { fam -> fam.name.lowercase() } }

  override suspend fun createFamily(
    name: String,
    primaryMuscle: MajorMuscleGroup,
    reactiveDimension: ReactiveDimension,
    defaultSubRegionShares: Map<MuscleSubRegion, Double>,
  ): ExerciseFamily {
    val family = ExerciseFamily(
      id = "family_${familyCounter++}",
      name = name,
      primaryMuscle = primaryMuscle,
      reactiveDimension = reactiveDimension,
      defaultSubRegionShares = defaultSubRegionShares,
    )
    familiesFlow.value = familiesFlow.value + (family.id to family)
    return family
  }

  override suspend fun upsertExerciseAndVersion(exercise: Exercise, version: ExerciseVersion) {
    exercisesFlow.value = exercisesFlow.value + (exercise.uuid to exercise)
    val existing = versionsFlow.value[exercise.uuid].orEmpty().filterNot { it.id == version.id }
    versionsFlow.value = versionsFlow.value + (exercise.uuid to (existing + version))
  }

  override suspend fun bulkSetHidden(exerciseIds: Set<String>, hidden: Boolean) {
    exercisesFlow.value = exercisesFlow.value.mapValues { (id, ex) ->
      if (id in exerciseIds) ex.copy(isHidden = hidden) else ex
    }
  }

  override fun observeConsolidationDismissals(): Flow<Set<String>> =
    dismissalsFlow.map { list -> list.mapTo(LinkedHashSet()) { it.exerciseId } }

  override suspend fun dismissConsolidation(exerciseId: String, suggestedCanonicalName: String) {
    val dismissal = SoftConsolidationDismissal(
      id = "dismiss_${exerciseId}_${dismissalsFlow.value.size + 1}",
      exerciseId = exerciseId,
      suggestedCanonicalName = suggestedCanonicalName,
      dismissedAtUtc = clock.nowUtcMillis(),
    )
    dismissalsFlow.value = dismissalsFlow.value + dismissal
  }

  override suspend fun migrateExerciseReferences(
    sourceExerciseId: String,
    targetExerciseId: String,
    targetActiveVersionId: String,
  ) {
    migratedReferences.add(
      MigratedExerciseReference(sourceExerciseId, targetExerciseId, targetActiveVersionId),
    )
    val srcCommits = commitCountsByExercise.value[sourceExerciseId] ?: 0
    if (srcCommits > 0) {
      val tgtCommits = commitCountsByExercise.value[targetExerciseId] ?: 0
      commitCountsByExercise.value = commitCountsByExercise.value - sourceExerciseId +
        (targetExerciseId to (tgtCommits + srcCommits))
    }
    val srcTemplates = templateRefsByExercise.value[sourceExerciseId].orEmpty()
    if (srcTemplates.isNotEmpty()) {
      val tgtTemplates = (templateRefsByExercise.value[targetExerciseId].orEmpty() + srcTemplates).distinct()
      templateRefsByExercise.value = templateRefsByExercise.value - sourceExerciseId +
        (targetExerciseId to tgtTemplates)
    }
  }

  override suspend fun deleteExercise(exerciseId: String) {
    exercisesFlow.value = exercisesFlow.value - exerciseId
    versionsFlow.value = versionsFlow.value - exerciseId
    dismissalsFlow.value = dismissalsFlow.value.filterNot { it.exerciseId == exerciseId }
    commitCountsByExercise.value = commitCountsByExercise.value - exerciseId
    templateRefsByExercise.value = templateRefsByExercise.value - exerciseId
  }

  override fun observeStationPresets(): Flow<List<StationPreset>> =
    presetsFlow.map { it.values.sortedBy { p -> p.name.lowercase() } }

  override suspend fun getAllStationPresets(): List<StationPreset> =
    presetsFlow.value.values.sortedBy { it.name.lowercase() }

  override suspend fun getStationPresetUsage(presetId: String): StationPresetUsage =
    computeStationPresetUsage(presetId, exercisesFlow.value.values, stationLoggedSetCounts, stationTemplateRefs)

  override suspend fun upsertStationPreset(preset: StationPreset) {
    presetsFlow.value = presetsFlow.value + (preset.id to preset)
  }

  override suspend fun hideStationPresetAndClearDefaults(presetId: String) {
    presetsFlow.value[presetId]?.let { presetsFlow.value = presetsFlow.value + (presetId to it.copy(isHidden = true)) }
    exercisesFlow.value = clearExerciseStationDefaults(exercisesFlow.value, presetId)
    stationTemplateRefs.remove(presetId)
  }

  override suspend fun unhideStationPreset(presetId: String) {
    presetsFlow.value[presetId]?.let { presetsFlow.value = presetsFlow.value + (presetId to it.copy(isHidden = false)) }
  }

  override suspend fun deleteStationPresetAndClearDefaults(presetId: String) {
    exercisesFlow.value = clearExerciseStationDefaults(exercisesFlow.value, presetId)
    stationTemplateRefs.remove(presetId)
    presetsFlow.value = presetsFlow.value - presetId
  }

  override suspend fun updateExerciseDefaultStation(
    exerciseId: String,
    presetId: String?,
    clearPrompt: Boolean,
  ) {
    exercisesFlow.value[exerciseId]?.let { ex ->
      val updated = ex.copy(
        defaultStationPresetId = presetId,
        needsStationDefaultPrompt = if (clearPrompt) false else ex.needsStationDefaultPrompt,
      )
      exercisesFlow.value = exercisesFlow.value + (exerciseId to updated)
    }
  }

  override suspend fun deleteStationPreset(presetId: String) {
    presetsFlow.value = presetsFlow.value - presetId
  }

  override fun captureSnapshot(): Any = FakeExerciseStoreSnapshot(
    exercises = exercisesFlow.value,
    versions = versionsFlow.value,
    families = familiesFlow.value,
    presets = presetsFlow.value,
    dismissals = dismissalsFlow.value,
    commitCountsByExercise = commitCountsByExercise.value,
    commitCountsByVersion = commitCountsByVersion.value,
    templateRefsByExercise = templateRefsByExercise.value,
    migratedReferences = migratedReferences.toList(),
    stationLoggedSetCounts = stationLoggedSetCounts.toMap(),
    stationTemplateRefs = stationTemplateRefs.toMap(),
    familyCounter = familyCounter,
  )

  override fun restoreSnapshot(snapshot: Any) {
    val snap = snapshot as FakeExerciseStoreSnapshot
    exercisesFlow.value = snap.exercises
    versionsFlow.value = snap.versions
    familiesFlow.value = snap.families
    presetsFlow.value = snap.presets
    dismissalsFlow.value = snap.dismissals
    commitCountsByExercise.value = snap.commitCountsByExercise
    commitCountsByVersion.value = snap.commitCountsByVersion
    templateRefsByExercise.value = snap.templateRefsByExercise
    migratedReferences.clear()
    migratedReferences.addAll(snap.migratedReferences)
    stationLoggedSetCounts.clear()
    stationLoggedSetCounts.putAll(snap.stationLoggedSetCounts)
    stationTemplateRefs.clear()
    stationTemplateRefs.putAll(snap.stationTemplateRefs)
    familyCounter = snap.familyCounter
  }
}
