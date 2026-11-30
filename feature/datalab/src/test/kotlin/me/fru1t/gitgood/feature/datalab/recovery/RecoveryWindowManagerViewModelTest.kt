package me.fru1t.gitgood.feature.datalab.recovery

import androidx.lifecycle.SavedStateHandle
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.datalab.LayoffReentryStatus
import me.fru1t.gitgood.core.contracts.datalab.ManageRecoveryUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecoveryManagerState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.usecase.FakeManageRecoveryUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RecoveryWindowManagerViewModelTest {

  private val today: LocalDate = LocalDate.of(2026, 3, 20)

  private fun createViewModel(
    manageRecovery: ManageRecoveryUseCase = FakeManageRecoveryUseCase(),
    exerciseStore: FakeExerciseStore = FakeExerciseStore(),
    clock: FakeClockProvider = FakeClockProvider().apply { setDateTime(today) },
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    dispatcherProvider: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): RecoveryWindowManagerViewModel = RecoveryWindowManagerViewModel(
    manageRecoveryUseCase = manageRecovery,
    exerciseStore = exerciseStore,
    clockProvider = clock,
    dispatchers = dispatcherProvider,
    savedStateHandle = savedStateHandle,
  )

  @Test
  fun emptyStateAndObserveError_renderAndRecover() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    var shouldThrow = true
    val delegate = FakeManageRecoveryUseCase()
    val flaky = object : ManageRecoveryUseCase by delegate {
      override fun observeState(): Flow<RecoveryManagerState> = flow {
        if (shouldThrow) throw IllegalStateException("Read failure")
        emit(RecoveryManagerState())
      }
    }
    val vm = createViewModel(
      manageRecovery = flaky,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )

    assertTrue(vm.uiState.value.loadState is UiLoadState.Loading)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Error)

    shouldThrow = false
    vm.onEvent(RecoveryWindowManagerUiEvent.RetryObserve)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Empty)
  }

  @Test
  fun deloadForm_prefills7dDefaultAndSavesWindow() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val fakeUseCase = FakeManageRecoveryUseCase()
    val vm = createViewModel(
      manageRecovery = fakeUseCase,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(RecoveryWindowManagerUiEvent.OpenCreateForm(RecoveryWindowType.DELOAD))
    advanceUntilIdle()
    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    val form = content.editorForm!!
    assertEquals("2026-03-20", form.startDateText)
    assertEquals("2026-03-26", form.endDateText)
    assertTrue(form.canSave)

    vm.onEvent(RecoveryWindowManagerUiEvent.FormSaveClicked)
    advanceUntilIdle()
    assertTrue("saveWindow(DELOAD)" in fakeUseCase.recordedActions)
  }

  @Test
  fun vacationForm_enforces7dRetroactiveClampAnd42dLayoffWarning() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val fakeUseCase = FakeManageRecoveryUseCase()
    val vm = createViewModel(
      manageRecovery = fakeUseCase,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(RecoveryWindowManagerUiEvent.OpenCreateForm(RecoveryWindowType.VACATION))
    advanceUntilIdle()

    // 8 days prior to 2026-03-20 is 2026-03-12 -> blocked by 7d retroactive clamp!
    vm.onEvent(RecoveryWindowManagerUiEvent.FormStartDateChanged("2026-03-12"))
    advanceUntilIdle()
    val clampedContent = (vm.uiState.value.loadState as UiLoadState.Success).data
    val clampedForm = clampedContent.editorForm!!
    assertNotNull(clampedForm.startDateError)
    assertEquals(LocalDate.of(2026, 3, 13), clampedForm.vacationClampedToMinDate)
    assertFalse(clampedForm.canSave)

    // Attempt save while out of clamp -> blocked
    vm.onEvent(RecoveryWindowManagerUiEvent.FormSaveClicked)
    advanceUntilIdle()
    assertTrue(fakeUseCase.recordedActions.none { it.startsWith("saveWindow") })

    // Clamp to earliest allowed (2026-03-13) and set end date 45 days later -> >= 42d layoff warning!
    vm.onEvent(RecoveryWindowManagerUiEvent.FormClampVacationStartToEarliest)
    vm.onEvent(RecoveryWindowManagerUiEvent.FormEndDateChanged("2026-04-26"))
    advanceUntilIdle()

    val validForm = (vm.uiState.value.loadState as UiLoadState.Success).data.editorForm!!
    assertNull(validForm.startDateError)
    assertEquals(45, validForm.layoffWarningDays)
    assertTrue(validForm.canSave)

    vm.onEvent(RecoveryWindowManagerUiEvent.FormSaveClicked)
    advanceUntilIdle()
    assertTrue("saveWindow(VACATION)" in fakeUseCase.recordedActions)
  }

  @Test
  fun injuryFormAnd14dCheckinFocus_validateTargetsAndHandleCheckinResponses() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val injWindow = SyntheticFixtures.recoveryWindow(
      id = "inj_focus_1",
      type = RecoveryWindowType.INJURY,
      startLocalDate = today.minusDays(14),
      endLocalDate = null,
      targetMuscleIds = setOf(MajorMuscleGroup.SHOULDERS),
      note = "Rotator cuff tweak",
    )
    val fakeUseCase = FakeManageRecoveryUseCase(
      initialState = RecoveryManagerState(
        activeWindows = listOf(injWindow),
        layoffReentry = LayoffReentryStatus(
          isActive = true,
          qualifyingIdleDays = 45,
          reentryRampDaysRemaining = 10,
          reentryStartLocalDate = today.minusDays(4),
        ),
        pendingCheckinWindowIds = setOf("inj_focus_1"),
      ),
    )

    val vm = createViewModel(
      manageRecovery = fakeUseCase,
      savedStateHandle = SavedStateHandle(mapOf("focusCheckinWindowId" to "inj_focus_1")),
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals("inj_focus_1", content.focusedCheckinWindow?.id)
    assertTrue(content.focusedCheckinWindow?.isFocusedCheckin == true)
    assertTrue(content.layoffReentry.isActive)
    assertEquals(10, content.layoffReentry.reentryRampDaysRemaining)

    // Snooze 14d vs Resolve
    vm.onEvent(RecoveryWindowManagerUiEvent.SnoozeInjuryCheckin14d("inj_focus_1"))
    vm.onEvent(RecoveryWindowManagerUiEvent.ResolveInjuryCheckin("inj_focus_1"))
    advanceUntilIdle()
    assertTrue("acknowledgeInjuryCheckin(inj_focus_1)" in fakeUseCase.recordedActions)
    assertTrue("endWindowNow(inj_focus_1)" in fakeUseCase.recordedActions)

    // Creating a new Injury with zero muscles/exercises selected is blocked
    vm.onEvent(RecoveryWindowManagerUiEvent.OpenCreateForm(RecoveryWindowType.INJURY))
    advanceUntilIdle()
    val emptyInjuryForm = (vm.uiState.value.loadState as UiLoadState.Success).data.editorForm!!
    assertNotNull(emptyInjuryForm.targetError)
    assertFalse(emptyInjuryForm.canSave)

    vm.onEvent(RecoveryWindowManagerUiEvent.FormToggleMuscle(MajorMuscleGroup.LEGS))
    advanceUntilIdle()
    val validInjuryForm = (vm.uiState.value.loadState as UiLoadState.Success).data.editorForm!!
    assertNull(validInjuryForm.targetError)
    assertTrue(validInjuryForm.canSave)
  }

  @Test
  fun deleteConfirmation_triggersDeleteWindow() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val deload = SyntheticFixtures.recoveryWindow(
      id = "deload_1",
      type = RecoveryWindowType.DELOAD,
      startLocalDate = today.minusDays(2),
      endLocalDate = today.plusDays(4),
    )
    val fakeUseCase = FakeManageRecoveryUseCase(
      initialState = RecoveryManagerState(activeWindows = listOf(deload)),
    )
    val vm = createViewModel(
      manageRecovery = fakeUseCase,
      dispatcherProvider = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(RecoveryWindowManagerUiEvent.RequestDeleteWindow("deload_1"))
    assertEquals("deload_1", vm.uiState.value.pendingDeleteWindowId)

    vm.onEvent(RecoveryWindowManagerUiEvent.ConfirmDeleteWindow)
    advanceUntilIdle()
    assertNull(vm.uiState.value.pendingDeleteWindowId)
    assertTrue("deleteWindow(deload_1)" in fakeUseCase.recordedActions)
  }
}
