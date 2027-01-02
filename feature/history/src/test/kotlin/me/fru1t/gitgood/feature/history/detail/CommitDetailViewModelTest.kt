package me.fru1t.gitgood.feature.history.detail

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.AmendReceipt
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBranchTemplateStore
import me.fru1t.gitgood.core.testing.store.FakeCommitStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakeLedgerStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeAmendCommitUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeCopyCommitToDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeDeleteCommitUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CommitDetailViewModelTest {

  private fun createHarness(
    commit: CommitAggregate,
    startInAmendMode: Boolean = false,
    ledgerEntries: List<LedgerEntry> = listOf(SyntheticFixtures.ledgerEntry(commitId = commit.commit.id)),
    copyUseCase: FakeCopyCommitToDraftUseCase = FakeCopyCommitToDraftUseCase(),
    amendUseCase: FakeAmendCommitUseCase = FakeAmendCommitUseCase(),
    deleteUseCase: FakeDeleteCommitUseCase = FakeDeleteCommitUseCase(),
    clock: FakeClockProvider = FakeClockProvider(),
    dispatcher: TestDispatcher,
  ): Pair<CommitDetailViewModel, SavedStateHandle> {
    val (ex1, ver1) = SyntheticFixtures.exerciseWithVersion(id = "ex_press_1", canonicalName = "Synthetic Bench")
    val (ex2, ver2) = SyntheticFixtures.exerciseWithVersion(id = "ex_row_1", canonicalName = "Synthetic Row")
    val fam = SyntheticFixtures.exerciseFamily()
    val savedStateHandle = SavedStateHandle(
      mapOf("commitId" to commit.commit.id, "startInAmendMode" to startInAmendMode),
    )
    val vm = CommitDetailViewModel(
      commitStore = FakeCommitStore(initialCommits = listOf(commit)),
      ledgerStore = FakeLedgerStore(ledgerEntries),
      exerciseStore = FakeExerciseStore(
        initialExercises = listOf(ex1, ex2),
        initialVersions = listOf(ver1, ver2),
        initialFamilies = listOf(fam),
      ),
      branchTemplateStore = FakeBranchTemplateStore(),
      preferencesStore = FakePreferencesStore(),
      amendCommitUseCase = amendUseCase,
      deleteCommitUseCase = deleteUseCase,
      copyCommitToDraftUseCase = copyUseCase,
      clockProvider = clock,
      dispatchers = FakeDispatcherProvider(dispatcher),
      savedStateHandle = savedStateHandle,
    )
    return vm to savedStateHandle
  }

  @Test
  fun multiSegmentCommit_rendersAllSegmentsAndNetXpSummaries() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val base = SyntheticFixtures.commitAggregate(commitId = "c_multi", setCount = 2)
    val seg0 = base.segments.first()
    val seg1 = seg0.copy(
      segment = seg0.segment.copy(
        id = "c_multi_seg_1",
        segmentIndex = 1,
        originType = OriginType.BLANK,
        debriefNote = "Evening finisher",
        finalizationStatus = FinalizationStatus.FINALIZED,
        templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
      ),
    )
    val multi = base.copy(segments = listOf(seg0, seg1))
    val (vm, _) = createHarness(commit = multi, dispatcher = dispatcher)
    advanceUntilIdle()

    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(2, content.segments.size)
    assertEquals("Evening finisher", content.segments[1].debriefNote)
    assertTrue(content.netXpSummaries.isNotEmpty())
  }

  @Test
  fun amendZeroSets_isBlockedWithGuardMessageAndNeverCallsAmendUseCase() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val singleSetCommit = SyntheticFixtures.commitAggregate(commitId = "c_guard", setCount = 1)
    val amendUseCase = FakeAmendCommitUseCase()
    val (vm, _) = createHarness(
      commit = singleSetCommit,
      startInAmendMode = true,
      amendUseCase = amendUseCase,
      dispatcher = dispatcher,
    )
    advanceUntilIdle()

    val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(initial.isAmendMode)
    val seg = initial.amendDraft!!.segments.first()
    val ex = seg.sections.first().exercises.first()
    val set = ex.sets.first()

    vm.onEvent(CommitDetailUiEvent.AmendDeleteSet(seg.segmentId, ex.localKey, set.localKey))
    vm.onEvent(CommitDetailUiEvent.SaveAmendClicked)
    advanceUntilIdle()

    val afterSave = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(afterSave.amendValidationError?.contains("at least 1 set") == true)
    assertTrue(amendUseCase.recordedAmends.isEmpty())
  }

  @Test
  fun closedSeasonAmend_displaysClosedSeasonBannerAndUpdatesStatusNotice() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val oldDate = LocalDate.of(2025, 11, 10)
    val oldCommit = SyntheticFixtures.commitAggregate(commitId = "c_old", localDate = oldDate, setCount = 1)
    val amendUseCase = FakeAmendCommitUseCase(
      nextResult = AppResult.Ok(
        AmendReceipt(
          commitId = "c_old",
          localDate = oldDate,
          seasonId = SeasonId.fromLocalDate(oldDate),
          isClosedSeason = true,
          xpDeltaTotal = -12,
        ),
      ),
    )
    val (vm, savedStateHandle) = createHarness(
      commit = oldCommit,
      startInAmendMode = true,
      amendUseCase = amendUseCase,
      dispatcher = dispatcher,
    )
    advanceUntilIdle()

    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(content.isClosedSeason)

    // Simulate adding an exercise via ExerciseSelector(AMEND_COMMIT)
    val segId = content.amendDraft!!.segments.first().segmentId
    vm.effects.test {
      vm.onEvent(CommitDetailUiEvent.AmendRequestAddExercise(segId))
      assertEquals(
        CommitDetailUiEffect.Navigate(NavRoute.ExerciseSelector(ExerciseSelectorMode.AMEND_COMMIT)),
        awaitItem(),
      )
      cancelAndIgnoreRemainingEvents()
    }
    savedStateHandle[NavResultKeys.RESULT_SELECTED_EXERCISE_ID] = "ex_row_1"
    advanceUntilIdle()

    vm.onEvent(CommitDetailUiEvent.SaveAmendClicked)
    advanceUntilIdle()

    assertEquals(1, amendUseCase.recordedAmends.size)
    val updated = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertFalse(updated.isAmendMode)
    assertTrue(updated.statusNotice?.contains("Lifetime XP updated") == true)
  }

  @Test
  fun copyToToday_surfacesConflictDialogAndDiscardAndCopyReplacesDraft() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val commit = SyntheticFixtures.commitAggregate(commitId = "c_copy")
    val copyUseCase = FakeCopyCommitToDraftUseCase(
      nextResult = AppResult.Err(AppError.Conflict("ACTIVE_DRAFT_EXISTS", "Active draft exists")),
    )
    val (vm, _) = createHarness(commit = commit, copyUseCase = copyUseCase, dispatcher = dispatcher)
    advanceUntilIdle()

    vm.onEvent(CommitDetailUiEvent.CopyToTodayClicked)
    advanceUntilIdle()

    val conflictState = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(conflictState.showCopyConflictDialog)

    copyUseCase.nextResult = AppResult.Ok("draft_new")
    vm.effects.test {
      vm.onEvent(CommitDetailUiEvent.ConfirmDiscardAndCopy)
      advanceUntilIdle()
      assertEquals(CommitDetailUiEffect.Navigate(NavRoute.ActiveWorkout), awaitItem())
      cancelAndIgnoreRemainingEvents()
    }
    assertEquals(listOf("c_copy" to false, "c_copy" to true), copyUseCase.recordedCopies)
  }

  @Test
  fun hardDeleteCommit_executesDeleteUseCaseAndEmitsNavigateBack() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val commit = SyntheticFixtures.commitAggregate(commitId = "c_del")
    val deleteUseCase = FakeDeleteCommitUseCase()
    val (vm, _) = createHarness(commit = commit, deleteUseCase = deleteUseCase, dispatcher = dispatcher)
    advanceUntilIdle()

    vm.onEvent(CommitDetailUiEvent.RequestDeleteCommit)
    assertNotNull((vm.uiState.value.loadState as UiLoadState.Success).data.showDeleteConfirmDialog)

    vm.effects.test {
      vm.onEvent(CommitDetailUiEvent.ConfirmDeleteCommit)
      advanceUntilIdle()
      assertEquals(CommitDetailUiEffect.NavigateBack, awaitItem())
      cancelAndIgnoreRemainingEvents()
    }
    assertEquals(listOf("c_del"), deleteUseCase.recordedCommitIds)
  }

  @Test
  fun historicalZoneSyntheticNoonAndCycleBonusLedgerBreakoutMapCorrectly() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val laDate = LocalDate.of(2027, 1, 1)
    val laZone = ZoneId.of("America/Los_Angeles")
    val eveningUtc = laDate.atTime(LocalTime.of(19, 5)).atZone(laZone).toInstant().toEpochMilli()
    val eveningBase = SyntheticFixtures.commitAggregate(
      commitId = "c_evening",
      localDate = laDate,
      createdAtUtc = eveningUtc,
      utcOffsetMinutes = -480,
      ianaZoneId = "America/Los_Angeles",
    )
    val eveningCommit = eveningBase.copy(
      commit = eveningBase.commit.copy(timestampUtc = eveningUtc),
    )
    val ledger = listOf(
      SyntheticFixtures.ledgerEntry(id = "l_a", commitId = "c_evening", bucket = XpBucket.A, xpDelta = 120),
      SyntheticFixtures.ledgerEntry(
        id = "l_b_sess",
        commitId = "c_evening",
        bucket = XpBucket.B,
        xpDelta = 40,
        description = "Session completion",
        countsTowardSeasonal = false,
      ),
      SyntheticFixtures.ledgerEntry(
        id = "l_b_cycle_1",
        commitId = "c_evening",
        bucket = XpBucket.B,
        xpDelta = 50,
        sourceType = LedgerSourceType.AMEND_DELTA,
        description = "Cycle Completion",
      ),
    )
    val (vmEvening, _) = createHarness(
      commit = eveningCommit,
      ledgerEntries = ledger,
      dispatcher = dispatcher,
    )
    advanceUntilIdle()

    val eveningContent = (vmEvening.uiState.value.loadState as UiLoadState.Success).data
    assertEquals("Jan 1, 2027 @ 7:05 PM", eveningContent.headerTitleLabel)
    assertEquals("Amend · Jan 1, 2027", eveningContent.amendHeaderTitleLabel)
    assertTrue(eveningContent.hasAmendDeltas)
    assertTrue(eveningContent.hasLifetimeOnlyEntries)
    assertTrue(eveningContent.netXpSummaries.any { it.label == "Session & Consistency" && it.netXp == 40 })
    assertTrue(eveningContent.netXpSummaries.any { it.label == "Rotation Cycle Bonus" && it.netXp == 50 })

    // Synthetic noon on IMPORT / RETRO with 0 elapsed duration omits "@ 12:00 PM"
    val noonUtc = laDate.atTime(LocalTime.of(12, 0)).atZone(laZone).toInstant().toEpochMilli()
    val retroBase = SyntheticFixtures.commitAggregate(
      commitId = "c_retro",
      localDate = laDate,
      createdAtUtc = noonUtc,
      utcOffsetMinutes = -480,
      ianaZoneId = "America/Los_Angeles",
      originType = OriginType.IMPORT,
    )
    val retroCommit = retroBase.copy(
      commit = retroBase.commit.copy(timestampUtc = noonUtc),
      segments = retroBase.segments.map { segAgg ->
        segAgg.copy(segment = segAgg.segment.copy(elapsedDurationMs = 0L))
      },
    )
    val (vmRetro, _) = createHarness(commit = retroCommit, dispatcher = dispatcher)
    advanceUntilIdle()

    val retroContent = (vmRetro.uiState.value.loadState as UiLoadState.Success).data
    assertEquals("Jan 1, 2027", retroContent.headerTitleLabel)
  }
}
