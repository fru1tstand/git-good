package me.fru1t.gitgood.feature.workout.station

import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot

/** Draft-context loader and preset CRUD / Apply action handler for [StationPresetViewModel]. */
internal class StationPresetActionsHandler(
  private val exerciseStore: ExerciseStore,
  private val draftStore: DraftStore,
  private val mutateDraftUseCase: MutateDraftUseCase,
  private val dispatchers: DispatcherProvider,
  private val scope: CoroutineScope,
  private val currentContent: () -> StationPresetContent?,
  private val updateContent: ((StationPresetContent) -> StationPresetContent) -> Unit,
  private val emitEffect: (StationPresetUiEffect) -> Unit,
) {

  data class DraftStationContext(
    val snapshot: StationSnapshot,
    val loadMode: LoadMode,
    val bodyweightFraction: Double,
    val previewRawAnchor: Double?,
  )

  suspend fun loadDraftExerciseContext(draftExerciseId: String?): DraftStationContext? {
    val targetId = draftExerciseId ?: return null
    val draft = draftStore.getActiveDraft() ?: return null
    val exAgg = draft.sections.flatMap { it.exercises }.firstOrNull { it.exercise.id == targetId } ?: return null
    val detail = exerciseStore.getExerciseWithVersions(exAgg.exercise.exerciseId)
    val sampleAnchor = exAgg.sets.firstOrNull { !it.isCompleted }?.plannedAnchor
      ?: exAgg.sets.lastOrNull()?.actualAnchor
      ?: exAgg.sets.lastOrNull()?.plannedAnchor
    return DraftStationContext(
      snapshot = exAgg.exercise.stationSnapshot,
      loadMode = detail?.exercise?.defaultLoadMode ?: exAgg.exercise.stationSnapshot.loadMode,
      bodyweightFraction = detail?.exercise?.bodyweightFraction ?: exAgg.exercise.stationSnapshot.bodyweightFraction,
      previewRawAnchor = sampleAnchor,
    )
  }

  fun deletePreset(presetId: String) {
    scope.launch(dispatchers.io) {
      exerciseStore.deleteStationPreset(presetId)
      updateContent {
        it.copy(
          editingPresetId = if (it.editingPresetId == presetId) null else it.editingPresetId,
          selectedPresetId = if (it.selectedPresetId == presetId) null else it.selectedPresetId,
        )
      }
      emitEffect(StationPresetUiEffect.ShowMessage("Station preset deleted"))
    }
  }

  fun savePreset() {
    val current = currentContent() ?: return
    val validation = StationPresetUiMapper.validateStationForm(
      current.pulleyRatioInput,
      current.baseWeightInput,
      current.incrementStepInput,
      current.largeIncrementStepInput,
    )
    val name = current.presetNameInput.trim()
    val nameErr = if (name.isEmpty()) "Enter a preset name" else null
    if (!validation.isValid || nameErr != null) {
      updateContent {
        it.copy(
          pulleyRatioError = validation.pulleyRatioError,
          baseWeightError = validation.baseWeightError,
          incrementStepError = validation.incrementStepError,
          presetNameError = nameErr,
        )
      }
      return
    }
    val stepsByUnit = StationPresetUiMapper.parseStepsByUnit(
      stepsByUnit = current.stepsByUnit,
      activeUnit = current.inputUnit,
      activeFine = validation.incrementStep!!,
      activeLarge = validation.largeIncrementStep,
    )
    val preset = StationPreset(
      id = current.editingPresetId ?: "station_${UUID.randomUUID()}",
      name = name,
      pulleyRatio = validation.pulleyRatio!!,
      implementCount = current.implementCount.coerceIn(1, 2),
      baseWeightSi = SiConversions.inputToSi(validation.baseWeight!!, current.inputUnit),
      stepsByUnit = stepsByUnit,
    )
    updateContent { it.copy(isSaving = true, presetNameError = null, submitError = null) }
    scope.launch(dispatchers.io) {
      exerciseStore.upsertStationPreset(preset)
      updateContent {
        it.copy(isSaving = false, editingPresetId = null, selectedPresetId = preset.id)
      }
      emitEffect(StationPresetUiEffect.ShowMessage("Saved preset \"${preset.name}\""))
    }
  }

  fun submitApplyOrDone() {
    val current = currentContent() ?: return
    if (current.mode == StationSheetMode.LIBRARY_MANAGE) {
      emitEffect(StationPresetUiEffect.Dismissed)
      return
    }
    val validation = StationPresetUiMapper.validateStationForm(
      current.pulleyRatioInput,
      current.baseWeightInput,
      current.incrementStepInput,
      current.largeIncrementStepInput,
    )
    if (!validation.isValid) {
      updateContent {
        it.copy(
          pulleyRatioError = validation.pulleyRatioError,
          baseWeightError = validation.baseWeightError,
          incrementStepError = validation.incrementStepError,
        )
      }
      return
    }
    val snapshot = StationPresetUiMapper.buildSnapshot(
      presetId = current.selectedPresetId,
      presetName = current.presetNameInput,
      pulleyRatio = validation.pulleyRatio!!,
      implementCount = current.implementCount,
      loadMode = current.exerciseLoadMode,
      bodyweightFraction = current.exerciseBodyweightFraction,
      baseWeight = validation.baseWeight!!,
      incrementStep = validation.incrementStep!!,
      largeIncrementStep = validation.largeIncrementStep,
      inputUnit = current.inputUnit,
    )
    val snapshotJson = Json.encodeToString(StationSnapshot.serializer(), snapshot)

    if (current.mode == StationSheetMode.DEFAULT_PICK) {
      emitEffect(
        StationPresetUiEffect.CompletedWithSnapshot(
          resultKey = NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT,
          snapshotJson = snapshotJson,
          presetId = current.selectedPresetId,
        ),
      )
      return
    }

    val targetDraftExerciseId = current.draftExerciseId
    if (targetDraftExerciseId == null) {
      updateContent { it.copy(submitError = "Missing draftExerciseId for DRAFT_APPLY mode.") }
      return
    }
    updateContent { it.copy(isSaving = true, submitError = null) }
    scope.launch(dispatchers.io) {
      when (val res = mutateDraftUseCase.applyStationToDraft(targetDraftExerciseId, snapshot)) {
        is AppResult.Ok -> {
          updateContent { it.copy(isSaving = false) }
          emitEffect(
            StationPresetUiEffect.CompletedWithSnapshot(
              resultKey = NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT,
              snapshotJson = snapshotJson,
              presetId = current.selectedPresetId,
            ),
          )
        }

        is AppResult.Err -> {
          updateContent {
            it.copy(isSaving = false, submitError = StationPresetUiMapper.formatAppError(res.error))
          }
        }
      }
    }
  }
}
