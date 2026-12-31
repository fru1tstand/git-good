package me.fru1t.gitgood.feature.workout.canvas

import app.cash.turbine.test
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftMuscleSlotItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef
import me.fru1t.gitgood.core.contracts.workout.SetCompletionReceipt
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeCompleteSetUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeFinishWorkoutUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeMutateDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveActiveDraftUseCase
import me.fru1t.gitgood.feature.workout.footer.FooterUiEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutBackPressViewModelTest {

  private fun buildDraft(
    completedCount: Int = 0,
    plannedCount: Int = 0,
    includeEmptySection: Boolean = false,
    muscleSlots: List<ActiveDraftMuscleSlotItem> = emptyList(),
  ): ActiveDraftState {
    val station = StationSnapshot()
    val sets = (1..(completedCount + plannedCount)).map { idx ->
      val done = idx <= completedCount
      ActiveDraftSetItem(
        setId = "set_$idx", draftExerciseId = "dex_1", exerciseId = "ex_1",
        exerciseCanonicalName = "Bench Press", exerciseVersionId = "ex_1_v1",
        sequenceIndex = idx - 1, isCompleted = done, plannedAnchor = 100.0, plannedReactive = 8,
        actualAnchor = if (done) 100.0 else null, actualReactive = if (done) 8 else null,
        stationSnapshot = station,
      )
    }
    val ex = ActiveDraftExerciseItem(
      draftExerciseId = "dex_1", exerciseId = "ex_1", exerciseVersionId = "ex_1_v1",
      canonicalName = "Bench Press", restSecondsEffective = 120, stationSnapshot = station,
      measurementProfile = MeasurementProfile.P01, sets = sets,
    )
    val sections = if (sets.isNotEmpty() || includeEmptySection) {
      listOf(
        ActiveDraftSectionItem(
          sectionId = "sec_1", sortOrder = 0, isSupersetGroup = false, exercises = listOf(ex),
          completedSets = sets.filter { it.isCompleted }, plannedSets = sets.filterNot { it.isCompleted },
        ),
      )
    } else emptyList()
    return ActiveDraftState(
      draftId = "draft_back",
      state = if (completedCount > 0) DraftState.ACTIVE else DraftState.DRAFT,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 2, 12),
      effortSlider = 5,
      isEffortLocked = true,
      completedSetRowsCount = completedCount,
      totalSetRowsCount = sets.size,
      totalCompletedExercises = if (sets.isNotEmpty() && completedCount == sets.size) 1 else 0,
      totalCompletedReps = completedCount * 8,
      sections = sections,
      muscleSlots = muscleSlots,
    )
  }

  private fun createVm(
    draft: ActiveDraftState?,
    complete: CompleteSetUseCase = FakeCompleteSetUseCase(),
    mutate: FakeMutateDraftUseCase = FakeMutateDraftUseCase(),
    finish: FinishWorkoutUseCase = FakeFinishWorkoutUseCase(),
    timer: FakeTimerServiceController = FakeTimerServiceController(),
    dispatcher: TestDispatcher,
  ) = ActiveWorkoutViewModel(
    observeActiveDraftUseCase = FakeObserveActiveDraftUseCase(draft),
    completeSetUseCase = complete, mutateDraftUseCase = mutate, finishWorkoutUseCase = finish,
    timerServiceController = timer, preferencesStore = FakePreferencesStore(),
    dispatchers = FakeDispatcherProvider(dispatcher),
  )

  @Test
  fun emptyBlankDraftAndEmptySectionAutoDiscardAndStopTimers() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    for (draftCase in listOf(buildDraft(), buildDraft(includeEmptySection = true))) {
      val mutate = FakeMutateDraftUseCase()
      val timer = FakeTimerServiceController().apply { startWorkoutTimer(5_000L) }
      val vm = createVm(draftCase, mutate = mutate, timer = timer, dispatcher = dispatcher)
      advanceUntilIdle()

      vm.effects.test {
        vm.onEvent(ActiveWorkoutUiEvent.SystemBackPressed)
        advanceUntilIdle()
        assertEquals(ActiveWorkoutUiEffect.NavigateTo(NavRoute.TodayHub), awaitItem())
        assertTrue(mutate.recordedCalls.contains("discardDraft()"))
        assertTrue(timer.recordedCommands.contains("stopAll()"))
        assertFalse(vm.uiState.value.footerState.isPauseDialogVisible)
        cancelAndIgnoreRemainingEvents()
      }
    }
  }

  @Test
  fun unstartedDraftAndMidWorkoutAndUnresolvedSlotsAutoPause() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val slot = ActiveDraftMuscleSlotItem("slot_1", MajorMuscleGroup.CHEST, targetWorkingSets = 3)
    val cases = listOf(
      buildDraft(completedCount = 0, plannedCount = 2),
      buildDraft(completedCount = 1, plannedCount = 1),
      buildDraft(completedCount = 0, plannedCount = 0, muscleSlots = listOf(slot)),
      buildDraft(completedCount = 1, plannedCount = 0, muscleSlots = listOf(slot)),
    )

    for (draftCase in cases) {
      val mutate = FakeMutateDraftUseCase()
      val timer = FakeTimerServiceController()
      val vm = createVm(draftCase, mutate = mutate, timer = timer, dispatcher = dispatcher)
      advanceUntilIdle()

      vm.effects.test {
        vm.onEvent(ActiveWorkoutUiEvent.SystemBackPressed)
        advanceUntilIdle()
        assertEquals(ActiveWorkoutUiEffect.NavigateTo(NavRoute.TodayHub), awaitItem())
        assertTrue(timer.recordedCommands.contains("pauseForHub()"))
        assertFalse(mutate.recordedCalls.contains("discardDraft()"))
        assertFalse(vm.uiState.value.footerState.isPauseDialogVisible)
        cancelAndIgnoreRemainingEvents()
      }
    }
  }

  private fun gatedCompleteUseCase(
    completeGate: CompletableDeferred<AppResult<SetCompletionReceipt>>? = null,
    uncompleteGate: CompletableDeferred<AppResult<Unit>>? = null,
  ) = object : CompleteSetUseCase {
    override suspend fun completeAsPlanned(setId: String) =
      completeGate?.await() ?: AppResult.Ok(SetCompletionReceipt(setId))
    override suspend fun completeWithCustom(
      setId: String, actualAnchor: Double?, actualReactive: Int?, actualReactiveLeft: Int?, actualReactiveRight: Int?,
    ) = AppResult.Ok(SetCompletionReceipt(setId))
    override suspend fun uncomplete(setId: String) = uncompleteGate?.await() ?: AppResult.Ok(Unit)
  }

  @Test
  fun allPlannedDoneShowsThreeButtonDialogAndSupportsPauseCancelAndOptimisticComplete() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val gate = CompletableDeferred<AppResult<SetCompletionReceipt>>()
    val finish = FakeFinishWorkoutUseCase()
    val vm = createVm(
      buildDraft(completedCount = 0, plannedCount = 1),
      complete = gatedCompleteUseCase(completeGate = gate),
      finish = finish,
      dispatcher = dispatcher,
    )
    advanceUntilIdle()

    // Optimistic completion of the final set before DB emits -> back opens Pause or Finish?
    vm.onEvent(ActiveWorkoutUiEvent.CompleteSetAsPlanned("set_1"))
    runCurrent()
    vm.onEvent(ActiveWorkoutUiEvent.SystemBackPressed)
    runCurrent()
    assertTrue(vm.uiState.value.footerState.isPauseDialogVisible)

    // Cancel dismisses dialog with no navigation
    vm.onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.DismissPauseDialog))
    runCurrent()
    assertFalse(vm.uiState.value.footerState.isPauseDialogVisible)

    // Re-open and tap Complete -> finishes even while completion is still optimistic!
    vm.effects.test {
      vm.onEvent(ActiveWorkoutUiEvent.SystemBackPressed)
      runCurrent()
      assertTrue(vm.uiState.value.footerState.isPauseDialogVisible)

      vm.onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.DoneClicked))
      runCurrent()
      assertFalse(vm.uiState.value.footerState.isPauseDialogVisible)
      assertEquals(1, finish.callCount)
      assertEquals(
        ActiveWorkoutUiEffect.NavigateTo(NavRoute.Debrief("commit_1", "commit_1_seg_0", DebriefLaunchMode.LIVE)),
        awaitItem(),
      )
      cancelAndIgnoreRemainingEvents()
    }
    gate.complete(AppResult.Ok(SetCompletionReceipt("set_1")))
    advanceUntilIdle()
  }

  @Test
  fun pauseOptionAndOptimisticUncompleteAndCommittingGuardAndMissingDraftBehaveCorrectly() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val finishGate = CompletableDeferred<AppResult<PendingDebriefRef>>()
    val slowFinish = object : FinishWorkoutUseCase {
      override suspend fun finish() = finishGate.await()
    }
    val timer = FakeTimerServiceController()
    val vm = createVm(
      buildDraft(completedCount = 1, plannedCount = 0),
      finish = slowFinish,
      timer = timer,
      dispatcher = dispatcher,
    )
    advanceUntilIdle()

    // Pause from dialog pauses and navigates to Hub
    vm.effects.test {
      vm.onEvent(ActiveWorkoutUiEvent.SystemBackPressed)
      runCurrent()
      assertTrue(vm.uiState.value.footerState.isPauseDialogVisible)
      vm.onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.PauseAndReturnToHub))
      runCurrent()
      assertFalse(vm.uiState.value.footerState.isPauseDialogVisible)
      assertTrue(timer.recordedCommands.contains("pauseForHub()"))
      assertEquals(ActiveWorkoutUiEffect.NavigateTo(NavRoute.TodayHub), awaitItem())
      cancelAndIgnoreRemainingEvents()
    }

    // While isCommitting == true, SystemBackPressed is a no-op
    vm.onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.DoneClicked))
    runCurrent()
    assertTrue(vm.uiState.value.footerState.isCommitting)
    vm.onEvent(ActiveWorkoutUiEvent.SystemBackPressed)
    runCurrent()
    assertFalse(vm.uiState.value.footerState.isPauseDialogVisible)
    finishGate.complete(
      AppResult.Ok(PendingDebriefRef("c1", "s1", LocalDate.of(2026, 2, 12), OriginType.TEMPLATE)),
    )
    advanceUntilIdle()

    // Optimistic uncomplete of the only completed set -> auto-pauses instead of showing dialog
    val uncompleteGate = CompletableDeferred<AppResult<Unit>>()
    val uncompleteTimer = FakeTimerServiceController()
    val uncompleteVm = createVm(
      buildDraft(completedCount = 1, plannedCount = 0),
      complete = gatedCompleteUseCase(uncompleteGate = uncompleteGate),
      timer = uncompleteTimer,
      dispatcher = dispatcher,
    )
    advanceUntilIdle()
    uncompleteVm.effects.test {
      uncompleteVm.onEvent(ActiveWorkoutUiEvent.UncompleteSet("set_1"))
      runCurrent()
      uncompleteVm.onEvent(ActiveWorkoutUiEvent.SystemBackPressed)
      runCurrent()
      assertFalse(uncompleteVm.uiState.value.footerState.isPauseDialogVisible)
      assertTrue(uncompleteTimer.recordedCommands.contains("pauseForHub()"))
      assertEquals(ActiveWorkoutUiEffect.NavigateTo(NavRoute.TodayHub), awaitItem())
      cancelAndIgnoreRemainingEvents()
    }
    uncompleteGate.complete(AppResult.Ok(Unit))
    advanceUntilIdle()

    // Missing draft navigates to TodayHub
    val missingVm = createVm(null, dispatcher = dispatcher)
    advanceUntilIdle()
    missingVm.effects.test {
      missingVm.onEvent(ActiveWorkoutUiEvent.SystemBackPressed)
      runCurrent()
      assertEquals(ActiveWorkoutUiEffect.NavigateTo(NavRoute.TodayHub), awaitItem())
      cancelAndIgnoreRemainingEvents()
    }
  }
}
