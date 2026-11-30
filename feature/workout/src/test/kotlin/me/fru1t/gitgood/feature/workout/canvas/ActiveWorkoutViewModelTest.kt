package me.fru1t.gitgood.feature.workout.canvas

import app.cash.turbine.test
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.SetCompletionReceipt
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeCompleteSetUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeFinishWorkoutUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeMutateDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveActiveDraftUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.workout.footer.FooterUiEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutViewModelTest {

  private fun sampleDraft(
    completedSetCount: Int = 0,
    plannedSetCount: Int = 2,
    draftState: DraftState = DraftState.DRAFT,
  ): ActiveDraftState {
    val station = StationSnapshot()
    val sets = (1..(completedSetCount + plannedSetCount)).map { idx ->
      val done = idx <= completedSetCount
      ActiveDraftSetItem(
        setId = "set_$idx",
        draftExerciseId = "dex_1",
        exerciseId = "ex_1",
        exerciseCanonicalName = "Bench Press",
        exerciseVersionId = "ex_1_v1",
        sequenceIndex = idx - 1,
        isCompleted = done,
        plannedAnchor = 100.0,
        plannedReactive = 8,
        actualAnchor = if (done) 100.0 else null,
        actualReactive = if (done) 8 else null,
        stationSnapshot = station,
        effectiveLoadPreviewSi = 45.36,
        predictionTier = 2,
      )
    }
    val ex = ActiveDraftExerciseItem(
      draftExerciseId = "dex_1",
      exerciseId = "ex_1",
      exerciseVersionId = "ex_1_v1",
      canonicalName = "Bench Press",
      restSecondsEffective = 120,
      stationSnapshot = station,
      measurementProfile = MeasurementProfile(
        AnchorDimension.LOAD,
        AnchorUnitClass.MASS_KG,
        ReactiveDimension.REPS,
      ),
      sets = sets,
    )
    val total = sets.size
    return ActiveDraftState(
      draftId = "draft_1",
      state = draftState,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 1, 15),
      effortSlider = 5,
      completedSetRowsCount = completedSetCount,
      totalSetRowsCount = total,
      totalCompletedExercises = if (total > 0 && completedSetCount == total) 1 else 0,
      totalCompletedReps = completedCountReps(completedSetCount),
      sections = if (total == 0) {
        emptyList()
      } else {
        listOf(
          ActiveDraftSectionItem(
            sectionId = "sec_1",
            sortOrder = 0,
            isSupersetGroup = false,
            exercises = listOf(ex),
            completedSets = sets.filter { it.isCompleted },
            plannedSets = sets.filter { !it.isCompleted },
          ),
        )
      },
      showDoneButton = total >= 1 && completedSetCount == total,
    )
  }

  private fun completedCountReps(count: Int): Int = count * 8

  private fun createVm(
    observeUseCase: ObserveActiveDraftUseCase = FakeObserveActiveDraftUseCase(sampleDraft()),
    completeUseCase: FakeCompleteSetUseCase = FakeCompleteSetUseCase(),
    mutateUseCase: FakeMutateDraftUseCase = FakeMutateDraftUseCase(),
    finishUseCase: FakeFinishWorkoutUseCase = FakeFinishWorkoutUseCase(),
    timer: FakeTimerServiceController = FakeTimerServiceController(),
    prefs: FakePreferencesStore = FakePreferencesStore(),
    dispatcher: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): ActiveWorkoutViewModel = ActiveWorkoutViewModel(
    observeActiveDraftUseCase = observeUseCase,
    completeSetUseCase = completeUseCase,
    mutateDraftUseCase = mutateUseCase,
    finishWorkoutUseCase = finishUseCase,
    timerServiceController = timer,
    preferencesStore = prefs,
    dispatchers = dispatcher,
  )

  @Test
  fun blankSlateAndObserveErrorRecoverOnRetry() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    var shouldThrow = true
    val flaky = object : ObserveActiveDraftUseCase {
      override fun observe(): Flow<ActiveDraftState?> = flow {
        if (shouldThrow) throw IllegalStateException("DB read error")
        emit(sampleDraft(completedSetCount = 0, plannedSetCount = 0))
      }
    }
    val vm = createVm(observeUseCase = flaky, dispatcher = FakeDispatcherProvider(dispatcher))
    assertTrue(vm.uiState.value.loadState is UiLoadState.Loading)

    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Error)

    shouldThrow = false
    vm.onEvent(ActiveWorkoutUiEvent.RetryObserve)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Empty)
    assertTrue(vm.uiState.value.isBlankSlateDraft)
    assertFalse(vm.uiState.value.footerState.canFinishEarly)
    assertFalse(vm.uiState.value.footerState.showDoneButton)
  }

  @Test
  fun doneButtonAppearsWhenAllCompletedAndReversesOnUncompleteOrAdd() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveActiveDraftUseCase(sampleDraft(completedSetCount = 2, plannedSetCount = 0))
    val complete = FakeCompleteSetUseCase()
    val vm = createVm(
      observeUseCase = observe,
      completeUseCase = complete,
      dispatcher = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    assertTrue(vm.uiState.value.footerState.showDoneButton)

    vm.effects.test {
      vm.onEvent(ActiveWorkoutUiEvent.UncompleteSet("set_2"))
      observe.stateFlow.value = sampleDraft(completedSetCount = 1, plannedSetCount = 1)
      advanceUntilIdle()

      assertEquals(listOf("set_2"), complete.recordedUncompletes)
      assertFalse(vm.uiState.value.footerState.showDoneButton)
      expectNoEvents()
    }

    observe.stateFlow.value = sampleDraft(completedSetCount = 2, plannedSetCount = 0)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.footerState.showDoneButton)

    observe.stateFlow.value = sampleDraft(completedSetCount = 2, plannedSetCount = 1)
    advanceUntilIdle()
    assertFalse(vm.uiState.value.footerState.showDoneButton)
  }

  @Test
  fun deleteSetEmitsUndoSnackbarRestoresOnUndoAndExpiresAfter5s() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val mutate = FakeMutateDraftUseCase()
    val vm = createVm(mutateUseCase = mutate, dispatcher = FakeDispatcherProvider(dispatcher))
    advanceUntilIdle()

    vm.effects.test {
      vm.onEvent(ActiveWorkoutUiEvent.DeleteSet("set_1"))
      advanceTimeBy(1_000L)
      assertTrue(awaitItem() is ActiveWorkoutUiEffect.ShowUndoDeleteSnackbar)
      assertTrue(vm.uiState.value.pendingUndoToken != null)

      vm.onEvent(ActiveWorkoutUiEvent.UndoDeleteSet)
      advanceUntilIdle()
      assertNull(vm.uiState.value.pendingUndoToken)
      assertTrue(mutate.recordedCalls.any { it.startsWith("restoreDeletedSet(") })

      vm.onEvent(ActiveWorkoutUiEvent.DeleteSet("set_2"))
      advanceTimeBy(1_000L)
      awaitItem()
      assertTrue(vm.uiState.value.pendingUndoToken != null)
      advanceTimeBy(5_000L)
      assertNull(vm.uiState.value.pendingUndoToken)
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun systemBackAndFinishWorkoutFlowsEmitExpectedNavigation() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveActiveDraftUseCase(sampleDraft(completedSetCount = 0, plannedSetCount = 1))
    val complete = FakeCompleteSetUseCase().apply {
      nextCompleteResult = AppResult.Ok(
        SetCompletionReceipt(setId = "set_1", restSecondsToStart = 120, triggeredDraftActivation = true),
      )
    }
    val finish = FakeFinishWorkoutUseCase()
    val timer = FakeTimerServiceController().apply { startRestTimer(60) }
    val vm = createVm(
      observeUseCase = observe,
      completeUseCase = complete,
      finishUseCase = finish,
      timer = timer,
      dispatcher = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(ActiveWorkoutUiEvent.FinishWorkoutClicked)
    advanceUntilIdle()
    assertEquals(0, finish.callCount)
    assertTrue(vm.uiState.value.statusMessage != null)

    vm.effects.test {
      vm.onEvent(ActiveWorkoutUiEvent.CompleteSetAsPlanned("set_1"))
      advanceUntilIdle()
      assertEquals(ActiveWorkoutUiEffect.RequestNotificationPermission, awaitItem())

      vm.onEvent(ActiveWorkoutUiEvent.SystemBackPressed)
      advanceUntilIdle()
      assertTrue(vm.uiState.value.footerState.isPauseDialogVisible)

      observe.stateFlow.value = sampleDraft(completedSetCount = 1, plannedSetCount = 0, draftState = DraftState.ACTIVE)
      advanceUntilIdle()

      vm.onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.DoneClicked))
      advanceUntilIdle()
      assertEquals(1, finish.callCount)
      assertEquals(
        ActiveWorkoutUiEffect.NavigateTo(NavRoute.Debrief("commit_1", "commit_1_seg_0", DebriefLaunchMode.LIVE)),
        awaitItem(),
      )
      cancelAndIgnoreRemainingEvents()
    }
  }
}
