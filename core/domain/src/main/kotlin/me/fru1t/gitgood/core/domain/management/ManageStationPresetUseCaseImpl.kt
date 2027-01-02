package me.fru1t.gitgood.core.domain.management

import java.util.UUID
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ManageStationPresetUseCase
import me.fru1t.gitgood.core.contracts.library.SaveStationPresetOutcome
import me.fru1t.gitgood.core.contracts.library.SaveStationPresetResult
import me.fru1t.gitgood.core.contracts.library.StationPresetUsage
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.hardwareSignature

/**
 * Manages hardware-only [StationPreset] inspection, deduplication, hide/unhide, unused deletion,
 * and exercise default assignment (`Views 9, 29`).
 */
class ManageStationPresetUseCaseImpl @Inject constructor(
  private val exerciseStore: ExerciseStore,
  private val transactionRunner: TransactionRunner,
) : ManageStationPresetUseCase {

  override suspend fun inspectUsage(presetId: String): StationPresetUsage =
    exerciseStore.getStationPresetUsage(presetId)

  override suspend fun saveOrDeduplicatePreset(
    candidate: StationPreset,
    isEditingExisting: Boolean,
  ): AppResult<SaveStationPresetResult> {
    validateCandidate(candidate)?.let { return AppResult.Err(it) }

    val normalized = candidate.copy(
      id = candidate.id.trim().ifEmpty { "preset_${UUID.randomUUID().toString().take(8)}" },
      name = candidate.name.trim(),
    )
    val signature = normalized.hardwareSignature()

    return transactionRunner.inTransaction {
      val allPresets = exerciseStore.getAllStationPresets()
      if (!isEditingExisting) {
        val matching = allPresets.firstOrNull { !it.isHidden && it.hardwareSignature() == signature }
          ?: allPresets.firstOrNull { it.hardwareSignature() == signature }
        if (matching != null) {
          return@inTransaction if (matching.isHidden) {
            exerciseStore.unhideStationPreset(matching.id)
            AppResult.Ok(
              SaveStationPresetResult(
                preset = matching.copy(isHidden = false),
                outcome = SaveStationPresetOutcome.RESTORED_HIDDEN,
              ),
            )
          } else {
            AppResult.Ok(
              SaveStationPresetResult(
                preset = matching,
                outcome = SaveStationPresetOutcome.MATCHED_EXISTING,
              ),
            )
          }
        }
        val toCreate = normalized.copy(isHidden = false)
        exerciseStore.upsertStationPreset(toCreate)
        AppResult.Ok(SaveStationPresetResult(preset = toCreate, outcome = SaveStationPresetOutcome.CREATED))
      } else {
        val existing = allPresets.firstOrNull { it.id == normalized.id }
          ?: return@inTransaction AppResult.Err(AppError.NotFound("StationPreset", normalized.id))
        val conflict = allPresets.firstOrNull {
          it.id != normalized.id && it.hardwareSignature() == signature
        }
        if (conflict != null) {
          return@inTransaction AppResult.Err(
            AppError.ValidationError("stationPreset", "Matches existing station \"${conflict.name}\""),
          )
        }
        val toUpdate = normalized.copy(isHidden = existing.isHidden)
        exerciseStore.upsertStationPreset(toUpdate)
        AppResult.Ok(SaveStationPresetResult(preset = toUpdate, outcome = SaveStationPresetOutcome.UPDATED))
      }
    }
  }

  override suspend fun hidePreset(presetId: String): AppResult<Unit> =
    transactionRunner.inTransaction {
      if (exerciseStore.getAllStationPresets().none { it.id == presetId }) {
        return@inTransaction AppResult.Err(AppError.NotFound("StationPreset", presetId))
      }
      exerciseStore.hideStationPresetAndClearDefaults(presetId)
      AppResult.Ok(Unit)
    }

  override suspend fun unhidePreset(presetId: String): AppResult<Unit> =
    transactionRunner.inTransaction {
      if (exerciseStore.getAllStationPresets().none { it.id == presetId }) {
        return@inTransaction AppResult.Err(AppError.NotFound("StationPreset", presetId))
      }
      exerciseStore.unhideStationPreset(presetId)
      AppResult.Ok(Unit)
    }

  override suspend fun deletePresetIfUnused(presetId: String): AppResult<Unit> =
    transactionRunner.inTransaction {
      if (exerciseStore.getAllStationPresets().none { it.id == presetId }) {
        return@inTransaction AppResult.Err(AppError.NotFound("StationPreset", presetId))
      }
      val usage = exerciseStore.getStationPresetUsage(presetId)
      if (usage.loggedSetCount > 0) {
        return@inTransaction AppResult.Err(
          AppError.InvariantBlocked(
            code = "STATION_PRESET_IN_USE",
            reason = "Cannot delete station used by logged sets; hide it instead.",
          ),
        )
      }
      exerciseStore.deleteStationPresetAndClearDefaults(presetId)
      AppResult.Ok(Unit)
    }

  override suspend fun assignExerciseDefaultStation(
    exerciseId: String,
    presetId: String,
  ): AppResult<Unit> = transactionRunner.inTransaction {
    if (exerciseStore.getExerciseWithVersions(exerciseId) == null) {
      return@inTransaction AppResult.Err(AppError.NotFound("Exercise", exerciseId))
    }
    if (exerciseStore.getAllStationPresets().none { it.id == presetId }) {
      return@inTransaction AppResult.Err(AppError.NotFound("StationPreset", presetId))
    }
    exerciseStore.updateExerciseDefaultStation(exerciseId, presetId, clearPrompt = true)
    AppResult.Ok(Unit)
  }

  private fun validateCandidate(candidate: StationPreset): AppError.ValidationError? {
    if (candidate.name.isBlank()) {
      return AppError.ValidationError("name", "Station name cannot be blank.")
    }
    if (!candidate.pulleyRatio.isFinite() || candidate.pulleyRatio <= 0.0) {
      return AppError.ValidationError("pulleyRatio", "Pulley ratio must be positive.")
    }
    if (!candidate.baseWeightSi.isFinite() || candidate.baseWeightSi < 0.0) {
      return AppError.ValidationError("baseWeightSi", "Base weight must be >= 0.")
    }
    if (candidate.stepsByUnit.isEmpty() ||
      candidate.stepsByUnit.values.any { steps ->
        !steps.fine.isFinite() || steps.fine <= 0.0 ||
          (steps.large != null && (!steps.large!!.isFinite() || steps.large!! <= 0.0))
      }
    ) {
      return AppError.ValidationError("stepsByUnit", "Increment steps must be positive.")
    }
    return null
  }
}
