package me.fru1t.gitgood.feature.debrief.viewmodel

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.debrief.FinalizedReceipt
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.usecase.FakeObserveDebriefUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeSaveDebriefInputUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.debrief.DebriefTestFixtures.createViewModel
import me.fru1t.gitgood.feature.debrief.DebriefTestFixtures.pendingSnapshot
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DebriefViewModelTest {

  @Test
  fun immediatePerAnswerPersistence_savesRirSentimentNoteAndTemplateToggle() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observeUseCase = FakeObserveDebriefUseCase(pendingSnapshot(canUpdateTemplate = true))
    val saveUseCase = FakeSaveDebriefInputUseCase()
    val vm = createViewModel(
      observeUseCase = observeUseCase,
      saveUseCase = saveUseCase,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()

    vm.onEvent(DebriefUiEvent.SelectExerciseRir("ce_1", RirFeedback.MODERATE))
    advanceUntilIdle()
    assertEquals(
      "seg_1" to DebriefInputPatch(exerciseRirUpdates = mapOf("ce_1" to RirFeedback.MODERATE)),
      saveUseCase.recordedSaves.last(),
    )

    // Tapping same RIR toggles it off
    vm.onEvent(DebriefUiEvent.SelectExerciseRir("ce_1", RirFeedback.MODERATE))
    advanceUntilIdle()
    assertEquals(
      "seg_1" to DebriefInputPatch(exerciseRirUpdates = mapOf("ce_1" to null)),
      saveUseCase.recordedSaves.last(),
    )

    vm.onEvent(DebriefUiEvent.SelectSentiment(WorkoutSentiment.GREAT))
    advanceUntilIdle()
    assertEquals(
      "seg_1" to DebriefInputPatch(overallSentiment = WorkoutSentiment.GREAT),
      saveUseCase.recordedSaves.last(),
    )

    vm.onEvent(DebriefUiEvent.DebriefNoteChanged("Strong bench session"))
    advanceUntilIdle()
    assertEquals(
      "seg_1" to DebriefInputPatch(debriefNote = "Strong bench session", updateDebriefNote = true),
      saveUseCase.recordedSaves.last(),
    )

    vm.onEvent(DebriefUiEvent.ToggleUpdateTemplate(true))
    advanceUntilIdle()
    assertEquals(
      "seg_1" to DebriefInputPatch(updateTemplateRequested = true),
      saveUseCase.recordedSaves.last(),
    )
  }

  @Test
  fun toggleUpdateTemplate_ignoredWhenCanUpdateTemplateIsFalse() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observeUseCase = FakeObserveDebriefUseCase(pendingSnapshot(canUpdateTemplate = false))
    val saveUseCase = FakeSaveDebriefInputUseCase()
    val vm = createViewModel(
      observeUseCase = observeUseCase,
      saveUseCase = saveUseCase,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    vm.onEvent(DebriefUiEvent.ToggleUpdateTemplate(true))
    advanceUntilIdle()

    assertTrue(saveUseCase.recordedSaves.isEmpty())
  }

  @Test
  fun finalizeSegment_guardsDoubleClickAndHandlesErrorRetry() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observeUseCase = FakeObserveDebriefUseCase(pendingSnapshot())
    val gate = CompletableDeferred<AppResult<FinalizedReceipt>>()
    val recordedCalls = mutableListOf<String>()
    val gatedFinalize = object : FinalizeSegmentUseCase {
      override suspend fun finalize(segmentId: String): AppResult<FinalizedReceipt> {
        recordedCalls.add(segmentId)
        return gate.await()
      }
    }

    val vm = createViewModel(
      observeUseCase = observeUseCase,
      finalizeUseCase = gatedFinalize,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    // Double-tap while in-flight
    vm.onEvent(DebriefUiEvent.CloseDebriefAndFinalize)
    vm.onEvent(DebriefUiEvent.CloseDebriefAndFinalize)
    advanceUntilIdle()

    assertEquals(listOf("seg_1"), recordedCalls)
    val inFlight = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(inFlight.isFinalizing)
    assertEquals(FinalizationStatus.PENDING_DEBRIEF, inFlight.finalizationStatus)

    // Fail first attempt -> preserves PENDING_DEBRIEF with retry banner
    gate.complete(AppResult.Err(AppError.InvariantBlocked("TEST_ERR", "Transient failure")))
    advanceUntilIdle()

    val afterErr = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(afterErr.isFinalizing)
    assertEquals("Transient failure", afterErr.finalizeError)
    assertEquals(FinalizationStatus.PENDING_DEBRIEF, afterErr.finalizationStatus)
  }

  @Test
  fun pendingMapping_populatesDataLabFactTemplateDiffAndRoughDayFlag() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val observeUseCase = FakeObserveDebriefUseCase(pendingSnapshot(canUpdateTemplate = true))
    val vm = createViewModel(
      observeUseCase = observeUseCase,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(initial.dataLabFact.isNotBlank())
    assertTrue(initial.templateDiffPreviewLines.size >= 3)
    assertFalse(initial.isRoughOrLightSession)

    // Selecting Rough / Drained toggles rough-day visual framing without punitive errors
    vm.onEvent(DebriefUiEvent.SelectSentiment(WorkoutSentiment.DRAINED))
    advanceUntilIdle()
    val roughState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(roughState.isRoughOrLightSession)

    vm.onEvent(DebriefUiEvent.SelectSentiment(WorkoutSentiment.GOOD))
    advanceUntilIdle()
    val solidState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(solidState.isRoughOrLightSession)
  }
}
