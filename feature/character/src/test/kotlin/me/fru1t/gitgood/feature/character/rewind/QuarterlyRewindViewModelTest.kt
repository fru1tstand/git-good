package me.fru1t.gitgood.feature.character.rewind

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindSummary
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.RewindHighlights
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeObserveCharacterUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class QuarterlyRewindViewModelTest {

  private fun snapshot(
    seasonId: SeasonId,
    viewed: Boolean = false,
    tonnageKg: Double = 45_359.0,
    cardioMeters: Double = 10_000.0,
  ): QuarterlyRewindSnapshot = QuarterlyRewindSnapshot(
    seasonId = seasonId,
    startLocalDate = seasonId.startLocalDate,
    endLocalDate = seasonId.endLocalDate,
    viewed = viewed,
    finalSeasonalAthleteLevel = 12,
    totalSeasonalXp = 14_500,
    muscleFinalLevels = MajorMuscleGroup.entries.associateWith { 5 },
    totalCommits = 32,
    totalWorkingSets = 240,
    totalEffectiveTonnageSi = tonnageKg,
    totalCardioDistanceSi = cardioMeters,
    longestEffectiveStreak = 18.0,
    completedBranchCyclesCount = 3,
    highlights = RewindHighlights(
      topPrs = listOf("Synthetic Bench Press 100 kg x 5"),
      capacityHighMuscles = listOf(MajorMuscleGroup.CHEST),
      nonagonShares = mapOf(MajorMuscleGroup.CHEST to 0.25),
      unlockedAchievements = listOf(AchievementId.FIRST_COMMIT),
    ),
    generatedAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS,
  )

  private fun summary(snap: QuarterlyRewindSnapshot): QuarterlyRewindSummary =
    QuarterlyRewindSummary(
      seasonId = snap.seasonId,
      startLocalDate = snap.startLocalDate,
      endLocalDate = snap.endLocalDate,
      finalSeasonalAthleteLevel = snap.finalSeasonalAthleteLevel,
      totalCommits = snap.totalCommits,
      viewed = snap.viewed,
    )

  @Test
  fun preFirstQuarter_rendersEmptyStateWithoutMarkingViewed() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val useCase = FakeObserveCharacterUseCase()
    val vm = QuarterlyRewindViewModel(
      observeCharacterUseCase = useCase,
      preferencesStore = FakePreferencesStore(),
      savedStateHandle = SavedStateHandle(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val state = vm.uiState.value
    assertTrue(state.availableSeasons.isEmpty())
    val empty = state.loadState as UiLoadState.Empty
    assertEquals("No archived Quarterly Rewinds yet", empty.message)
    assertTrue(useCase.viewedRewindSeasonIds.isEmpty())
  }

  @Test
  fun defaultSeason_picksMostRecentMarksViewedAndSwitchesSeasonsWithUnits() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val q3 = SeasonId.of(2025, 3)
    val q4 = SeasonId.of(2025, 4)
    val snapQ3 = snapshot(q3, viewed = true, tonnageKg = 20_000.0, cardioMeters = 5_000.0)
    val snapQ4 = snapshot(q4, viewed = false, tonnageKg = 45_359.0, cardioMeters = 10_000.0)

    val useCase = FakeObserveCharacterUseCase().apply {
      rewindsFlow.value = mapOf(q3 to snapQ3, q4 to snapQ4)
      rewindArchiveFlow.value = listOf(summary(snapQ3), summary(snapQ4))
    }
    val prefs = FakePreferencesStore()

    val vm = QuarterlyRewindViewModel(
      observeCharacterUseCase = useCase,
      preferencesStore = prefs,
      savedStateHandle = SavedStateHandle(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    assertEquals(q4, vm.uiState.value.selectedSeason)
    assertEquals(listOf(q4, q3), vm.uiState.value.availableSeasons)
    assertTrue(useCase.viewedRewindSeasonIds.contains(q4))
    assertTrue(useCase.rewindsFlow.value.getValue(q4).viewed)

    val imperialData = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals("100k lb", imperialData.tonnageLabel)
    assertTrue(imperialData.cardioDistanceLabel.endsWith("mi"))

    // Switch to METRIC and verify unit localization
    prefs.updatePreferences { it.copy(unitSystem = UnitSystem.METRIC) }
    advanceUntilIdle()
    val metricData = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals("45k kg", metricData.tonnageLabel)
    assertEquals("10 km", metricData.cardioDistanceLabel)

    // Switch season to Q3
    vm.onEvent(QuarterlyRewindUiEvent.SeasonSelected(q3))
    advanceUntilIdle()
    assertEquals(q3, vm.uiState.value.selectedSeason)
    assertEquals("20k kg", (vm.uiState.value.loadState as UiLoadState.Success).data.tonnageLabel)

    vm.effects.test {
      vm.onEvent(QuarterlyRewindUiEvent.CloseClicked)
      assertEquals(QuarterlyRewindUiEffect.NavigateBack, awaitItem())
    }
  }

  @Test
  fun missingExplicitSeasonSnapshot_rendersError() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val vm = QuarterlyRewindViewModel(
      observeCharacterUseCase = FakeObserveCharacterUseCase(),
      preferencesStore = FakePreferencesStore(),
      savedStateHandle = SavedStateHandle(mapOf("seasonId" to "2025-Q2")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )

    advanceUntilIdle()
    val error = vm.uiState.value.loadState as UiLoadState.Error
    assertTrue(error.message.contains("2025-Q2"))
  }
}
