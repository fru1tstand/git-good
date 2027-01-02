package me.fru1t.gitgood.feature.workout.canvas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.CanvasOrderEntry
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.workout.entry.MetricTargetField

/** ViewModel coordinating View 5 (Canvas), View 6 (Footer/Drawer/Back Dialog), and View 7 (Entry/Attributes). */
@HiltViewModel
class ActiveWorkoutViewModel @Inject constructor(
  private val observeActiveDraftUseCase: ObserveActiveDraftUseCase,
  completeSetUseCase: CompleteSetUseCase,
  private val mutateDraftUseCase: MutateDraftUseCase,
  finishWorkoutUseCase: FinishWorkoutUseCase,
  private val timerServiceController: TimerServiceController,
  private val preferencesStore: PreferencesStore,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val flagsFlow = MutableStateFlow(CanvasInteractionFlags())
  private val _uiState = MutableStateFlow(ActiveWorkoutUiState(loadState = UiLoadState.Loading))
  val uiState: StateFlow<ActiveWorkoutUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<ActiveWorkoutUiEffect>(extraBufferCapacity = 16)
  val effects: SharedFlow<ActiveWorkoutUiEffect> = _effects.asSharedFlow()

  private var latestDraft: ActiveDraftState? = null
  private var observeJob: Job? = null
  private var pendingScrimSectionId: String? = null
  private var pendingMuscleSlotId: String? = null
  private var hasRequestedNotificationPermission: Boolean = false

  private val commands = ActiveWorkoutCommandHandler(
    scope = viewModelScope,
    completeSetUseCase = completeSetUseCase,
    mutateDraftUseCase = mutateDraftUseCase,
    finishWorkoutUseCase = finishWorkoutUseCase,
    timerServiceController = timerServiceController,
    dispatchers = dispatchers,
    flagsFlow = flagsFlow,
    effects = _effects,
    latestDraft = { latestDraft },
    onNotificationPermissionNeeded = ::requestNotificationPermissionOnce,
    onPendingScrimSection = { sectionId -> pendingScrimSectionId = sectionId },
  )

  init {
    startObserving()
  }

  private fun startObserving() {
    observeJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading) }
    observeJob = viewModelScope.launch(dispatchers.main) {
      combine(
        observeActiveDraftUseCase.observe().onEach { draft ->
          flagsFlow.update { ActiveWorkoutOptimisticHelper.pruneConfirmedOptimisticFlags(draft, it) }
        },
        timerServiceController.timerState,
        preferencesStore.observePreferences(),
        flagsFlow,
      ) { draft, timer, prefs, flags ->
        latestDraft = draft
        if (draft?.state == DraftState.ACTIVE) requestNotificationPermissionOnce()
        val scrimSection = pendingScrimSectionId
        if (draft != null && scrimSection != null) {
          draft.sections.firstOrNull { it.sectionId == scrimSection }
            ?.exercises?.firstOrNull()?.draftExerciseId
            ?.let { exId ->
              pendingScrimSectionId = null
              _effects.tryEmit(ActiveWorkoutUiEffect.OpenExerciseScrim(exId))
            }
        }
        ActiveWorkoutUiMapper.map(draft, timer, prefs.unitSystem, flags)
      }.catch { err ->
        _uiState.update {
          it.copy(
            loadState = UiLoadState.Error(
              message = err.message ?: "Unable to load active workout.",
              retryLabel = "Retry",
            ),
          )
        }
      }.collect { mapped -> _uiState.value = mapped }
    }
  }

  fun onEvent(event: ActiveWorkoutUiEvent) {
    when (event) {
      ActiveWorkoutUiEvent.RetryObserve -> startObserving()
      ActiveWorkoutUiEvent.SystemBackPressed -> handleSystemBack()
      is ActiveWorkoutUiEvent.NotificationPermissionResult -> Unit

      is ActiveWorkoutUiEvent.CompleteSetAsPlanned -> commands.completeAsPlanned(event.setId)
      is ActiveWorkoutUiEvent.UncompleteSet -> commands.uncompleteSet(event.setId)
      is ActiveWorkoutUiEvent.OpenCustomAchievedEntry -> openMetricEditor(event.setId, customCompletion = true, focusAnchor = false)
      is ActiveWorkoutUiEvent.OpenInlineMetricEditor -> openMetricEditor(event.setId, customCompletion = false, focusAnchor = event.focusAnchor)
      is ActiveWorkoutUiEvent.OpenAttributesPopover -> flagsFlow.update { it.copy(overlayTarget = OverlayTarget.AttributesPopover(event.setId)) }
      is ActiveWorkoutUiEvent.ToggleUnilateralSplit -> toggleUnilateralSplit(event.setId)
      is ActiveWorkoutUiEvent.DeleteSet -> commands.deleteSet(event.setId)
      ActiveWorkoutUiEvent.UndoDeleteSet -> commands.undoDeleteSet()
      ActiveWorkoutUiEvent.DismissUndoDelete -> commands.clearPendingUndo()
      is ActiveWorkoutUiEvent.SwapSetClicked -> _effects.tryEmit(ActiveWorkoutUiEffect.NavigateTo(NavRoute.SmartSwap(event.setId)))
      is ActiveWorkoutUiEvent.ApplyLiveAdjustmentChip -> commands.runMutation { mutateDraftUseCase.applyLiveAdjustmentChip(event.setId) }
      is ActiveWorkoutUiEvent.DismissLiveAdjustmentChip -> commands.runMutation { mutateDraftUseCase.dismissLiveAdjustmentChip(event.setId) }
      ActiveWorkoutUiEvent.ApplyTargetPropagation -> commands.applyTargetPropagation()
      ActiveWorkoutUiEvent.DismissTargetPropagation -> commands.dismissTargetPropagation()

      is ActiveWorkoutUiEvent.ExerciseHeaderClicked -> _effects.tryEmit(ActiveWorkoutUiEffect.OpenExerciseScrim(event.draftExerciseId))
      is ActiveWorkoutUiEvent.OpenStationPickerClicked -> {
        val ex = latestDraft?.sections
          ?.asSequence()
          ?.flatMap { it.exercises.asSequence() }
          ?.firstOrNull { it.draftExerciseId == event.draftExerciseId }
        _effects.tryEmit(
          ActiveWorkoutUiEffect.NavigateTo(
            NavRoute.StationPresetSheet(
              mode = StationSheetMode.DRAFT_APPLY,
              draftExerciseId = event.draftExerciseId,
              exerciseId = ex?.exerciseId,
              initialPresetId = ex?.stationSnapshot?.presetId,
              exerciseName = ex?.canonicalName,
              loadMode = ex?.defaultLoadMode,
              implementCount = ex?.stationSnapshot?.implementCount,
            ),
          ),
        )
      }
      is ActiveWorkoutUiEvent.SetExerciseRir -> commands.runMutation { mutateDraftUseCase.setExerciseRir(event.draftExerciseId, event.rir) }
      is ActiveWorkoutUiEvent.MoveSection -> moveCanvasEntry(CanvasOrderEntry.Section(event.sectionId), event.delta)
      is ActiveWorkoutUiEvent.MoveCanvasSlot -> moveCanvasEntry(CanvasOrderEntry.MuscleSlot(event.slotId), event.delta)
      is ActiveWorkoutUiEvent.MoveSetRow -> moveSetRow(event.sectionId, event.setId, event.delta)
      is ActiveWorkoutUiEvent.ReorderSections ->
        commands.runMutation { mutateDraftUseCase.reorderSections(event.orderedSectionIds) }
      is ActiveWorkoutUiEvent.CanvasItemsReordered -> commands.reorderCanvasItems(event.orderedEntries)
      is ActiveWorkoutUiEvent.ReorderRowsInSection ->
        commands.runMutation { mutateDraftUseCase.reorderRowsInSection(event.sectionId, event.orderedSetIds) }

      is ActiveWorkoutUiEvent.EffortSliderCommitted ->
        commands.runMutation { mutateDraftUseCase.setEffortSlider(event.value0to10) }
      is ActiveWorkoutUiEvent.LockAndApplyEffortGoal -> {
        flagsFlow.update { it.copy(effortCascadeToken = it.effortCascadeToken + 1) }
        commands.runMutation { mutateDraftUseCase.lockAndApplyEffortGoal(event.value0to10) }
      }
      ActiveWorkoutUiEvent.DismissEffortCard -> {
        flagsFlow.update { it.copy(effortCascadeToken = it.effortCascadeToken + 1) }
        commands.runMutation { mutateDraftUseCase.lockAndApplyEffortGoal(EffortLevelSpec.NEUTRAL) }
      }
      ActiveWorkoutUiEvent.UnlockEffortSlider ->
        commands.runMutation { mutateDraftUseCase.setEffortLocked(false) }
      ActiveWorkoutUiEvent.ToggleSetCountMode -> commands.toggleSetCountMode()
      ActiveWorkoutUiEvent.ResetManualPins -> {
        flagsFlow.update { it.copy(pendingTargetPropagation = null) }
        commands.runMutation { mutateDraftUseCase.resetManualPins() }
      }
      is ActiveWorkoutUiEvent.AddMuscleSlot -> commands.addMuscleSlot(event.muscle)
      is ActiveWorkoutUiEvent.RemoveMuscleSlot -> commands.removeMuscleSlot(event.slotId)
      is ActiveWorkoutUiEvent.AutoFillMuscleSlot -> commands.fillMuscleSlot(event.slotId, null)
      is ActiveWorkoutUiEvent.PickExerciseForMuscleSlot -> {
        pendingMuscleSlotId = event.slotId
        val slotMuscle = latestDraft?.muscleSlots
          ?.firstOrNull { it.slotId == event.slotId }
          ?.majorMuscleId
        _effects.tryEmit(
          ActiveWorkoutUiEffect.NavigateTo(
            NavRoute.ExerciseSelector(
              mode = ExerciseSelectorMode.RETRO_LOGGER,
              initialMuscleFilter = slotMuscle,
              lockMuscleFilter = slotMuscle != null,
            ),
          ),
        )
      }

      ActiveWorkoutUiEvent.AddExerciseClicked -> {
        pendingMuscleSlotId = null
        _effects.tryEmit(ActiveWorkoutUiEffect.NavigateTo(NavRoute.ExerciseSelector(ExerciseSelectorMode.ACTIVE_WORKOUT)))
      }
      is ActiveWorkoutUiEvent.OnExerciseSelected -> {
        val slotId = pendingMuscleSlotId
        if (slotId != null) {
          pendingMuscleSlotId = null
          commands.fillMuscleSlot(slotId, event.exerciseId)
        } else {
          commands.handleExerciseSelected(event.exerciseId)
        }
      }
      ActiveWorkoutUiEvent.LogBodyweightClicked ->
        _effects.tryEmit(ActiveWorkoutUiEffect.NavigateTo(NavRoute.QuickBodyweightModal(callerContext = BodyweightCallerContext.ACTIVE_WORKOUT)))
      ActiveWorkoutUiEvent.FinishWorkoutClicked -> commands.finishWorkout()
      ActiveWorkoutUiEvent.PauseAndGoBackClicked -> commands.pauseAndExit()
      ActiveWorkoutUiEvent.ReturnToHubWhenMissing -> _effects.tryEmit(ActiveWorkoutUiEffect.NavigateTo(NavRoute.TodayHub))
      ActiveWorkoutUiEvent.JumpToCurrentSetClicked -> {
        val nextId = (_uiState.value.loadState as? UiLoadState.Success)?.data?.nextUncompletedSetId
        if (nextId != null) _effects.tryEmit(ActiveWorkoutUiEffect.ScrollToSet(nextId))
      }
      ActiveWorkoutUiEvent.DismissStatusMessage -> flagsFlow.update { it.copy(statusMessage = null) }

      is ActiveWorkoutUiEvent.Footer -> commands.handleFooterEvent(event.event)
      is ActiveWorkoutUiEvent.Entry -> commands.handleEntryEvent(event.event)
    }
  }

  private fun handleSystemBack() {
    val flags = flagsFlow.value
    if (flags.isCommitting) return
    val rawDraft = latestDraft
    if (rawDraft == null) {
      _effects.tryEmit(ActiveWorkoutUiEffect.NavigateTo(NavRoute.TodayHub))
      return
    }
    val effective = ActiveWorkoutOptimisticHelper.applyOptimisticCompletions(rawDraft, flags)
    val completed = effective.completedSetRowsCount
    val uncompleted = (effective.totalSetRowsCount - completed).coerceAtLeast(0)
    val hasRemainingPlannedWork = uncompleted > 0 || effective.muscleSlots.isNotEmpty()
    when {
      completed == 0 && !hasRemainingPlannedWork -> commands.discardWorkout()
      hasRemainingPlannedWork -> commands.pauseAndExit()
      else -> flagsFlow.update { it.copy(isPauseDialogVisible = true, isDrawerOpen = false) }
    }
  }

  private fun openMetricEditor(setId: String, customCompletion: Boolean, focusAnchor: Boolean) {
    val field = if (focusAnchor) MetricTargetField.ANCHOR else MetricTargetField.REACTIVE
    flagsFlow.update {
      it.copy(
        overlayTarget = OverlayTarget.MetricEditor(setId, customCompletion, field),
        pendingTargetPropagation = null,
      )
    }
  }

  private fun toggleUnilateralSplit(setId: String) {
    val split = ActiveWorkoutMutationHelpers.buildUnilateralTogglePatch(latestDraft, setId) ?: return
    commands.runMutation { mutateDraftUseCase.splitUnilateral(setId, split) }
  }

  private fun moveCanvasEntry(targetEntry: CanvasOrderEntry, delta: Int) {
    val draft = latestDraft ?: return
    val ordered = ActiveWorkoutMutationHelpers.reorderCanvasEntriesByMove(
      sections = draft.sections,
      muscleSlots = draft.muscleSlots,
      targetEntry = targetEntry,
      delta = delta,
    ) ?: return
    commands.reorderCanvasItems(ordered)
  }

  private fun moveSetRow(sectionId: String, setId: String, delta: Int) {
    val section = latestDraft?.sections?.firstOrNull { it.sectionId == sectionId } ?: return
    val ordered = ActiveWorkoutMutationHelpers.reorderRowIdsInSection(section, setId, delta) ?: return
    commands.runMutation { mutateDraftUseCase.reorderRowsInSection(sectionId, ordered) }
  }

  private fun requestNotificationPermissionOnce() {
    if (!hasRequestedNotificationPermission) {
      hasRequestedNotificationPermission = true
      _effects.tryEmit(ActiveWorkoutUiEffect.RequestNotificationPermission)
    }
  }
}
