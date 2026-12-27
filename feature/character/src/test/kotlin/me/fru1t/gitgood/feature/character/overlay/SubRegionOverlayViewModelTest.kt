package me.fru1t.gitgood.feature.character.overlay

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.character.CharacterSheetState
import me.fru1t.gitgood.core.contracts.character.ObserveCharacterUseCase
import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindSummary
import me.fru1t.gitgood.core.contracts.character.SubRegionComparison
import me.fru1t.gitgood.core.contracts.datalab.SubRegionRow
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SubRegionCallerView
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.usecase.FakeObserveCharacterUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SubRegionOverlayViewModelTest {

  private fun createSavedStateHandle(
    muscleId: MajorMuscleGroup = MajorMuscleGroup.CHEST,
    callerView: SubRegionCallerView = SubRegionCallerView.CHARACTER_SHEET,
  ): SavedStateHandle = SavedStateHandle(
    mapOf(
      "muscleId" to muscleId.name,
      "callerView" to callerView.name,
    ),
  )

  private fun chestRows(): List<SubRegionRow> = listOf(
    SubRegionRow(MuscleSubRegion.MID_CHEST, targetShare = 0.45, actualShare = 0.50, deltaShare = 0.05),
    SubRegionRow(MuscleSubRegion.UPPER_CHEST, targetShare = 0.40, actualShare = 0.35, deltaShare = -0.05),
    SubRegionRow(MuscleSubRegion.LOWER_CHEST, targetShare = 0.15, actualShare = 0.15, deltaShare = 0.0),
  )

  @Test
  fun callerViewTodayHub_closeEmitsCloseToTodayHubAndDeepDiveRoutes() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val fakeUseCase = FakeObserveCharacterUseCase().apply {
      subRegionFlow.value = SubRegionComparison(
        muscleId = MajorMuscleGroup.CHEST,
        window = SubRegionWindow.DAYS_42,
        rows = chestRows(),
        l1Error = 0.10,
        recentBalanceBonusEarned = true,
      )
    }

    val vm = SubRegionOverlayViewModel(
      observeCharacterUseCase = fakeUseCase,
      savedStateHandle = createSavedStateHandle(
        muscleId = MajorMuscleGroup.CHEST,
        callerView = SubRegionCallerView.TODAY_HUB,
      ),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val state = vm.uiState.value
    assertEquals(SubRegionCallerView.TODAY_HUB, state.callerView)
    assertEquals(SubRegionWindow.DAYS_42, state.selectedWindow)
    val success = state.loadState as UiLoadState.Success
    assertEquals(3, success.data.rows.size)
    assertEquals("10.0%", success.data.l1ErrorLabel)
    assertTrue(success.data.recentBalanceBonusEarned)

    vm.effects.test {
      vm.onEvent(SubRegionOverlayUiEvent.CloseClicked)
      assertEquals(
        SubRegionOverlayUiEffect.CloseToCaller(SubRegionCallerView.TODAY_HUB),
        awaitItem(),
      )

      vm.onEvent(SubRegionOverlayUiEvent.OpenMuscleDeepDiveClicked)
      assertEquals(
        SubRegionOverlayUiEffect.NavigateToDeepDive(
          NavRoute.MuscleDeepDive(muscleId = MajorMuscleGroup.CHEST),
        ),
        awaitItem(),
      )
    }
  }

  @Test
  fun callerViewCharacterSheet_closeEmitsCloseToCharacterSheetAndWindowSwitches() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val fakeUseCase = FakeObserveCharacterUseCase().apply {
      subRegionFlow.value = SubRegionComparison(
        muscleId = MajorMuscleGroup.BACK,
        window = SubRegionWindow.DAYS_42,
        rows = listOf(
          SubRegionRow(MuscleSubRegion.LATS, targetShare = 0.40, actualShare = 0.40, deltaShare = 0.0),
        ),
        l1Error = 0.0,
      )
    }

    val vm = SubRegionOverlayViewModel(
      observeCharacterUseCase = fakeUseCase,
      savedStateHandle = createSavedStateHandle(
        muscleId = MajorMuscleGroup.BACK,
        callerView = SubRegionCallerView.CHARACTER_SHEET,
      ),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    vm.onEvent(SubRegionOverlayUiEvent.WindowSelected(SubRegionWindow.DAYS_7))
    advanceUntilIdle()
    assertEquals(SubRegionWindow.DAYS_7, vm.uiState.value.selectedWindow)
    assertEquals(
      SubRegionWindow.DAYS_7,
      (vm.uiState.value.loadState as UiLoadState.Success).data.window,
    )

    vm.onEvent(SubRegionOverlayUiEvent.WindowSelected(SubRegionWindow.SEASON))
    advanceUntilIdle()
    assertEquals(SubRegionWindow.SEASON, vm.uiState.value.selectedWindow)

    vm.effects.test {
      vm.onEvent(SubRegionOverlayUiEvent.CloseClicked)
      assertEquals(
        SubRegionOverlayUiEffect.CloseToCaller(SubRegionCallerView.CHARACTER_SHEET),
        awaitItem(),
      )
    }
  }

  @Test
  fun zeroTargetAbductors_mapsAsNonPenalizedBonusRow() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val fakeUseCase = FakeObserveCharacterUseCase().apply {
      subRegionFlow.value = SubRegionComparison(
        muscleId = MajorMuscleGroup.LEGS,
        window = SubRegionWindow.DAYS_42,
        rows = listOf(
          SubRegionRow(MuscleSubRegion.QUADS, targetShare = 0.35, actualShare = 0.35, deltaShare = 0.0),
          SubRegionRow(MuscleSubRegion.ABDUCTORS, targetShare = 0.0, actualShare = 0.08, deltaShare = 0.0),
        ),
        l1Error = 0.0,
      )
    }

    val vm = SubRegionOverlayViewModel(
      observeCharacterUseCase = fakeUseCase,
      savedStateHandle = createSavedStateHandle(
        muscleId = MajorMuscleGroup.LEGS,
        callerView = SubRegionCallerView.CHARACTER_SHEET,
      ),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    val abductors = content.rows.first { it.subRegion == MuscleSubRegion.ABDUCTORS }
    assertTrue(abductors.isBonusOnly)
    assertEquals("Bonus (0%)", abductors.deltaPercentLabel)
    assertEquals("8%", abductors.actualPercentLabel)
  }

  @Test
  fun emptyAndErrorStates_recoverOnRetry() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    var shouldThrow = true
    val delegate = FakeObserveCharacterUseCase()
    val flakyUseCase = object : ObserveCharacterUseCase {
      override fun observeSheet(): Flow<CharacterSheetState> = delegate.observeSheet()
      override fun observeSubRegionOverlay(
        muscleId: MajorMuscleGroup,
        window: SubRegionWindow,
      ): Flow<SubRegionComparison> = flow {
        if (shouldThrow) throw IllegalStateException("Sub-region error")
        emit(
          SubRegionComparison(
            muscleId = muscleId,
            window = window,
            rows = emptyList(),
            l1Error = 0.0,
          ),
        )
      }

      override fun observeRewindArchive(): Flow<List<QuarterlyRewindSummary>> =
        delegate.observeRewindArchive()

      override fun observeRewind(seasonId: SeasonId): Flow<QuarterlyRewindSnapshot?> =
        delegate.observeRewind(seasonId)

      override suspend fun markRewindViewed(seasonId: SeasonId) =
        delegate.markRewindViewed(seasonId)
    }

    val vm = SubRegionOverlayViewModel(
      observeCharacterUseCase = flakyUseCase,
      savedStateHandle = createSavedStateHandle(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Error)

    shouldThrow = false
    vm.onEvent(SubRegionOverlayUiEvent.RetryObserve)
    advanceUntilIdle()
    assertTrue(vm.uiState.value.loadState is UiLoadState.Empty)
  }
}
