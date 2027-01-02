package me.fru1t.gitgood.feature.character.sheet

import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.character.CharacterSheetState
import me.fru1t.gitgood.core.contracts.character.ObserveCharacterUseCase
import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindSummary
import me.fru1t.gitgood.core.contracts.character.SubRegionComparison
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SubRegionCallerView
import me.fru1t.gitgood.core.contracts.workout.BodyweightSummary
import me.fru1t.gitgood.core.contracts.workout.BodyweightWriteReceipt
import me.fru1t.gitgood.core.contracts.workout.LogBodyweightUseCase
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBodyweightStore
import me.fru1t.gitgood.core.testing.store.FakeCommitStore
import me.fru1t.gitgood.core.testing.store.FakeLedgerStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeLogBodyweightUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveCharacterUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CharacterSheetViewModelTest {

  private fun createViewModel(
    characterUseCase: ObserveCharacterUseCase = FakeObserveCharacterUseCase(),
    ledgerStore: FakeLedgerStore = FakeLedgerStore(),
    bodyweightStore: FakeBodyweightStore = FakeBodyweightStore(),
    logBodyweightUseCase: LogBodyweightUseCase = FakeLogBodyweightUseCase(),
    commitStore: FakeCommitStore = FakeCommitStore(),
    preferencesStore: FakePreferencesStore = FakePreferencesStore(),
    dispatcher: TestDispatcher = StandardTestDispatcher(),
  ): CharacterSheetViewModel = CharacterSheetViewModel(
    observeCharacterUseCase = characterUseCase,
    ledgerStore = ledgerStore,
    bodyweightStore = bodyweightStore,
    logBodyweightUseCase = logBodyweightUseCase,
    commitStore = commitStore,
    preferencesStore = preferencesStore,
    dispatchers = FakeDispatcherProvider(dispatcher),
  )

  @Test
  fun initialLoad_mapsHero9MusclesAndRoutingEffects() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val q4 = SeasonId.of(2025, 4)
    val baseSheet = FakeObserveCharacterUseCase.defaultSheetState()
    val useCase = FakeObserveCharacterUseCase(
      initialSheet = baseSheet.copy(
        archivedRewinds = listOf(
          QuarterlyRewindSummary(
            seasonId = q4,
            startLocalDate = q4.startLocalDate,
            endLocalDate = q4.endLocalDate,
            finalSeasonalAthleteLevel = 9,
            totalCommits = 24,
            viewed = false,
          ),
        ),
      ),
    )

    val vm = createViewModel(characterUseCase = useCase, dispatcher = dispatcher)
    advanceUntilIdle()

    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(9, content.muscleSkillGrid.size)
    assertEquals(1, content.archivedRewinds.size)

    vm.effects.test {
      vm.onEvent(CharacterSheetUiEvent.MuscleCardClicked(MajorMuscleGroup.LEGS))
      assertEquals(
        CharacterSheetUiEffect.Navigate(
          NavRoute.SubRegionOverlay(MajorMuscleGroup.LEGS, SubRegionCallerView.CHARACTER_SHEET),
        ),
        awaitItem(),
      )

      vm.onEvent(CharacterSheetUiEvent.LogBodyweightClicked)
      assertEquals(
        CharacterSheetUiEffect.Navigate(
          NavRoute.QuickBodyweightModal(null, BodyweightCallerContext.CHARACTER_SHEET),
        ),
        awaitItem(),
      )

      vm.onEvent(CharacterSheetUiEvent.EditBodyweightClicked("bw_42"))
      assertEquals(
        CharacterSheetUiEffect.Navigate(
          NavRoute.QuickBodyweightModal("bw_42", BodyweightCallerContext.CHARACTER_SHEET),
        ),
        awaitItem(),
      )

      vm.onEvent(CharacterSheetUiEvent.RewindClicked(q4))
      assertEquals(
        CharacterSheetUiEffect.Navigate(NavRoute.QuarterlyRewind(seasonId = q4.value)),
        awaitItem(),
      )

      vm.onEvent(CharacterSheetUiEvent.RecoveryWindowsClicked)
      assertEquals(
        CharacterSheetUiEffect.Navigate(NavRoute.RecoveryWindowManager()),
        awaitItem(),
      )
    }
  }

  @Test
  fun bodyweightDeleteConfirmation_invokesUseCaseReversesXpAndRefreshesPages() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val bwRecord = SyntheticFixtures.bodyweightRecord(id = "bw_today", rawValue = 180.0)
    val bwStore = FakeBodyweightStore(initialRecords = listOf(bwRecord))
    val ledgerStore = FakeLedgerStore(
      initialEntries = listOf(
        SyntheticFixtures.ledgerEntry(
          id = "led_bw_1",
          sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN,
          bucket = XpBucket.B,
          xpDelta = 20,
          muscleId = null,
          commitId = null,
          segmentId = null,
          description = "Daily bodyweight check-in",
        ),
      ),
    )
    val logBwUseCase = object : LogBodyweightUseCase {
      val deletedIds = mutableListOf<String>()
      override suspend fun save(
        recordId: String?,
        rawValue: Double,
        unit: WeightUnit,
        localDate: java.time.LocalDate,
      ): AppResult<BodyweightWriteReceipt> = error("Not used")

      override suspend fun delete(recordId: String): AppResult<Unit> {
        deletedIds += recordId
        bwStore.deleteRecord(recordId)
        ledgerStore.appendEntries(
          listOf(
            SyntheticFixtures.ledgerEntry(
              id = "led_bw_rev",
              createdAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS + 5_000L,
              sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN,
              bucket = XpBucket.B,
              xpDelta = -20,
              muscleId = null,
              commitId = null,
              segmentId = null,
              description = "Bodyweight check-in XP reversal",
            ),
          ),
        )
        return AppResult.Ok(Unit)
      }

      override fun observeSummary(): Flow<BodyweightSummary> = flowOf(BodyweightSummary())
    }

    val vm = createViewModel(
      ledgerStore = ledgerStore,
      bodyweightStore = bwStore,
      logBodyweightUseCase = logBwUseCase,
      dispatcher = dispatcher,
    )
    advanceUntilIdle()

    val initial = (vm.uiState.value.loadState as UiLoadState.Success).data
    vm.onEvent(CharacterSheetUiEvent.RequestDeleteBodyweight(initial.bodyweightItems.first()))
    advanceUntilIdle()
    assertEquals("bw_today", vm.uiState.value.pendingDeleteBodyweight?.id)

    vm.onEvent(CharacterSheetUiEvent.ConfirmDeleteBodyweight)
    advanceUntilIdle()

    assertEquals(listOf("bw_today"), logBwUseCase.deletedIds)
    assertEquals(null, vm.uiState.value.pendingDeleteBodyweight)
    val updated = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(updated.bodyweightItems.isEmpty())
    assertEquals(2, updated.ledgerItems.size)
    assertEquals("-20 XP", updated.ledgerItems.first().xpDeltaLabel)
  }

  @Test
  fun ledgerCommitTap_routesForExistingCommitAndBlocksDeletedCommitAudit() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val existingCommit = SyntheticFixtures.commitAggregate(commitId = "commit_live")
    val ledgerStore = FakeLedgerStore(
      initialEntries = listOf(
        SyntheticFixtures.ledgerEntry(
          id = "led_live",
          createdAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS + 1000L,
          commitId = "commit_live",
          description = "Chest workout XP",
        ),
        SyntheticFixtures.ledgerEntry(
          id = "led_deleted",
          createdAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS,
          commitId = "commit_deleted",
          description = "Old workout XP",
        ),
      ),
    )

    val vm = createViewModel(
      ledgerStore = ledgerStore,
      commitStore = FakeCommitStore(initialCommits = listOf(existingCommit)),
      dispatcher = dispatcher,
    )
    advanceUntilIdle()

    val data = (vm.uiState.value.loadState as UiLoadState.Success).data
    val liveRow = data.ledgerItems.first { it.id == "led_live" }
    val deletedRow = data.ledgerItems.first { it.id == "led_deleted" }

    assertTrue(liveRow.isClickableCommit)
    assertFalse(deletedRow.isClickableCommit)
    assertTrue(deletedRow.isCommitDeleted)
    assertEquals("Deleted Workout (Audit Retained)", deletedRow.description)

    vm.effects.test {
      vm.onEvent(CharacterSheetUiEvent.LedgerRowClicked(deletedRow))
      advanceUntilIdle()
      expectNoEvents()

      vm.onEvent(CharacterSheetUiEvent.LedgerRowClicked(liveRow))
      advanceUntilIdle()
      assertEquals(
        CharacterSheetUiEffect.Navigate(NavRoute.CommitDetail(commitId = "commit_live")),
        awaitItem(),
      )
    }
  }

  @Test
  fun observeError_recoversOnRetry() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    var shouldThrow = true
    val delegate = FakeObserveCharacterUseCase()
    val flakyUseCase = object : ObserveCharacterUseCase {
      override fun observeSheet(): Flow<CharacterSheetState> = flow {
        if (shouldThrow) throw IllegalStateException("Sheet load failed")
        emit(FakeObserveCharacterUseCase.defaultSheetState())
      }

      override fun observeSubRegionOverlay(muscleId: MajorMuscleGroup, window: SubRegionWindow): Flow<SubRegionComparison> =
        delegate.observeSubRegionOverlay(muscleId, window)

      override fun observeRewindArchive(): Flow<List<QuarterlyRewindSummary>> = delegate.observeRewindArchive()
      override fun observeRewind(seasonId: SeasonId): Flow<QuarterlyRewindSnapshot?> = delegate.observeRewind(seasonId)
      override suspend fun markRewindViewed(seasonId: SeasonId) = delegate.markRewindViewed(seasonId)
    }

    val vm = createViewModel(characterUseCase = flakyUseCase, dispatcher = dispatcher)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Error)

    shouldThrow = false
    vm.onEvent(CharacterSheetUiEvent.RetryObserve)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Success)
  }
}
