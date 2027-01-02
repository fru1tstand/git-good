package me.fru1t.gitgood.feature.workout.station

import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ManageStationPresetUseCase
import me.fru1t.gitgood.core.contracts.library.SaveStationPresetOutcome
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem

/** Context loader, deduplicated preset CRUD, hide/delete confirmation, and Apply handler. */
internal class StationPresetActionsHandler(
  private val exerciseStore: ExerciseStore,
  private val draftStore: DraftStore,
  private val mutateDraftUseCase: MutateDraftUseCase,
  private val manageStationPresetUseCase: ManageStationPresetUseCase,
  private val dispatchers: DispatcherProvider,
  private val scope: CoroutineScope,
  private val latestPresets: () -> List<StationPreset>,
  private val latestUnitSystem: () -> UnitSystem,
  private val currentContent: () -> StationPresetContent?,
  private val updateContent: ((StationPresetContent) -> StationPresetContent) -> Unit,
  private val emitEffect: (StationPresetUiEffect) -> Unit,
) {

  suspend fun loadExerciseContext(
    draftExerciseId: String?,
    navArgs: NavRoute.StationPresetSheet?,
  ): StationPresetStateHelpers.StationExerciseContext {
    if (draftExerciseId != null) {
      val draft = draftStore.getActiveDraft()
      val exAgg = draft?.sections?.flatMap { it.exercises }?.firstOrNull { it.exercise.id == draftExerciseId }
      if (exAgg != null) {
        val detail = exerciseStore.getExerciseWithVersions(exAgg.exercise.exerciseId)
        val ex = detail?.exercise
        val snap = exAgg.exercise.stationSnapshot
        val sampleAnchor = exAgg.sets.firstOrNull { !it.isCompleted }?.plannedAnchor
          ?: exAgg.sets.lastOrNull()?.actualAnchor
          ?: exAgg.sets.lastOrNull()?.plannedAnchor
        return StationPresetStateHelpers.StationExerciseContext(
          exerciseId = ex?.uuid ?: exAgg.exercise.exerciseId,
          exerciseName = ex?.canonicalName ?: navArgs?.exerciseName,
          equipmentType = ex?.equipmentType ?: navArgs?.equipmentType,
          loadMode = ex?.defaultLoadMode ?: navArgs?.loadMode ?: snap.loadMode,
          implementCount = (ex?.defaultImplementCount ?: navArgs?.implementCount ?: snap.implementCount).coerceIn(1, 2),
          bodyweightFraction = ex?.bodyweightFraction ?: snap.bodyweightFraction,
          initialPresetId = snap.presetId ?: ex?.defaultStationPresetId ?: navArgs?.initialPresetId,
          needsDefaultPrompt = ex?.needsStationDefaultPrompt == true,
          previewRawAnchor = sampleAnchor,
        )
      }
    }
    val exId = navArgs?.exerciseId
    val detail = exId?.let { exerciseStore.getExerciseWithVersions(it) }
    val ex = detail?.exercise
    return StationPresetStateHelpers.StationExerciseContext(
      exerciseId = ex?.uuid ?: exId,
      exerciseName = navArgs?.exerciseName ?: ex?.canonicalName,
      equipmentType = navArgs?.equipmentType ?: ex?.equipmentType,
      loadMode = navArgs?.loadMode ?: ex?.defaultLoadMode ?: LoadMode.COMBINED_BILATERAL,
      implementCount = (navArgs?.implementCount ?: ex?.defaultImplementCount ?: 1).coerceIn(1, 2),
      bodyweightFraction = ex?.bodyweightFraction ?: 0.0,
      initialPresetId = navArgs?.initialPresetId ?: ex?.defaultStationPresetId,
      needsDefaultPrompt = ex?.needsStationDefaultPrompt == true,
      previewRawAnchor = null,
    )
  }

  fun requestUsageConfirm(presetId: String, requestedDelete: Boolean) {
    val preset = latestPresets().firstOrNull { it.id == presetId } ?: return
    scope.launch(dispatchers.io) {
      val usage = manageStationPresetUseCase.inspectUsage(presetId)
      val isDeleteAction = requestedDelete && usage.loggedSetCount == 0
      updateContent {
        it.copy(
          pendingUsageConfirm = StationUsageConfirmDialogUi(
            presetId = presetId,
            presetName = preset.name,
            isDeleteAction = isDeleteAction,
            loggedSetCount = usage.loggedSetCount,
            affectedExerciseNames = usage.defaultExerciseNames,
            affectedTemplateNames = usage.templateOverrideRefs.map { ref -> ref.templateName },
          ),
        )
      }
    }
  }

  fun confirmUsageAction() {
    val pending = currentContent()?.pendingUsageConfirm ?: return
    updateContent { it.copy(pendingUsageConfirm = null, isSaving = true, submitError = null) }
    scope.launch(dispatchers.io) {
      val res = if (pending.isDeleteAction) {
        manageStationPresetUseCase.deletePresetIfUnused(pending.presetId)
      } else {
        manageStationPresetUseCase.hidePreset(pending.presetId)
      }
      when (res) {
        is AppResult.Ok -> {
          val updatedPresets = exerciseStore.getAllStationPresets()
          updateContent { cur ->
            val next = cur.copy(
              isSaving = false,
              selectedPresetId = if (cur.selectedPresetId == pending.presetId) null else cur.selectedPresetId,
            )
            StationPresetStateHelpers.refreshGroups(next, updatedPresets, latestUnitSystem())
          }
          val msg = if (pending.isDeleteAction) {
            "Deleted station \"${pending.presetName}\""
          } else {
            "Hidden station \"${pending.presetName}\""
          }
          emitEffect(StationPresetUiEffect.ShowMessage(msg))
        }

        is AppResult.Err -> updateContent {
          it.copy(isSaving = false, submitError = StationPresetUiMapper.formatAppError(res.error))
        }
      }
    }
  }

  fun unhidePreset(presetId: String) {
    scope.launch(dispatchers.io) {
      when (val res = manageStationPresetUseCase.unhidePreset(presetId)) {
        is AppResult.Ok -> emitEffect(StationPresetUiEffect.ShowMessage("Station unhidden"))
        is AppResult.Err -> updateContent {
          it.copy(submitError = StationPresetUiMapper.formatAppError(res.error))
        }
      }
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
    val nameErr = if (name.isEmpty()) "Enter a station name" else null
    val typesErr = if (current.editorSupportedTypes.isEmpty()) "Select at least one equipment type" else null
    if (!validation.isValid || nameErr != null || typesErr != null) {
      updateContent {
        it.copy(
          pulleyRatioError = validation.pulleyRatioError,
          baseWeightError = validation.baseWeightError,
          incrementStepError = validation.incrementStepError,
          presetNameError = nameErr,
          supportedTypesError = typesErr,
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
    val isEditing = current.editingPresetId != null
    val candidate = StationPreset(
      id = current.editingPresetId ?: "preset_${UUID.randomUUID().toString().take(8)}",
      name = name,
      pulleyRatio = validation.pulleyRatio!!,
      baseWeightSi = SiConversions.inputToSi(validation.baseWeight!!, current.inputUnit),
      stepsByUnit = stepsByUnit,
      equipmentCategory = current.editorCategory,
      supportedEquipmentTypes = current.editorSupportedTypes,
      isHidden = false,
    )
    updateContent {
      it.copy(isSaving = true, presetNameError = null, supportedTypesError = null, submitError = null)
    }
    scope.launch(dispatchers.io) {
      when (val res = manageStationPresetUseCase.saveOrDeduplicatePreset(candidate, isEditingExisting = isEditing)) {
        is AppResult.Ok -> {
          val saved = res.value
          val refreshedPresets = exerciseStore.getAllStationPresets()
          updateContent { cur ->
            val next = cur.copy(
              isSaving = false,
              activeView = cur.editorReturnView,
              editingPresetId = null,
              selectedPresetId = saved.preset.id,
            )
            StationPresetStateHelpers.refreshGroups(next, refreshedPresets, latestUnitSystem())
          }
          val msg = when (saved.outcome) {
            SaveStationPresetOutcome.CREATED -> "Saved station \"${saved.preset.name}\""
            SaveStationPresetOutcome.UPDATED -> "Updated station \"${saved.preset.name}\""
            SaveStationPresetOutcome.RESTORED_HIDDEN -> "Restored hidden station \"${saved.preset.name}\""
            SaveStationPresetOutcome.MATCHED_EXISTING -> "Matched existing station \"${saved.preset.name}\""
          }
          emitEffect(StationPresetUiEffect.ShowMessage(msg))
        }

        is AppResult.Err -> updateContent {
          it.copy(isSaving = false, submitError = StationPresetUiMapper.formatAppError(res.error))
        }
      }
    }
  }

  fun submitApplyOrDone() {
    val current = currentContent() ?: return
    when (current.activeView) {
      StationSheetView.MANAGE -> {
        emitEffect(StationPresetUiEffect.Dismissed)
        return
      }
      StationSheetView.EDITOR -> {
        savePreset()
        return
      }
      StationSheetView.PICKER -> Unit
    }

    val preset = latestPresets().firstOrNull { it.id == current.selectedPresetId && !it.isHidden }
    if (preset == null) {
      updateContent { it.copy(submitError = "Select a station preset.") }
      return
    }
    val activeUnit = StationPresetUiMapper.preferredInputUnit(preset, latestUnitSystem())
    val steps = preset.stepsFor(activeUnit)
    val baseWeight = SiConversions.siToInput(preset.baseWeightSi, activeUnit)
    val snapshot = StationPresetUiMapper.buildSnapshot(
      presetId = preset.id,
      presetName = preset.name,
      pulleyRatio = preset.pulleyRatio,
      implementCount = current.exerciseImplementCount,
      loadMode = current.exerciseLoadMode,
      bodyweightFraction = current.exerciseBodyweightFraction,
      baseWeight = baseWeight,
      incrementStep = steps.fine,
      largeIncrementStep = steps.large,
      inputUnit = activeUnit,
    )
    val snapshotJson = Json.encodeToString(StationSnapshot.serializer(), snapshot)

    if (current.mode == StationSheetMode.DEFAULT_PICK) {
      emitEffect(
        StationPresetUiEffect.CompletedWithSnapshot(
          resultKey = NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT,
          snapshotJson = snapshotJson,
          presetId = preset.id,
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
          if (current.exerciseNeedsDefaultPrompt && current.exerciseId != null) {
            manageStationPresetUseCase.assignExerciseDefaultStation(current.exerciseId, preset.id)
          }
          updateContent { it.copy(isSaving = false) }
          emitEffect(
            StationPresetUiEffect.CompletedWithSnapshot(
              resultKey = NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT,
              snapshotJson = snapshotJson,
              presetId = preset.id,
            ),
          )
        }

        is AppResult.Err -> updateContent {
          it.copy(isSaving = false, submitError = StationPresetUiMapper.formatAppError(res.error))
        }
      }
    }
  }
}
