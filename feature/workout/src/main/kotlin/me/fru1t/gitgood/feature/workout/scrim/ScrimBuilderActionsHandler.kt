package me.fru1t.gitgood.feature.workout.scrim

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadInput
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadPreview
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveExerciseScrimUseCase
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.SetAttributes

/**
 * Handles header edits (draft rest override, non-versioning setup notes), quick-add / manual
 * set creation, tap-to-copy history, and 250ms-debounced ghost overload computation.
 */
internal class ScrimBuilderActionsHandler(
  private val observeExerciseScrimUseCase: ObserveExerciseScrimUseCase,
  private val mutateDraftUseCase: MutateDraftUseCase,
  private val exerciseStore: ExerciseStore,
  private val dispatchers: DispatcherProvider,
  private val scope: CoroutineScope,
  private val latestContext: () -> ExerciseScrimContext?,
  private val currentContent: () -> ExerciseScrimContent?,
  private val updateContent: ((ExerciseScrimContent) -> ExerciseScrimContent) -> Unit,
  private val emitEffect: (ExerciseScrimUiEffect) -> Unit,
  private val onGhostPreviewUpdated: (GhostOverloadPreview?) -> Unit,
) {
  private var ghostJob: Job? = null

  fun cancelGhost() {
    ghostJob?.cancel()
  }

  fun confirmDraftRestOverride(restSeconds: Int) {
    val id = currentContent()?.draftExerciseId ?: return
    updateContent { it.copy(showRestPicker = false) }
    scope.launch(dispatchers.io) {
      when (val res = mutateDraftUseCase.setDraftRestOverride(id, restSeconds)) {
        is AppResult.Ok -> emitEffect(ExerciseScrimUiEffect.ShowToast("Draft rest timer set to ${restSeconds}s"))
        is AppResult.Err -> updateContent { it.copy(bannerMessage = ExerciseScrimUiMapper.formatAppError(res.error)) }
      }
    }
  }

  fun saveSetupNotes() {
    val content = currentContent() ?: return
    val newNotes = content.setupNotesInput.trim().ifEmpty { null }
    if (newNotes == latestContext()?.setupNotes) return
    updateContent { it.copy(isSavingNotes = true) }
    scope.launch(dispatchers.io) {
      val detail = exerciseStore.getExerciseWithVersions(content.exerciseId)
      if (detail == null) {
        updateContent { it.copy(isSavingNotes = false, bannerMessage = "Exercise not found.") }
        return@launch
      }
      exerciseStore.upsertExerciseAndVersion(detail.exercise.copy(setupNotes = newNotes), detail.activeVersion)
      updateContent { it.copy(isSavingNotes = false, setupNotesStatus = "Saved") }
    }
  }

  fun addQuickSets(pillType: QuickAddPillType) {
    val id = currentContent()?.draftExerciseId ?: return
    runMutation { mutateDraftUseCase.addPlannedSets(id, AddSetsRequest.QuickAdd(pillType)) }
  }

  fun onManualInputChanged(anchor: String? = null, reactive: String? = null) {
    val content = currentContent() ?: return
    val nextAnchor = anchor ?: content.manualAnchorInput
    val nextReactive = reactive ?: content.manualReactiveInput
    val validation = ExerciseScrimUiMapper.validateManualInput(nextAnchor, nextReactive, content.isBodyweightRelative)
    updateContent {
      it.copy(
        manualAnchorInput = nextAnchor,
        manualReactiveInput = nextReactive,
        manualInputError = validation.error,
        isAddSetEnabled = validation.isAddEnabled,
        ghostPreview = it.ghostPreview.copy(
          isComputing = validation.error == null && (nextAnchor.isNotBlank() || nextReactive.isNotBlank()),
        ),
      )
    }
    scheduleDebouncedGhostPreview(nextAnchor, nextReactive)
  }

  fun addManualSet() {
    val content = currentContent() ?: return
    val validation = ExerciseScrimUiMapper.validateManualInput(
      content.manualAnchorInput,
      content.manualReactiveInput,
      content.isBodyweightRelative,
    )
    if (!validation.isAddEnabled) return
    val warmup = content.manualWarmupChecked
    updateContent { it.copy(manualAnchorInput = "", manualReactiveInput = "") }
    onGhostPreviewUpdated(null)
    runMutation {
      mutateDraftUseCase.addPlannedSets(
        content.draftExerciseId,
        AddSetsRequest.Manual(
          anchor = validation.anchor,
          reactive = validation.reactive,
          count = 1,
          attributes = SetAttributes(warmup = warmup),
        ),
      )
    }
  }

  fun copyHistory(commitId: String, indexInDay: Int?) {
    val ctx = latestContext() ?: return
    val day = ctx.multiDayHistory.firstOrNull { it.commitId == commitId } ?: return
    val items = if (indexInDay == null) day.sets else listOfNotNull(day.sets.getOrNull(indexInDay))
    if (items.isEmpty()) return
    val commitSets = items.mapIndexed { idx, item ->
      ExerciseScrimUiMapper.buildCommitSetForCopy(item, idx, ctx.activeVersion.id, ctx.selectedPinnedTupleKey)
    }
    runMutation { mutateDraftUseCase.addPlannedSets(ctx.draftExerciseId, AddSetsRequest.CopyFromHistory(commitSets)) }
  }

  fun runMutation(block: suspend () -> AppResult<*>) {
    scope.launch(dispatchers.io) {
      when (val res = block()) {
        is AppResult.Ok -> Unit
        is AppResult.Err -> updateContent { it.copy(bannerMessage = ExerciseScrimUiMapper.formatAppError(res.error)) }
      }
    }
  }

  private fun scheduleDebouncedGhostPreview(anchorText: String, reactiveText: String) {
    ghostJob?.cancel()
    val ctx = latestContext() ?: return
    val validation = ExerciseScrimUiMapper.validateManualInput(anchorText, reactiveText, ctx.isBodyweightRelative)
    if (validation.error != null || (validation.anchor == null && validation.reactive == null)) {
      onGhostPreviewUpdated(null)
      updateContent {
        it.copy(
          ghostPreview = ExerciseScrimUiMapper.mapGhostPreview(
            null,
            ctx.stationSnapshot.inputUnit,
            ctx.activeVersion.measurementProfile.reactiveDimension,
            ctx.intraSessionFatigue,
            ctx.calibrationCard.predictionTier,
          ),
        )
      }
      return
    }
    ghostJob = scope.launch(dispatchers.default) {
      delay(ExerciseScrimViewModel.GHOST_DEBOUNCE_MS)
      val preview = observeExerciseScrimUseCase.computeGhostPreview(
        draftExerciseId = ctx.draftExerciseId,
        input = GhostOverloadInput(
          exerciseId = ctx.exerciseId,
          pinnedTupleKey = ctx.selectedPinnedTupleKey,
          candidateAnchor = validation.anchor,
          candidateReactive = validation.reactive,
          stationSnapshot = ctx.stationSnapshot,
        ),
      )
      onGhostPreviewUpdated(preview)
      updateContent {
        it.copy(
          ghostPreview = ExerciseScrimUiMapper.mapGhostPreview(
            preview,
            ctx.stationSnapshot.inputUnit,
            ctx.activeVersion.measurementProfile.reactiveDimension,
            ctx.intraSessionFatigue,
            ctx.calibrationCard.predictionTier,
          ),
        )
      }
    }
  }
}
