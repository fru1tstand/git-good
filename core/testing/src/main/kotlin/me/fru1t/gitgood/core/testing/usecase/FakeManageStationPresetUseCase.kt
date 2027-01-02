package me.fru1t.gitgood.core.testing.usecase

import javax.inject.Inject
import javax.inject.Singleton
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.library.ManageStationPresetUseCase
import me.fru1t.gitgood.core.contracts.library.SaveStationPresetOutcome
import me.fru1t.gitgood.core.contracts.library.SaveStationPresetResult
import me.fru1t.gitgood.core.contracts.library.StationPresetUsage
import me.fru1t.gitgood.core.model.StationPreset

@Singleton
class FakeManageStationPresetUseCase : ManageStationPresetUseCase {
  @Inject
  constructor()

  var nextUsage: StationPresetUsage? = null
  var nextSaveResult: AppResult<SaveStationPresetResult>? = null
  var nextUnitResult: AppResult<Unit> = AppResult.Ok(Unit)

  val recordedInspections = mutableListOf<String>()
  val recordedSaves = mutableListOf<Pair<StationPreset, Boolean>>()
  val recordedHides = mutableListOf<String>()
  val recordedUnhides = mutableListOf<String>()
  val recordedDeletes = mutableListOf<String>()
  val recordedAssignments = mutableListOf<Pair<String, String>>()

  override suspend fun inspectUsage(presetId: String): StationPresetUsage {
    recordedInspections.add(presetId)
    return nextUsage ?: StationPresetUsage(
      presetId = presetId,
      loggedSetCount = 0,
      defaultExerciseIds = emptyList(),
      defaultExerciseNames = emptyList(),
      templateOverrideRefs = emptyList(),
    )
  }

  override suspend fun saveOrDeduplicatePreset(
    candidate: StationPreset,
    isEditingExisting: Boolean,
  ): AppResult<SaveStationPresetResult> {
    recordedSaves.add(candidate to isEditingExisting)
    return nextSaveResult ?: AppResult.Ok(
      SaveStationPresetResult(
        preset = candidate,
        outcome = if (isEditingExisting) SaveStationPresetOutcome.UPDATED else SaveStationPresetOutcome.CREATED,
      ),
    )
  }

  override suspend fun hidePreset(presetId: String): AppResult<Unit> {
    recordedHides.add(presetId)
    return nextUnitResult
  }

  override suspend fun unhidePreset(presetId: String): AppResult<Unit> {
    recordedUnhides.add(presetId)
    return nextUnitResult
  }

  override suspend fun deletePresetIfUnused(presetId: String): AppResult<Unit> {
    recordedDeletes.add(presetId)
    return nextUnitResult
  }

  override suspend fun assignExerciseDefaultStation(
    exerciseId: String,
    presetId: String,
  ): AppResult<Unit> {
    recordedAssignments.add(exerciseId to presetId)
    return nextUnitResult
  }
}
