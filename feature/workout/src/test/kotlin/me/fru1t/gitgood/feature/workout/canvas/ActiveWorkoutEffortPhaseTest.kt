package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.SavedStateHandle
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.contracts.workout.ScrimCalibrationCard
import me.fru1t.gitgood.core.contracts.workout.TargetPropagationResult
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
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
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimContent
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimUiEvent
import me.fru1t.gitgood.feature.workout.scrim.ExerciseScrimViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActiveWorkoutEffortPhaseTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun buildPreLockDraft(isEffortLocked: Boolean = false): ActiveDraftState {
    val station = StationSnapshot()
    val sets = listOf(
      ActiveDraftSetItem(
        setId = "set_w", draftExerciseId = "dex_1", exerciseId = "ex_1",
        exerciseCanonicalName = "Bench Press", exerciseVersionId = "v1",
        sequenceIndex = 0, isCompleted = false, plannedAnchor = 50.0, plannedReactive = 8,
        attributes = SetAttributes(warmup = true), stationSnapshot = station,
      ),
      ActiveDraftSetItem(
        setId = "set_1", draftExerciseId = "dex_1", exerciseId = "ex_1",
        exerciseCanonicalName = "Bench Press", exerciseVersionId = "v1",
        sequenceIndex = 1, isCompleted = false, plannedAnchor = 100.0, plannedReactive = 6,
        targetReactiveMin = 4, targetReactiveMax = 8, stationSnapshot = station,
      ),
      ActiveDraftSetItem(
        setId = "set_2", draftExerciseId = "dex_1", exerciseId = "ex_1",
        exerciseCanonicalName = "Bench Press", exerciseVersionId = "v1",
        sequenceIndex = 2, isCompleted = false, plannedAnchor = 100.0, plannedReactive = 6,
        targetReactiveMin = 4, targetReactiveMax = 8, stationSnapshot = station,
      ),
      ActiveDraftSetItem(
        setId = "set_dur", draftExerciseId = "dex_2", exerciseId = "ex_2",
        exerciseCanonicalName = "Plank", exerciseVersionId = "v2",
        sequenceIndex = 0, isCompleted = false, plannedAnchor = 0.0, plannedReactive = 50,
        targetReactiveMin = 45, targetReactiveMax = 60, stationSnapshot = station,
      ),
    )
    val ex1 = ActiveDraftExerciseItem(
      draftExerciseId = "dex_1", exerciseId = "ex_1", exerciseVersionId = "v1",
      canonicalName = "Bench Press", restSecondsEffective = 120,
      stationSnapshot = station, measurementProfile = MeasurementProfile.P01, sets = sets.take(3),
    )
    val ex2 = ActiveDraftExerciseItem(
      draftExerciseId = "dex_2", exerciseId = "ex_2", exerciseVersionId = "v2",
      canonicalName = "Plank", restSecondsEffective = 60,
      stationSnapshot = station,
      measurementProfile = MeasurementProfile.P01.copy(reactiveDimension = ReactiveDimension.DURATION),
      sets = listOf(sets.last()),
    )
    return ActiveDraftState(
      draftId = "draft_pre",
      state = DraftState.DRAFT,
      originType = OriginType.TEMPLATE,
      originLocalDate = LocalDate.of(2026, 3, 1),
      effortSlider = 3,
      isEffortLocked = isEffortLocked,
      completedSetRowsCount = 0,
      totalSetRowsCount = 4,
      totalCompletedExercises = 0,
      totalCompletedReps = 0,
      sections = listOf(
        ActiveDraftSectionItem("sec_1", 0, false, listOf(ex1), emptyList(), sets.take(3)),
        ActiveDraftSectionItem("sec_2", 1, false, listOf(ex2), emptyList(), listOf(sets.last())),
      ),
    )
  }

  @Test
  fun preLockCanvasDisplaysRangeCellsAndDisablesCompletionUntilLocked() {
    val state = ActiveWorkoutUiMapper.map(
      draft = buildPreLockDraft(isEffortLocked = false),
      timer = TimerSnapshot(),
      unitSystem = UnitSystem.IMPERIAL,
      flags = CanvasInteractionFlags(),
    )
    composeRule.setContent { ActiveWorkoutContent(state = state, onEvent = {}) }

    composeRule.onNodeWithTag("workout_canvas_list").performScrollToNode(hasTestTag("workout_set_set_w"))
    // Warmup remains discrete scalar "8", completion box disabled ("—")
    composeRule.onNodeWithTag("workout_set_set_w_reactive_metric").assertTextContains("8")
    composeRule.onNodeWithTag("workout_set_set_w_complete_box").assertIsNotEnabled()

    // Unpinned working set renders "4–8" range & disabled "—" box, omitting Complete TalkBack action
    composeRule.onNodeWithTag("workout_canvas_list").performScrollToNode(hasTestTag("workout_set_set_1"))
    composeRule.onNodeWithTag("workout_set_set_1_reactive_metric").assertTextContains("4–8")
    composeRule.onNodeWithTag("workout_set_set_1_complete_box").assertIsNotEnabled().assertTextContains("—")
    val customLabels = composeRule.onNodeWithTag("workout_set_set_1")
      .fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }
    assertFalse("Complete set as planned" in customLabels)

    // Duration working set renders compact "0:45–1:00"
    composeRule.onNodeWithTag("workout_canvas_list").performScrollToNode(hasTestTag("workout_set_set_dur"))
    composeRule.onNodeWithTag("workout_set_set_dur_reactive_metric")
      .assertTextContains("0:45–1:00")
  }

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
      observeActiveDraftUseCase = FakeObserveActiveDraftUseCase(buildPreLockDraft(isEffortLocked = false)),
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
      ActiveDraftSetItem("set_1", "dex_1", ex.uuid, ex.canonicalName, ver.id, 0, false, plannedAnchor = 100.0, plannedReactive = 6, stationSnapshot = station),
      ActiveDraftSetItem("set_2", "dex_1", ex.uuid, ex.canonicalName, ver.id, 1, false, plannedAnchor = 100.0, plannedReactive = 6, stationSnapshot = station),
    )
    val scrimCtx = ExerciseScrimContext(
      draftExerciseId = "dex_1", exerciseId = ex.uuid, canonicalName = ex.canonicalName,
      draftRestSeconds = 90, activeVersion = ver, stationSnapshot = station,
      isEffortLocked = false, todaySets = scrimSets, quickAddPills = emptyList(),
      availablePinnedTuples = listOf(""), selectedPinnedTupleKey = "",
      projectionCurvePoints = emptyList(), multiDayHistory = emptyList(),
      prTable = emptyList(), est1RmTrend = emptyList(), volumeTrend = emptyList(),
      calibrationCard = ScrimCalibrationCard(predictionTier = 2, sessionCount = 3),
      versionHistory = emptyList(),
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

internal fun ComposeTestRule.scrollWorkoutNodeAboveFooter(
  itemTag: String,
  targetTag: String = itemTag,
): SemanticsNodeInteraction {
  onNodeWithTag("workout_canvas_list").performScrollToNode(hasTestTag(itemTag))
  val targetNode = onNodeWithTag(targetTag)
  val bounds = targetNode.fetchSemanticsNode().boundsInRoot
  val footerTop = onNodeWithTag("workout_footer_bar").fetchSemanticsNode().boundsInRoot.top
  if (bounds.bottom > footerTop - 4f) {
    val deltaY = (bounds.bottom - footerTop) + 24f
    onNodeWithTag("workout_canvas_list").performSemanticsAction(SemanticsActions.ScrollBy) { action ->
      action(0f, deltaY)
    }
    waitForIdle()
  }
  return targetNode
}
