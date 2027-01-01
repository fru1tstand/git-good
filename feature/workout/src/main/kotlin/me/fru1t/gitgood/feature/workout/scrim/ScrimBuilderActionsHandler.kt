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
 * Handles header edits (draft rest override + inline rest commit, non-versioning setup notes,
 * flush-on-dismiss), quick-add / manual set creation, tap-to-copy history, and 250ms-debounced
 * ghost overload computation.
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
    val clamped = restSeconds.coerceIn(MIN_REST_SEC, MAX_REST_SEC)
    updateContent { it.copy(restInput = clamped.toString(), restInputDirty = false) }
    scope.launch(dispatchers.io) {
      when (val res = mutateDraftUseCase.setDraftRestOverride(id, clamped)) {
        is AppResult.Ok -> emitEffect(ExerciseScrimUiEffect.ShowToast("Draft rest timer set to ${clamped}s"))
        is AppResult.Err -> updateContent { it.copy(bannerMessage = ExerciseScrimUiMapper.formatAppError(res.error)) }
      }
    }
  }

  fun stepRestSeconds(deltaSec: Int) {
    val content = currentContent() ?: return
    val base = content.restInput.trim().toIntOrNull() ?: content.draftRestSeconds
    val next = (base + deltaSec).coerceIn(MIN_REST_SEC, MAX_REST_SEC)
    updateContent { it.copy(restInput = next.toString(), restInputDirty = false) }
    scope.launch(dispatchers.io) {
      val res = mutateDraftUseCase.setDraftRestOverride(content.draftExerciseId, next)
      if (res is AppResult.Err) {
        updateContent { it.copy(bannerMessage = ExerciseScrimUiMapper.formatAppError(res.error)) }
      }
    }
  }

  fun commitRestInput() {
    val content = currentContent() ?: return
    val parsed = content.restInput.trim().toIntOrNull()
    if (parsed == null) {
      updateContent { it.copy(restInput = content.draftRestSeconds.toString(), restInputDirty = false) }
      return
    }
    val clamped = parsed.coerceIn(MIN_REST_SEC, MAX_REST_SEC)
    updateContent { it.copy(restInput = clamped.toString(), restInputDirty = false) }
    if (clamped == (latestContext()?.draftRestSeconds ?: content.draftRestSeconds)) return
    scope.launch(dispatchers.io) {
      val res = mutateDraftUseCase.setDraftRestOverride(content.draftExerciseId, clamped)
      if (res is AppResult.Err) {
        updateContent { it.copy(bannerMessage = ExerciseScrimUiMapper.formatAppError(res.error)) }
      }
    }
  }

  fun saveSetupNotes() {
    val content = currentContent() ?: return
    val newNotes = content.setupNotesInput.trim().ifEmpty { null }
    if (newNotes == latestContext()?.setupNotes) {
      updateContent { it.copy(setupNotesDirty = false) }
      return
    }
    updateContent { it.copy(isSavingNotes = true, setupNotesDirty = false) }
    scope.launch(dispatchers.io) {
      persistSetupNotes(content.draftExerciseId, content.exerciseId, newNotes)
    }
  }

  fun flushPendingHeaderEditsAndEmit(effect: ExerciseScrimUiEffect) {
    val content = currentContent()
    if (content == null) {
      emitEffect(effect)
      return
    }
    val newNotes = content.setupNotesInput.trim().ifEmpty { null }
    val notesNeedSave = content.setupNotesDirty || newNotes != latestContext()?.setupNotes
    val restToSave = content.restInput.trim().toIntOrNull()
      ?.coerceIn(MIN_REST_SEC, MAX_REST_SEC)
      ?.takeIf {
        content.restInputDirty && it != (latestContext()?.draftRestSeconds ?: content.draftRestSeconds)
      }

    if (!notesNeedSave && restToSave == null) {
      emitEffect(effect)
      return
    }

    scope.launch(dispatchers.io) {
      if (notesNeedSave) {
        persistSetupNotes(content.draftExerciseId, content.exerciseId, newNotes)
      }
      if (restToSave != null) {
        updateContent { it.copy(restInput = restToSave.toString(), restInputDirty = false) }
        mutateDraftUseCase.setDraftRestOverride(content.draftExerciseId, restToSave)
      }
      emitEffect(effect)
    }
  }

  private suspend fun persistSetupNotes(draftExerciseId: String, exerciseId: String, newNotes: String?) {
    if (latestContext()?.hasSetupNotesOverride == true) {
      when (val res = mutateDraftUseCase.setExerciseSetupNotesOverride(draftExerciseId, newNotes)) {
        is AppResult.Ok -> updateContent { it.copy(isSavingNotes = false, setupNotesDirty = false, setupNotesStatus = "Saved") }
        is AppResult.Err -> updateContent {
          it.copy(isSavingNotes = false, bannerMessage = ExerciseScrimUiMapper.formatAppError(res.error))
        }
      }
      return
    }
    val detail = exerciseStore.getExerciseWithVersions(exerciseId)
    if (detail == null) {
      updateContent { it.copy(isSavingNotes = false, bannerMessage = "Exercise not found.") }
      return
    }
    exerciseStore.upsertExerciseAndVersion(detail.exercise.copy(setupNotes = newNotes), detail.activeVersion)
    updateContent { it.copy(isSavingNotes = false, setupNotesDirty = false, setupNotesStatus = "Saved") }
  }

  fun addQuickSets(pillType: QuickAddPillType) {
    val content = currentContent() ?: return
    val tupleKey = latestContext()?.selectedPinnedTupleKey ?: content.selectedPinnedTupleKey
    runMutation {
      mutateDraftUseCase.addPlannedSets(
        content.draftExerciseId,
        AddSetsRequest.QuickAdd(pillType = pillType, pinnedTupleKey = tupleKey),
      )
    }
  }

  fun onManualInputChanged(anchor: String? = null, reactive: String? = null) {
    val content = currentContent() ?: return
    val nextAnchor = anchor ?: content.manualAnchorInput
    val nextReactive = reactive ?: content.manualReactiveInput
    val ctx = latestContext() ?: return
    val profile = ctx.activeVersion.measurementProfile
    val validation = ExerciseScrimUiMapper.validateManualInput(
      anchorText = nextAnchor,
      reactiveText = nextReactive,
      isBodyweightRelative = content.isBodyweightRelative,
      profile = profile,
      unitSystem = content.unitSystem,
      preferredSpeedUnit = ctx.preferredSpeedUnit,
    )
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
    val ctx = latestContext() ?: return
    val profile = ctx.activeVersion.measurementProfile
    val validation = ExerciseScrimUiMapper.validateManualInput(
      anchorText = content.manualAnchorInput,
      reactiveText = content.manualReactiveInput,
      isBodyweightRelative = content.isBodyweightRelative,
      profile = profile,
      unitSystem = content.unitSystem,
      preferredSpeedUnit = ctx.preferredSpeedUnit,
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
    val unitSystem = currentContent()?.unitSystem ?: me.fru1t.gitgood.core.model.UnitSystem.IMPERIAL
    val profile = ctx.activeVersion.measurementProfile
    val validation = ExerciseScrimUiMapper.validateManualInput(
      anchorText = anchorText,
      reactiveText = reactiveText,
      isBodyweightRelative = ctx.isBodyweightRelative,
      profile = profile,
      unitSystem = unitSystem,
      preferredSpeedUnit = ctx.preferredSpeedUnit,
    )
    if (validation.error != null || (validation.anchor == null && validation.reactive == null)) {
      onGhostPreviewUpdated(null)
      updateContent {
        it.copy(
          ghostPreview = ExerciseScrimUiMapper.mapGhostPreview(
            preview = null,
            profile = profile,
            inputUnit = ctx.stationSnapshot.inputUnit,
            unitSystem = unitSystem,
            defaultFatigue = ctx.intraSessionFatigue,
            defaultTier = ctx.calibrationCard.predictionTier,
            preferredSpeedUnit = ctx.preferredSpeedUnit,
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
            preview = preview,
            profile = profile,
            inputUnit = ctx.stationSnapshot.inputUnit,
            unitSystem = unitSystem,
            defaultFatigue = ctx.intraSessionFatigue,
            defaultTier = ctx.calibrationCard.predictionTier,
            preferredSpeedUnit = ctx.preferredSpeedUnit,
          ),
        )
      }
    }
  }

  companion object {
    const val MIN_REST_SEC = 15
    const val MAX_REST_SEC = 360
  }
}
