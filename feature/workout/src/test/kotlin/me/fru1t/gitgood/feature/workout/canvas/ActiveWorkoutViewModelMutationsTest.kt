package me.fru1t.gitgood.feature.workout.canvas

import app.cash.turbine.test
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftMuscleSlotItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.CanvasOrderEntry
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeCompleteSetUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeFinishWorkoutUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeMutateDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveActiveDraftUseCase
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent
import me.fru1t.gitgood.feature.workout.footer.FooterUiEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutViewModelMutationsTest {

  private fun sampleDraft(): ActiveDraftState {
    val station = StationSnapshot()
    val sets = (1..2).map { idx ->
      ActiveDraftSetItem(
        setId = "set_$idx",
        draftExerciseId = "dex_1",
        exerciseId = "ex_1",
        exerciseCanonicalName = "Bench Press",
        exerciseVersionId = "ex_1_v1",
        sequenceIndex = idx - 1,
        isCompleted = false,
        plannedAnchor = 100.0,
        plannedReactive = 8,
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
    return ActiveDraftState(
      draftId = "draft_1",
      state = DraftState.ACTIVE,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 1, 15),
      effortSlider = 5,
      completedSetRowsCount = 0,
      totalSetRowsCount = 2,
      totalCompletedExercises = 0,
      totalCompletedReps = 0,
      sections = listOf(
        ActiveDraftSectionItem(
          sectionId = "sec_1",
          sortOrder = 0,
          isSupersetGroup = false,
          exercises = listOf(ex),
          completedSets = emptyList(),
          plannedSets = sets,
        ),
      ),
    )
  }

  @Test
  fun pauseForHubNavigatesToTodayHubWithRestAwarePause() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val timer = FakeTimerServiceController().apply {
      startWorkoutTimer(5_000L)
      startRestTimer(60)
    }
    val vm = ActiveWorkoutViewModel(
      observeActiveDraftUseCase = FakeObserveActiveDraftUseCase(sampleDraft()),
      completeSetUseCase = FakeCompleteSetUseCase(),
      mutateDraftUseCase = FakeMutateDraftUseCase(),
      finishWorkoutUseCase = FakeFinishWorkoutUseCase(),
      timerServiceController = timer,
      preferencesStore = FakePreferencesStore(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.effects.test {
      vm.onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.PauseAndReturnToHub))
      advanceUntilIdle()
      assertEquals(ActiveWorkoutUiEffect.NavigateTo(NavRoute.TodayHub), awaitItem())
      assertTrue(timer.recordedCommands.contains("pauseForHub()"))
      assertTrue(timer.timerState.value.pendingPauseOnRestZero)
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun exerciseSelectionAndAttributesAndRirDispatchToMutateDraft() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observe = FakeObserveActiveDraftUseCase(sampleDraft())
    val mutate = FakeMutateDraftUseCase()
    val vm = ActiveWorkoutViewModel(
      observeActiveDraftUseCase = observe,
      completeSetUseCase = FakeCompleteSetUseCase(),
      mutateDraftUseCase = mutate,
      finishWorkoutUseCase = FakeFinishWorkoutUseCase(),
      timerServiceController = FakeTimerServiceController(),
      preferencesStore = FakePreferencesStore(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.effects.test {
      vm.onEvent(ActiveWorkoutUiEvent.OnExerciseSelected("ex_new"))
      advanceUntilIdle()
      assertTrue(mutate.recordedCalls.contains("addExerciseSection(ex_new)"))

      val current = observe.stateFlow.value!!
      observe.stateFlow.value = current.copy(
        sections = current.sections + current.sections.first().copy(
          sectionId = "sec_new_1",
          exercises = listOf(current.sections.first().exercises.first().copy(draftExerciseId = "dex_new_1")),
        ),
      )
      advanceUntilIdle()
      assertEquals(ActiveWorkoutUiEffect.OpenExerciseScrim("dex_new_1"), awaitItem())
      cancelAndIgnoreRemainingEvents()
    }

    vm.onEvent(ActiveWorkoutUiEvent.SetExerciseRir("dex_1", RirFeedback.HARD))
    vm.onEvent(ActiveWorkoutUiEvent.Entry(SetEntryUiEvent.ToggleAttribute("set_1", SetAttribute.FAILURE)))
    vm.onEvent(ActiveWorkoutUiEvent.ApplyLiveAdjustmentChip("set_1"))
    vm.onEvent(ActiveWorkoutUiEvent.MoveSetRow("sec_1", "set_1", 1))
    advanceUntilIdle()

    assertTrue(mutate.recordedCalls.contains("setExerciseRir(dex_1, HARD)"))
    assertTrue(mutate.recordedCalls.contains("toggleSetAttribute(set_1, FAILURE)"))
    assertTrue(mutate.recordedCalls.contains("applyLiveAdjustmentChip(set_1)"))
    assertTrue(mutate.recordedCalls.contains("reorderRowsInSection(sec_1, [set_2, set_1])"))
  }

  @Test
  fun customAchievedSaveErrorSurfacesStatusMessage() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val complete = FakeCompleteSetUseCase().apply {
      nextCompleteResult = AppResult.Err(AppError.ValidationError("actualAnchor", "Invalid weight"))
    }
    val vm = ActiveWorkoutViewModel(
      observeActiveDraftUseCase = FakeObserveActiveDraftUseCase(sampleDraft()),
      completeSetUseCase = complete,
      mutateDraftUseCase = FakeMutateDraftUseCase(),
      finishWorkoutUseCase = FakeFinishWorkoutUseCase(),
      timerServiceController = FakeTimerServiceController(),
      preferencesStore = FakePreferencesStore(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(
      ActiveWorkoutUiEvent.Entry(
        SetEntryUiEvent.SaveMetrics(
          setId = "set_1",
          isCustomAchievedCompletion = true,
          anchorValue = -5.0,
          reactiveValue = 8,
          leftReactive = null,
          rightReactive = null,
          pinnedValues = null,
        ),
      ),
    )
    advanceUntilIdle()
    assertEquals("Invalid weight", vm.uiState.value.statusMessage)
  }

  @Test
  fun savePlannedTargetSetCountModePinsAndMuscleSlotLifecycleDispatchToMutateDraft() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val mutate = FakeMutateDraftUseCase()
    val vm = ActiveWorkoutViewModel(
      observeActiveDraftUseCase = FakeObserveActiveDraftUseCase(sampleDraft()),
      completeSetUseCase = FakeCompleteSetUseCase(),
      mutateDraftUseCase = mutate,
      finishWorkoutUseCase = FakeFinishWorkoutUseCase(),
      timerServiceController = FakeTimerServiceController(),
      preferencesStore = FakePreferencesStore(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(ActiveWorkoutUiEvent.EffortSliderCommitted(8))
    vm.onEvent(ActiveWorkoutUiEvent.ToggleSetCountMode)
    vm.onEvent(ActiveWorkoutUiEvent.ResetManualPins)
    vm.onEvent(ActiveWorkoutUiEvent.AddMuscleSlot(MajorMuscleGroup.CHEST))
    vm.onEvent(ActiveWorkoutUiEvent.AutoFillMuscleSlot("slot_1"))
    vm.onEvent(ActiveWorkoutUiEvent.RemoveMuscleSlot("slot_2"))
    vm.onEvent(
      ActiveWorkoutUiEvent.Entry(
        SetEntryUiEvent.SavePlannedTarget(
          setId = "set_1",
          anchorValue = 115.0,
          reactiveValue = 6,
          leftReactive = null,
          rightReactive = null,
          pinAnchor = true,
          pinReactive = false,
        ),
      ),
    )
    advanceUntilIdle()

    assertTrue(mutate.recordedCalls.contains("setEffortSlider(8)"))
    assertTrue(mutate.recordedCalls.contains("setSetCountMode(${DraftSetCountMode.AUTO})"))
    assertTrue(mutate.recordedCalls.contains("resetManualPins()"))
    assertTrue(mutate.recordedCalls.contains("addMuscleSlot(CHEST, 3)"))
    assertTrue(mutate.recordedCalls.contains("fillMuscleSlot(slot_1, null)"))
    assertTrue(mutate.recordedCalls.contains("removeMuscleSlot(slot_2)"))
    assertTrue(
      mutate.recordedCalls.any {
        it.startsWith("savePlannedSetTarget(set_1, anchor=115.0, reactive=6") &&
          it.contains("pinAnchor=true, pinReactive=false")
      },
    )

    // Pick Exercise for a MuscleSlot navigates to selector (with lockMuscleFilter = true when slot muscle resolves)
    val observe = FakeObserveActiveDraftUseCase(
      sampleDraft().copy(
        muscleSlots = listOf(
          ActiveDraftMuscleSlotItem(
            slotId = "slot_chest_1",
            majorMuscleId = MajorMuscleGroup.CHEST,
            targetWorkingSets = 3,
          ),
        ),
      ),
    )
    val slotMutate = FakeMutateDraftUseCase()
    val slotVm = ActiveWorkoutViewModel(
      observeActiveDraftUseCase = observe,
      completeSetUseCase = FakeCompleteSetUseCase(),
      mutateDraftUseCase = slotMutate,
      finishWorkoutUseCase = FakeFinishWorkoutUseCase(),
      timerServiceController = FakeTimerServiceController(),
      preferencesStore = FakePreferencesStore(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    slotVm.effects.test {
      slotVm.onEvent(ActiveWorkoutUiEvent.PickExerciseForMuscleSlot("slot_chest_1"))
      assertEquals(
        ActiveWorkoutUiEffect.NavigateTo(
          NavRoute.ExerciseSelector(
            mode = ExerciseSelectorMode.RETRO_LOGGER,
            initialMuscleFilter = MajorMuscleGroup.CHEST,
            lockMuscleFilter = true,
          ),
        ),
        awaitItem(),
      )
      slotVm.onEvent(ActiveWorkoutUiEvent.OnExerciseSelected("ex_picked"))
      advanceUntilIdle()
      assertTrue(slotMutate.recordedCalls.contains("fillMuscleSlot(slot_chest_1, ex_picked)"))
      cancelAndIgnoreRemainingEvents()
    }

    // Intermixed canvas reorder + MoveSection + MoveCanvasSlot dispatch reorderCanvasItems
    val mixedEntries = listOf(
      CanvasOrderEntry.MuscleSlot("slot_chest_1"),
      CanvasOrderEntry.Section("sec_1"),
    )
    slotVm.onEvent(ActiveWorkoutUiEvent.CanvasItemsReordered(mixedEntries))
    slotVm.onEvent(ActiveWorkoutUiEvent.MoveSection("sec_1", 1))
    slotVm.onEvent(ActiveWorkoutUiEvent.MoveCanvasSlot("slot_chest_1", -1))
    advanceUntilIdle()
    assertTrue(slotMutate.reorderedCanvasItems.contains(mixedEntries))
    assertEquals(3, slotMutate.reorderedCanvasItems.size)
  }
}
