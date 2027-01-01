package me.fru1t.gitgood.feature.workout.canvas

import androidx.lifecycle.SavedStateHandle
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.TargetPropagationResult
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeCompleteSetUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeFinishWorkoutUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeMutateDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveActiveDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveExerciseScrimUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent
import me.fru1t.gitgood.feature.workout.footer.FooterUiEvent
import me.fru1t.gitgood.feature.workout.sampleActiveDraftExercise
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSection
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSet
import me.fru1t.gitgood.feature.workout.sampleActiveDraftState
import me.fru1t.gitgood.feature.workout.sampleExerciseScrimContext
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimContent
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimUiEvent
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActiveWorkoutEffortPhaseViewModelTest {

  @Test
  fun preLockGuardsCompletionInBothViewModelsAndDismissAppliesNeutralCascade() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val complete = FakeCompleteSetUseCase()
    val mutate = FakeMutateDraftUseCase().apply {
      nextPropagateTargetResult = AppResult.Ok(
        TargetPropagationResult(
          updatedSetIds = listOf("set_2"),
          anchorChangedSetIds = emptySet(),
          reactiveChangedSetIds = setOf("set_2"),
        ),
      )
    }
    val vm = ActiveWorkoutViewModel(
      observeActiveDraftUseCase = FakeObserveActiveDraftUseCase(buildPreLockEffortDraft(isEffortLocked = false)),
      completeSetUseCase = complete,
      mutateDraftUseCase = mutate,
      finishWorkoutUseCase = FakeFinishWorkoutUseCase(),
      timerServiceController = FakeTimerServiceController(),
      preferencesStore = FakePreferencesStore(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    // Q3: Pre-lock completion blocked in View 5 VM
    vm.onEvent(ActiveWorkoutUiEvent.CompleteSetAsPlanned("set_1"))
    vm.onEvent(
      ActiveWorkoutUiEvent.Entry(
        SetEntryUiEvent.SaveMetrics("set_1", true, 100.0, 6, null, null, null),
      ),
    )
    advanceUntilIdle()
    assertTrue(complete.recordedAsPlanned.isEmpty())
    assertTrue(complete.recordedCustom.isEmpty())

    // Q8 + Item 6: Pre-lock range save opens prompt and Apply emits PropagationPopEvent
    vm.onEvent(
      ActiveWorkoutUiEvent.Entry(
        SetEntryUiEvent.SavePlannedTarget(
          setId = "set_1", anchorValue = 100.0, reactiveValue = 6,
          leftReactive = null, rightReactive = null,
          pinAnchor = false, pinReactive = false,
          targetReactiveMin = 5, targetReactiveMax = 9,
        ),
      ),
    )
    advanceUntilIdle()
    val successBeforeProp = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals("Apply 5–9 reps to 1 remaining set?", successBeforeProp.targetPropagationPrompt?.summaryLabel)

    vm.onEvent(ActiveWorkoutUiEvent.ApplyTargetPropagation)
    advanceUntilIdle()
    val popEvent = (vm.uiState.value.loadState as UiLoadState.Success).data.propagationPopEvent
    assertNotNull(popEvent)
    assertEquals(listOf("set_2"), popEvent?.orderedSetIds)
    assertEquals(setOf("set_2"), popEvent?.reactiveSetIds)

    // Q10: DismissEffortCard increments cascade token & calls lockAndApplyEffortGoal(NEUTRAL)
    vm.onEvent(ActiveWorkoutUiEvent.DismissEffortCard)
    vm.onEvent(ActiveWorkoutUiEvent.Footer(FooterUiEvent.DismissEffortCard))
    advanceUntilIdle()
    assertEquals(2, (vm.uiState.value.loadState as UiLoadState.Success).data.effortCascadeToken)
    assertEquals(2, mutate.recordedCalls.count { it == "lockAndApplyEffortGoal(${EffortLevelSpec.NEUTRAL})" })

    // View 8 sibling parity: pre-lock blocks completion + ApplyTargetPropagation emits propagationPopEvent
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion()
    val station = SyntheticFixtures.stationSnapshot()
    val scrimSets = listOf(
      sampleActiveDraftSet("set_1", exerciseId = ex.uuid, exerciseCanonicalName = ex.canonicalName, exerciseVersionId = ver.id, plannedAnchor = 100.0, plannedReactive = 6, stationSnapshot = station),
      sampleActiveDraftSet("set_2", exerciseId = ex.uuid, exerciseCanonicalName = ex.canonicalName, exerciseVersionId = ver.id, sequenceIndex = 1, plannedAnchor = 100.0, plannedReactive = 6, stationSnapshot = station),
    )
    val scrimCtx = sampleExerciseScrimContext(
      exerciseId = ex.uuid,
      canonicalName = ex.canonicalName,
      activeVersion = ver,
      stationSnapshot = station,
      isEffortLocked = false,
      todaySets = scrimSets,
    )
    val scrimVm = ExerciseScrimViewModel(
      observeExerciseScrimUseCase = FakeObserveExerciseScrimUseCase(scrimCtx),
      mutateDraftUseCase = mutate,
      completeSetUseCase = complete,
      exerciseStore = FakeExerciseStore(),
      preferencesStore = FakePreferencesStore(),
      timerServiceController = FakeTimerServiceController(),
      savedStateHandle = SavedStateHandle(mapOf("draftExerciseId" to "dex_1")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()
    scrimVm.onEvent(ExerciseScrimUiEvent.CompleteSetAsPlanned("set_1"))
    advanceUntilIdle()
    assertTrue(complete.recordedAsPlanned.isEmpty())

    scrimVm.onEvent(
      ExerciseScrimUiEvent.SetEntry(
        SetEntryUiEvent.SavePlannedTarget(
          setId = "set_1", anchorValue = 100.0, reactiveValue = 6,
          leftReactive = null, rightReactive = null,
          pinAnchor = false, pinReactive = false,
          targetReactiveMin = 5, targetReactiveMax = 9,
        ),
      ),
    )
    advanceUntilIdle()
    scrimVm.onEvent(ExerciseScrimUiEvent.ApplyTargetPropagation)
    advanceUntilIdle()
    val scrimPop = ((scrimVm.uiState.value.loadState as UiLoadState.Success).data as ExerciseScrimContent).propagationPopEvent
    assertNotNull(scrimPop)
    assertEquals(listOf("set_2"), scrimPop?.orderedSetIds)
  }
}

internal fun buildPreLockEffortDraft(isEffortLocked: Boolean = false): ActiveDraftState {
  val benchSets = listOf(
    sampleActiveDraftSet(
      setId = "set_w", sequenceIndex = 0, plannedAnchor = 50.0, plannedReactive = 8,
      attributes = SetAttributes(warmup = true),
    ),
    sampleActiveDraftSet(
      setId = "set_1", sequenceIndex = 1, plannedAnchor = 100.0, plannedReactive = 6,
      targetReactiveMin = 4, targetReactiveMax = 8,
    ),
    sampleActiveDraftSet(
      setId = "set_2", sequenceIndex = 2, plannedAnchor = 100.0, plannedReactive = 6,
      targetReactiveMin = 4, targetReactiveMax = 8,
    ),
  )
  val durSet = sampleActiveDraftSet(
    setId = "set_dur", draftExerciseId = "dex_2", exerciseId = "ex_2",
    exerciseCanonicalName = "Plank", exerciseVersionId = "v2", sequenceIndex = 0,
    plannedAnchor = 0.0, plannedReactive = 50, targetReactiveMin = 45, targetReactiveMax = 60,
  )
  val ex1 = sampleActiveDraftExercise(sets = benchSets)
  val ex2 = sampleActiveDraftExercise(
    draftExerciseId = "dex_2", exerciseId = "ex_2", exerciseVersionId = "v2",
    canonicalName = "Plank", restSecondsEffective = 60,
    measurementProfile = MeasurementProfile.P01.copy(reactiveDimension = ReactiveDimension.DURATION),
    sets = listOf(durSet),
  )
  return sampleActiveDraftState(
    draftId = "draft_pre",
    state = DraftState.DRAFT,
    originLocalDate = LocalDate.of(2026, 3, 1),
    effortSlider = 3,
    isEffortLocked = isEffortLocked,
    sections = listOf(
      sampleActiveDraftSection("sec_1", sortOrder = 0, exercises = listOf(ex1)),
      sampleActiveDraftSection("sec_2", sortOrder = 1, exercises = listOf(ex2)),
    ),
  )
}
