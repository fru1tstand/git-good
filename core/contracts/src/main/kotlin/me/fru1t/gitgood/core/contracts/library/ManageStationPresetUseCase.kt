package me.fru1t.gitgood.core.contracts.library

import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.StationPreset

/** Outcome of saving or deduplicating a [StationPreset]. */
@Serializable
enum class SaveStationPresetOutcome {
  CREATED,
  UPDATED,
  RESTORED_HIDDEN,
  MATCHED_EXISTING,
}

/** Result returned by [ManageStationPresetUseCase.saveOrDeduplicatePreset]. */
@Serializable
data class SaveStationPresetResult(
  val preset: StationPreset,
  val outcome: SaveStationPresetOutcome,
)

/** Manages hardware-only [StationPreset] inspection, deduplication, hide/unhide, deletion, and assignment. */
interface ManageStationPresetUseCase {
  suspend fun inspectUsage(presetId: String): StationPresetUsage

  suspend fun saveOrDeduplicatePreset(
    candidate: StationPreset,
    isEditingExisting: Boolean,
  ): AppResult<SaveStationPresetResult>

  suspend fun hidePreset(presetId: String): AppResult<Unit>

  suspend fun unhidePreset(presetId: String): AppResult<Unit>

  suspend fun deletePresetIfUnused(presetId: String): AppResult<Unit>

  suspend fun assignExerciseDefaultStation(
    exerciseId: String,
    presetId: String,
  ): AppResult<Unit>
}
