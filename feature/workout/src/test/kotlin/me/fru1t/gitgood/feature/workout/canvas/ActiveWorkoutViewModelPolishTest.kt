package me.fru1t.gitgood.feature.workout.canvas

import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.SetCompletionReceipt
import me.fru1t.gitgood.core.contracts.workout.SetMetricEffortPreview
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeCompleteSetUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeFinishWorkoutUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeMutateDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveActiveDraftUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent
import me.fru1t.gitgood.feature.workout.footer.FooterUiEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutViewModelPolishTest {

  private fun draftWithTwoWorkingAndOneWarmup(): ActiveDraftState {
    val station = StationSnapshot()
    val sets = listOf(
      ActiveDraftSetItem("set_1", "dex_1", "ex_1", "Bench", "v1", 0, false, plannedAnchor = 100.0, plannedReactive = 8, stationSnapshot = station),
      ActiveDraftSetItem("set_2", "dex_1", "ex_1", "Bench", "v1", 1, false, plannedAnchor = 100.0, plannedReactive = 8, stationSnapshot = station),
      ActiveDraftSetItem("set_w", "dex_1", "ex_1", "Bench", "v1", 2, false, plannedAnchor = 60.0, plannedReactive = 10, stationSnapshot = station, attributes = SetAttributes(warmup = true)),
    )
    val ex = ActiveDraftExerciseItem(
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseVersionId = "v1",
      canonicalName = "Bench",
      restSecondsEffective = 120,
      stationSnapshot = station,
      measurementProfile = MeasurementProfile.P01,
      sets = sets,
    )
    return ActiveDraftState(
      draftId = "draft_polish",
      state = DraftState.DRAFT,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 2, 12),
      effortSlider = 5,
      isEffortLocked = true,
      completedSetRowsCount = 0,
      totalSetRowsCount = 3,
      totalCompletedExercises = 0,
      totalCompletedReps = 0,
      sections = listOf(
        ActiveDraftSectionItem("sec_1", 0, false, listOf(ex), emptyList(), sets),
      ),
    )
  }

  private fun twoSetDraft(firstCompleted: Boolean = false): ActiveDraftState {
    val station = StationSnapshot()
    val sets = listOf(
      ActiveDraftSetItem(
        "set_1", "dex_1", "ex_1", "Bench", "v1", 0, firstCompleted,
        completedAtUtc = if (firstCompleted) 1_000L else null,
        plannedAnchor = 100.0, plannedReactive = 8,
        actualAnchor = if (firstCompleted) 100.0 else null,
        actualReactive = if (firstCompleted) 8 else null,
        stationSnapshot = station,
      ),
      ActiveDraftSetItem("set_2", "dex_1", "ex_1", "Bench", "v1", 1, false, plannedAnchor = 100.0, plannedReactive = 8, stationSnapshot = station),
    )
    val ex = ActiveDraftExerciseItem(
      draftExerciseId = "dex_1", exerciseId = "ex_1", exerciseVersionId = "v1", canonicalName = "Bench",
      restSecondsEffective = 120, stationSnapshot = station,
      measurementProfile = MeasurementProfile.P01,
      sets = sets,
    )
    val completed = sets.filter { it.isCompleted }
    val planned = sets.filterNot { it.isCompleted }
    return ActiveDraftState(
      draftId = "draft_opt",
      state = if (firstCompleted) DraftState.ACTIVE else DraftState.DRAFT,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 2, 12),
      effortSlider = 5,
      isEffortLocked = true,
      completedSetRowsCount = completed.size,
      totalSetRowsCount = 2,
      totalCompletedExercises = 0,
      totalCompletedReps = completed.size * 8,
      sections = listOf(ActiveDraftSectionItem("sec_1", 0, false, listOf(ex), completed, planned)),
    )
  }

  private fun successOf(vm: ActiveWorkoutViewModel): ActiveWorkoutSuccessContent =
    (vm.uiState.value.loadState as UiLoadState.Success).data

  @Test
  fun completeAsPlannedOptimisticallyMovesSetImmediatelyAndRollsBackOnError() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveActiveDraftUseCase(twoSetDraft(firstCompleted = false))
    var gate = CompletableDeferred<AppResult<SetCompletionReceipt>>()
    val controlledComplete = object : CompleteSetUseCase {
      override suspend fun completeAsPlanned(setId: String): AppResult<SetCompletionReceipt> = gate.await()
      override suspend fun completeWithCustom(
        setId: String, actualAnchor: Double?, actualReactive: Int?, actualReactiveLeft: Int?, actualReactiveRight: Int?,
      ): AppResult<SetCompletionReceipt> = AppResult.Ok(SetCompletionReceipt(setId))
      override suspend fun uncomplete(setId: String): AppResult<Unit> = AppResult.Ok(Unit)
    }
    val vm = ActiveWorkoutViewModel(
      observeActiveDraftUseCase = observe,
      completeSetUseCase = controlledComplete,
      mutateDraftUseCase = FakeMutateDraftUseCase(),
      finishWorkoutUseCase = FakeFinishWorkoutUseCase(),
      timerServiceController = FakeTimerServiceController(),
      preferencesStore = FakePreferencesStore(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()
    assertEquals(0, successOf(vm).unifiedCompletedSets.size)

    // Optimistic transition happens synchronously before deferred IO finishes
    vm.onEvent(ActiveWorkoutUiEvent.CompleteSetAsPlanned("set_1"))
    runCurrent()
    assertEquals(listOf("set_1"), successOf(vm).unifiedCompletedSets.map { it.set.setId })
    assertEquals("set_2", successOf(vm).nextUncompletedSetId)
    assertTrue(successOf(vm).sections.first().exercises.first().sets.first { it.setId == "set_1" }.isCompleted)

    // Room confirms -> stays completed
    observe.stateFlow.value = twoSetDraft(firstCompleted = true)
    gate.complete(AppResult.Ok(SetCompletionReceipt("set_1")))
    advanceUntilIdle()
    assertEquals(listOf("set_1"), successOf(vm).unifiedCompletedSets.map { it.set.setId })

    // Error on set_2 rolls back cleanly and surfaces error banner
    gate = CompletableDeferred()
    vm.onEvent(ActiveWorkoutUiEvent.CompleteSetAsPlanned("set_2"))
    runCurrent()
    assertEquals(listOf("set_1", "set_2"), successOf(vm).unifiedCompletedSets.map { it.set.setId })
    assertTrue(successOf(vm).showDoneButton)

    gate.complete(AppResult.Err(AppError.ValidationError("set", "Save failed")))
    advanceUntilIdle()
    assertEquals(listOf("set_1"), successOf(vm).unifiedCompletedSets.map { it.set.setId })
    assertFalse(successOf(vm).showDoneButton)
    assertEquals("Save failed", vm.uiState.value.statusMessage)
  }

  @Test
  fun savePlannedTargetOpensPropagationPromptAndApplyCallsUseCase() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val mutate = FakeMutateDraftUseCase()
    val vm = ActiveWorkoutViewModel(
      observeActiveDraftUseCase = FakeObserveActiveDraftUseCase(draftWithTwoWorkingAndOneWarmup()),
      completeSetUseCase = FakeCompleteSetUseCase(),
      mutateDraftUseCase = mutate,
      finishWorkoutUseCase = FakeFinishWorkoutUseCase(),
      timerServiceController = FakeTimerServiceController(),
      preferencesStore = FakePreferencesStore(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(
      ActiveWorkoutUiEvent.Entry(
        SetEntryUiEvent.SavePlannedTarget(
          setId = "set_1", anchorValue = 115.0, reactiveValue = 8,
          leftReactive = null, rightReactive = null, pinAnchor = true, pinReactive = false,
        ),
      ),
    )
    advanceUntilIdle()

    val prompt = successOf(vm).targetPropagationPrompt
    assertEquals(TargetPropagationPromptUi("set_1", 1, "Apply 115 lb to 1 remaining set?"), prompt)

    vm.onEvent(ActiveWorkoutUiEvent.ApplyTargetPropagation)
    advanceUntilIdle()
    assertNull(successOf(vm).targetPropagationPrompt)
    assertTrue(
      mutate.recordedCalls.any {
        it == "propagatePlannedTargetToRemainingSets(set_1, anchor=115.0, reactive=8, left=null, right=null, pinAnchor=true, pinReactive=false)"
      },
    )

    // Dismiss & ResetManualPins both clear the prompt without propagating
    vm.onEvent(
      ActiveWorkoutUiEvent.Entry(
        SetEntryUiEvent.SavePlannedTarget(
          setId = "set_1", anchorValue = 120.0, reactiveValue = 8,
          leftReactive = null, rightReactive = null, pinAnchor = true, pinReactive = false,
        ),
      ),
    )
    advanceUntilIdle()
    assertTrue(successOf(vm).targetPropagationPrompt != null)

    vm.onEvent(ActiveWorkoutUiEvent.DismissTargetPropagation)
    advanceUntilIdle()
    assertNull(successOf(vm).targetPropagationPrompt)

    vm.onEvent(
      ActiveWorkoutUiEvent.Entry(
        SetEntryUiEvent.SavePlannedTarget(
          setId = "set_1", anchorValue = 125.0, reactiveValue = 8,
          leftReactive = null, rightReactive = null, pinAnchor = true, pinReactive = false,
        ),
      ),
    )
    advanceUntilIdle()
    vm.onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.ResetManualPins))
    advanceUntilIdle()
    assertNull(successOf(vm).targetPropagationPrompt)
    assertEquals(1, mutate.recordedCalls.count { it.startsWith("propagatePlannedTargetToRemainingSets(") })
  }

  @Test
  fun savePlannedTargetOnLastSetOrHoldToLogDoesNotOpenPropagationPrompt() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val vm = ActiveWorkoutViewModel(
      observeActiveDraftUseCase = FakeObserveActiveDraftUseCase(twoSetDraft(firstCompleted = false)),
      completeSetUseCase = FakeCompleteSetUseCase(),
      mutateDraftUseCase = FakeMutateDraftUseCase(),
      finishWorkoutUseCase = FakeFinishWorkoutUseCase(),
      timerServiceController = FakeTimerServiceController(),
      preferencesStore = FakePreferencesStore(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    // Editing final set (0 remaining) -> no prompt
    vm.onEvent(
      ActiveWorkoutUiEvent.Entry(
        SetEntryUiEvent.SavePlannedTarget(
          setId = "set_2", anchorValue = 115.0, reactiveValue = 8,
          leftReactive = null, rightReactive = null, pinAnchor = true, pinReactive = true,
        ),
      ),
    )
    advanceUntilIdle()
    assertNull(successOf(vm).targetPropagationPrompt)

    // Null pinned value guard -> no prompt
    vm.onEvent(
      ActiveWorkoutUiEvent.Entry(
        SetEntryUiEvent.SavePlannedTarget(
          setId = "set_1", anchorValue = null, reactiveValue = 8,
          leftReactive = null, rightReactive = null, pinAnchor = true, pinReactive = false,
        ),
      ),
    )
    advanceUntilIdle()
    assertNull(successOf(vm).targetPropagationPrompt)

    // Custom completion via Hold-to-Log -> no prompt
    vm.onEvent(
      ActiveWorkoutUiEvent.Entry(
        SetEntryUiEvent.SaveMetrics(
          setId = "set_1", isCustomAchievedCompletion = true, anchorValue = 115.0, reactiveValue = 9,
          leftReactive = null, rightReactive = null, pinnedValues = null,
        ),
      ),
    )
    advanceUntilIdle()
    assertNull(successOf(vm).targetPropagationPrompt)
  }

  @Test
  fun uncompleteOptimisticallyMovesSetToTopOfIncompleteImmediately() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveActiveDraftUseCase(twoSetDraft(firstCompleted = true))
    val uncompleteGate = CompletableDeferred<AppResult<Unit>>()
    val controlledComplete = object : CompleteSetUseCase {
      override suspend fun completeAsPlanned(setId: String): AppResult<SetCompletionReceipt> =
        AppResult.Ok(SetCompletionReceipt(setId))
      override suspend fun completeWithCustom(
        setId: String, actualAnchor: Double?, actualReactive: Int?, actualReactiveLeft: Int?, actualReactiveRight: Int?,
      ): AppResult<SetCompletionReceipt> = AppResult.Ok(SetCompletionReceipt(setId))
      override suspend fun uncomplete(setId: String): AppResult<Unit> = uncompleteGate.await()
    }
    val vm = ActiveWorkoutViewModel(
      observeActiveDraftUseCase = observe,
      completeSetUseCase = controlledComplete,
      mutateDraftUseCase = FakeMutateDraftUseCase(),
      finishWorkoutUseCase = FakeFinishWorkoutUseCase(),
      timerServiceController = FakeTimerServiceController(),
      preferencesStore = FakePreferencesStore(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()
    assertEquals("set_2", successOf(vm).nextUncompletedSetId)
    assertEquals(listOf("set_2"), successOf(vm).sections.first().plannedSets.map { it.setId })

    // Uncomplete set_1 while DB round-trip is still pending -> immediately moves to top (index 0 / CURRENT)
    vm.onEvent(ActiveWorkoutUiEvent.UncompleteSet("set_1"))
    runCurrent()
    assertEquals(listOf("set_1", "set_2"), successOf(vm).sections.first().plannedSets.map { it.setId })
    assertEquals("set_1", successOf(vm).nextUncompletedSetId)
    assertTrue(successOf(vm).unifiedCompletedSets.isEmpty())

    uncompleteGate.complete(AppResult.Ok(Unit))
    observe.stateFlow.value = twoSetDraft(firstCompleted = false)
    advanceUntilIdle()
    assertEquals(listOf("set_1", "set_2"), successOf(vm).sections.first().plannedSets.map { it.setId })
    assertEquals("set_1", successOf(vm).nextUncompletedSetId)
  }

  @Test
  fun effortLockDismissAndUnlockDispatchUseCaseMethods() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val mutate = FakeMutateDraftUseCase()
    val vm = ActiveWorkoutViewModel(
      observeActiveDraftUseCase = FakeObserveActiveDraftUseCase(twoSetDraft(firstCompleted = false)),
      completeSetUseCase = FakeCompleteSetUseCase(),
      mutateDraftUseCase = mutate,
      finishWorkoutUseCase = FakeFinishWorkoutUseCase(),
      timerServiceController = FakeTimerServiceController(),
      preferencesStore = FakePreferencesStore(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(ActiveWorkoutUiEvent.LockAndApplyEffortGoal(8))
    vm.onEvent(ActiveWorkoutUiEvent.DismissEffortCard)
    vm.onEvent(ActiveWorkoutUiEvent.UnlockEffortSlider)
    advanceUntilIdle()

    assertTrue(mutate.recordedCalls.contains("lockAndApplyEffortGoal(8)"))
    assertTrue(mutate.recordedCalls.contains("lockAndApplyEffortGoal(${EffortLevelSpec.NEUTRAL})"))
    assertTrue(mutate.recordedCalls.contains("setEffortLocked(false)"))
  }

  @Test
  fun requestEffortPreviewPopulatesOverlayAndSaveTargetForwardsUnpinFlags() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val mutate = FakeMutateDraftUseCase().apply {
      nextMetricPreviewResult = AppResult.Ok(SetMetricEffortPreview(anchor = 100.0, reactive = 7))
    }
    val vm = ActiveWorkoutViewModel(
      observeActiveDraftUseCase = FakeObserveActiveDraftUseCase(twoSetDraft(firstCompleted = false)),
      completeSetUseCase = FakeCompleteSetUseCase(),
      mutateDraftUseCase = mutate,
      finishWorkoutUseCase = FakeFinishWorkoutUseCase(),
      timerServiceController = FakeTimerServiceController(),
      preferencesStore = FakePreferencesStore(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(ActiveWorkoutUiEvent.OpenInlineMetricEditor("set_1", focusAnchor = true))
    vm.onEvent(
      ActiveWorkoutUiEvent.Entry(
        SetEntryUiEvent.RequestEffortPreview(
          requestId = 1, setId = "set_1", anchorValue = 110.0, reactiveValue = null,
          leftReactive = null, rightReactive = null, isAnchorManual = true, isReactiveManual = false,
        ),
      ),
    )
    advanceUntilIdle()

    val editor = vm.uiState.value.entryOverlay as me.fru1t.gitgood.feature.workout.entry.SetEntryOverlayState.MetricEditor
    assertEquals(1, editor.effortPreview?.requestId)
    assertEquals(7, editor.effortPreview?.reactive)

    vm.onEvent(
      ActiveWorkoutUiEvent.Entry(
        SetEntryUiEvent.SavePlannedTarget(
          setId = "set_1", anchorValue = 100.0, reactiveValue = 8, leftReactive = null, rightReactive = null,
          pinAnchor = false, pinReactive = false, unpinAnchor = true, unpinReactive = false,
        ),
      ),
    )
    advanceUntilIdle()
    assertTrue(mutate.recordedCalls.any { it.contains("unpinAnchor=true, unpinReactive=false") })
  }
}
