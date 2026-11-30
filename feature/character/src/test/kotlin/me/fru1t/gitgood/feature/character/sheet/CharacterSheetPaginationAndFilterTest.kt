package me.fru1t.gitgood.feature.character.sheet

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.character.LocalizedAchievementItem
import me.fru1t.gitgood.core.model.AchievementCatalog
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.UnitSystem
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
class CharacterSheetPaginationAndFilterTest {

  @Test
  fun bodyweightAndLedger_paginate50PerPageKeysetAndFilter() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val baseDate = SyntheticFixtures.DEFAULT_DATE
    val bwRecords = (1..60).map { idx ->
      SyntheticFixtures.bodyweightRecord(
        id = "bw_%03d".format(idx),
        localDate = baseDate.minusDays(idx.toLong()),
        createdAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS - idx * 1_000L,
        rawValue = 170.0 + idx * 0.1,
        unit = WeightUnit.LB,
      )
    }
    val ledgerEntries = (1..60).map { idx ->
      SyntheticFixtures.ledgerEntry(
        id = "led_%03d".format(idx),
        localDate = baseDate.minusDays(idx.toLong()),
        createdAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS - idx * 1_000L,
        sourceType = if (idx % 2 == 0) LedgerSourceType.COMMIT else LedgerSourceType.BODYWEIGHT_CHECKIN,
        bucket = if (idx % 2 == 0) XpBucket.A else XpBucket.B,
        xpDelta = 20,
        commitId = if (idx % 2 == 0) "commit_1" else null,
        segmentId = if (idx % 2 == 0) "commit_1_seg_0" else null,
        description = "Entry $idx",
      )
    }

    val vm = CharacterSheetViewModel(
      observeCharacterUseCase = FakeObserveCharacterUseCase(),
      ledgerStore = FakeLedgerStore(initialEntries = ledgerEntries),
      bodyweightStore = FakeBodyweightStore(initialRecords = bwRecords),
      logBodyweightUseCase = FakeLogBodyweightUseCase(),
      commitStore = FakeCommitStore(initialCommits = listOf(SyntheticFixtures.commitAggregate("commit_1"))),
      preferencesStore = FakePreferencesStore(),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    val page1 = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(50, page1.bodyweightItems.size)
    assertTrue(page1.bodyweightHasMore)
    assertEquals(50, page1.ledgerItems.size)
    assertTrue(page1.ledgerHasMore)

    vm.onEvent(CharacterSheetUiEvent.LoadMoreBodyweight)
    vm.onEvent(CharacterSheetUiEvent.LoadMoreLedger)
    advanceUntilIdle()

    val page2 = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(60, page2.bodyweightItems.size)
    assertFalse(page2.bodyweightHasMore)
    assertEquals(60, page2.ledgerItems.size)
    assertFalse(page2.ledgerHasMore)

    vm.onEvent(CharacterSheetUiEvent.LedgerBucketFilterSelected(LedgerBucketFilter.BUCKET_B))
    advanceUntilIdle()
    val filtered = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertEquals(30, filtered.ledgerItems.size)
    assertTrue(filtered.ledgerItems.all { it.bucketLabel == "Bucket B" })

    vm.onEvent(CharacterSheetUiEvent.LedgerSourceFilterSelected(LedgerSourceType.COMMIT))
    advanceUntilIdle()
    val emptyFiltered = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(emptyFiltered.ledgerItems.isEmpty())
  }

  @Test
  fun achievements_localizeImperialVsMetricAndFilterCorrectly() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val heavyDef = AchievementCatalog.byId(AchievementId.HEAVY_HAULER)
    val cardioDef = AchievementCatalog.byId(AchievementId.IM_GONNA_BE)
    val firstCommitDef = AchievementCatalog.byId(AchievementId.FIRST_COMMIT)

    val baseSheet = FakeObserveCharacterUseCase.defaultSheetState().copy(
      achievements = listOf(
        LocalizedAchievementItem(
          definition = firstCommitDef,
          progress = AchievementProgress(AchievementId.FIRST_COMMIT, completionCount = 1, currentSiProgress = 1.0, nextSiTarget = 1.0),
          localizedDescription = firstCommitDef.description,
          progressFraction = 1.0,
        ),
        LocalizedAchievementItem(
          definition = heavyDef,
          progress = AchievementProgress(AchievementId.HEAVY_HAULER, completionCount = 0, currentSiProgress = 22_679.5, nextSiTarget = heavyDef.targetSi),
          localizedDescription = heavyDef.description,
          progressFraction = 0.5,
        ),
        LocalizedAchievementItem(
          definition = cardioDef,
          progress = AchievementProgress(AchievementId.IM_GONNA_BE, completionCount = 1, currentSiProgress = cardioDef.targetSi, nextSiTarget = cardioDef.targetSi * 2),
          localizedDescription = cardioDef.description,
          progressFraction = 0.0,
        ),
      ),
    )

    val prefs = FakePreferencesStore()
    val vm = CharacterSheetViewModel(
      observeCharacterUseCase = FakeObserveCharacterUseCase(baseSheet),
      ledgerStore = FakeLedgerStore(),
      bodyweightStore = FakeBodyweightStore(),
      logBodyweightUseCase = FakeLogBodyweightUseCase(),
      commitStore = FakeCommitStore(),
      preferencesStore = prefs,
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    val imperialData = (vm.uiState.value.loadState as UiLoadState.Success).data
    val imperialHeavy = imperialData.achievements.first { it.id == AchievementId.HEAVY_HAULER }
    val imperialCardio = imperialData.achievements.first { it.id == AchievementId.IM_GONNA_BE }
    assertTrue(imperialHeavy.description.contains("100k lb"))
    assertTrue(imperialHeavy.progressLabel.contains("100k lb"))
    assertTrue(imperialCardio.description.contains("500 mi"))

    prefs.updatePreferences { it.copy(unitSystem = UnitSystem.METRIC) }
    advanceUntilIdle()

    val metricData = (vm.uiState.value.loadState as UiLoadState.Success).data
    val metricHeavy = metricData.achievements.first { it.id == AchievementId.HEAVY_HAULER }
    val metricCardio = metricData.achievements.first { it.id == AchievementId.IM_GONNA_BE }
    assertTrue(metricHeavy.description.contains("45k kg"))
    assertTrue(metricHeavy.progressLabel.contains("45k kg"))
    assertTrue(metricCardio.description.contains("800 km"))

    vm.onEvent(CharacterSheetUiEvent.AchievementFilterSelected(AchievementFilter.UNLOCKED))
    advanceUntilIdle()
    assertEquals(
      setOf(AchievementId.FIRST_COMMIT, AchievementId.IM_GONNA_BE),
      (vm.uiState.value.loadState as UiLoadState.Success).data.achievements.map { it.id }.toSet(),
    )

    vm.onEvent(CharacterSheetUiEvent.AchievementFilterSelected(AchievementFilter.LOCKED))
    advanceUntilIdle()
    assertEquals(
      listOf(AchievementId.HEAVY_HAULER),
      (vm.uiState.value.loadState as UiLoadState.Success).data.achievements.map { it.id },
    )
  }
}
