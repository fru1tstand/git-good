package me.fru1t.gitgood.feature.workout.swap

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSectionAggregate
import me.fru1t.gitgood.core.contracts.workout.PredictedSetTarget
import me.fru1t.gitgood.core.contracts.workout.SwapCandidate
import me.fru1t.gitgood.core.contracts.workout.SwapFilters
import me.fru1t.gitgood.core.contracts.workout.SwapScope
import me.fru1t.gitgood.core.model.Draft
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeDraftStore
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeApplySwapUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SmartSwapViewModelTest {

  private fun seedDraft(isSupersetGroup: Boolean, completedCount: Int = 1, uncompletedCount: Int = 2): DraftAggregate {
    val snapshot = SyntheticFixtures.stationSnapshot()
    val sets = (0 until (completedCount + uncompletedCount)).map { idx ->
      val done = idx < completedCount
      DraftSet(
        id = "set_$idx",
        draftExerciseId = "dex_1",
        sequenceIndex = idx,
        exerciseVersionId = "ex_src_v1",
        plannedAnchor = 60.0,
        plannedReactive = 10,
        isCompleted = done,
        stationSnapshot = snapshot,
      )
    }
    return DraftAggregate(
      draft = Draft(
        id = "draft_1",
        state = DraftState.ACTIVE,
        originType = OriginType.TEMPLATE,
        originLocalDate = SyntheticFixtures.DEFAULT_DATE,
        startedAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS,
        lastActivityAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS,
      ),
      sections = listOf(
        DraftSectionAggregate(
          section = DraftSection(
            id = "sec_1",
            draftId = "draft_1",
            sortOrder = 0,
            isSupersetGroup = isSupersetGroup,
          ),
          exercises = listOf(
            DraftExerciseAggregate(
              exercise = DraftExercise(
                id = "dex_1",
                sectionId = "sec_1",
                exerciseId = "ex_src",
                exerciseVersionId = "ex_src_v1",
                sortOrder = 0,
                stationSnapshot = snapshot,
              ),
              sets = sets,
            ),
          ),
        ),
      ),
    )
  }

  private fun sampleCandidates(): List<SwapCandidate> = listOf(
    SwapCandidate(
      exerciseId = "ex_alt_1",
      canonicalName = "Synthetic Dumbbell Bench Press",
      overlapScorePct = 92.4,
      sameFamily = true,
      sameSubRegion = true,
      equipmentType = EquipmentType.DUMBBELL,
      isHidden = false,
      predictedTarget = PredictedSetTarget(
        predictedAnchor = 50.0,
        predictedReactive = 10,
        predictionTier = 1,
      ),
      activeInjuryFlag = false,
      activeInjurySwapRecommended = true,
    ),
    SwapCandidate(
      exerciseId = "ex_alt_0",
      canonicalName = "Synthetic Cable Fly",
      overlapScorePct = 68.0,
      sameFamily = false,
      sameSubRegion = true,
      equipmentType = EquipmentType.CABLE,
      isHidden = false,
      predictedTarget = PredictedSetTarget(
        predictedAnchor = null,
        predictedReactive = null,
        predictionTier = 0,
      ),
      activeInjuryFlag = true,
      activeInjurySwapRecommended = false,
    ),
  )

  private fun createViewModel(
    draftSetId: String = "set_1",
    applySwap: FakeApplySwapUseCase = FakeApplySwapUseCase(AppResult.Ok(sampleCandidates())),
    draftStore: FakeDraftStore = FakeDraftStore(seedDraft(isSupersetGroup = true)),
    exerciseStore: FakeExerciseStore = FakeExerciseStore(),
    prefsStore: FakePreferencesStore = FakePreferencesStore(UserPreferences(unitSystem = UnitSystem.METRIC)),
    dispatcher: FakeDispatcherProvider = FakeDispatcherProvider(StandardTestDispatcher()),
  ): SmartSwapViewModel = SmartSwapViewModel(
    applySwapUseCase = applySwap,
    draftStore = draftStore,
    exerciseStore = exerciseStore,
    preferencesStore = prefsStore,
    dispatchers = dispatcher,
    savedStateHandle = SavedStateHandle(mapOf("draftSetId" to draftSetId)),
  )

  @Test
  fun loadsRankedCandidatesAndAppliesFiltersWith100msDebouncedSearch() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    val applySwap = FakeApplySwapUseCase(AppResult.Ok(sampleCandidates()))
    val vm = createViewModel(
      applySwap = applySwap,
      dispatcher = FakeDispatcherProvider(testDispatcher),
    )
    advanceUntilIdle()

    val state = vm.uiState.value
    assertEquals(2, state.remainingUncompletedSetsCount)
    assertTrue(state.inheritsSupersetGroup)
    val content = (state.loadState as UiLoadState.Success).data
    assertEquals(2, content.candidates.size)
    assertEquals("92% Overlap", content.candidates[0].overlapLabel)
    assertEquals("Tier 1 · 50 kg × 10", content.candidates[0].targetPreviewLabel)
    assertTrue(content.candidates[0].activeInjurySwapRecommended)
    assertEquals("Tier 0 · No baseline yet", content.candidates[1].targetPreviewLabel)
    assertTrue(content.candidates[1].isTier0NoBaseline)

    vm.onEvent(SmartSwapUiEvent.SameFamilyToggled)
    vm.onEvent(SmartSwapUiEvent.SameSubRegionToggled)
    vm.onEvent(SmartSwapUiEvent.EquipmentFilterToggled(EquipmentType.DUMBBELL))
    vm.onEvent(SmartSwapUiEvent.ShowHiddenToggled)
    advanceUntilIdle()

    val lastFilter = applySwap.recordedCandidateQueries.last().second
    assertEquals(
      SwapFilters(
        query = "",
        sameFamilyOnly = true,
        sameSubRegionOnly = true,
        equipmentFilter = EquipmentType.DUMBBELL,
        showHidden = true,
      ),
      lastFilter,
    )

    val countBeforeSearch = applySwap.recordedCandidateQueries.size
    vm.onEvent(SmartSwapUiEvent.SearchQueryChanged("Cable"))
    advanceTimeBy(50)
    runCurrent()
    assertEquals(countBeforeSearch, applySwap.recordedCandidateQueries.size)

    advanceTimeBy(50)
    runCurrent()
    assertEquals("Cable", applySwap.recordedCandidateQueries.last().second.query)

    vm.onEvent(SmartSwapUiEvent.ClearFiltersClicked)
    advanceUntilIdle()
    assertFalse(vm.uiState.value.hasActiveFilters)
    assertEquals("", applySwap.recordedCandidateQueries.last().second.query)
  }

  @Test
  fun step1ToStep2AndBackToCandidatesAndBothSwapScopesWork() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    val applySwap = FakeApplySwapUseCase(AppResult.Ok(sampleCandidates()))
    val vm = createViewModel(
      draftSetId = "set_1",
      applySwap = applySwap,
      dispatcher = FakeDispatcherProvider(testDispatcher),
    )

    vm.effects.test {
      advanceUntilIdle()

      // Step 1 -> Step 2 (Tier 1 candidate)
      vm.onEvent(SmartSwapUiEvent.CandidateSelected("ex_alt_1"))
      assertEquals(SmartSwapStep.CONFIRMATION, vm.uiState.value.step)
      assertNull(vm.uiState.value.selectedScope)

      // Confirm without scope does nothing
      vm.onEvent(SmartSwapUiEvent.ConfirmSwapClicked)
      advanceUntilIdle()
      assertTrue(applySwap.recordedApplies.isEmpty())

      // Back to candidates
      vm.onEvent(SmartSwapUiEvent.BackToCandidatesClicked)
      assertEquals(SmartSwapStep.CANDIDATE_LIST, vm.uiState.value.step)
      assertNull(vm.uiState.value.selectedCandidate)

      // Select Tier 0 candidate and apply THIS_SET_ONLY
      vm.onEvent(SmartSwapUiEvent.CandidateSelected("ex_alt_0"))
      assertTrue(vm.uiState.value.selectedCandidate?.isTier0NoBaseline == true)
      vm.onEvent(SmartSwapUiEvent.ScopeSelected(SwapScope.THIS_SET_ONLY))
      vm.onEvent(SmartSwapUiEvent.ConfirmSwapClicked)
      advanceUntilIdle()

      assertEquals(
        listOf(Triple("set_1", "ex_alt_0", SwapScope.THIS_SET_ONLY)),
        applySwap.recordedApplies,
      )
      assertEquals(SmartSwapUiEffect.SwapCompleted, awaitItem())

      // Apply REMAINING_SETS
      vm.onEvent(SmartSwapUiEvent.CandidateSelected("ex_alt_1"))
      vm.onEvent(SmartSwapUiEvent.ScopeSelected(SwapScope.REMAINING_SETS))
      vm.onEvent(SmartSwapUiEvent.ConfirmSwapClicked)
      advanceUntilIdle()

      assertEquals(
        Triple("set_1", "ex_alt_1", SwapScope.REMAINING_SETS),
        applySwap.recordedApplies.last(),
      )
      assertEquals(SmartSwapUiEffect.SwapCompleted, awaitItem())
    }
  }

  @Test
  fun candidateQueryErrorAndApplyErrorSurfaceCleanly() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    val applySwap = FakeApplySwapUseCase(
      candidatesResult = AppResult.Err(AppError.NotFound("DraftSet", "missing")),
    )
    val vm = createViewModel(
      draftSetId = "missing",
      applySwap = applySwap,
      dispatcher = FakeDispatcherProvider(testDispatcher),
    )
    advanceUntilIdle()

    assertTrue(vm.uiState.value.loadState is UiLoadState.Error)

    applySwap.candidatesResult = AppResult.Ok(sampleCandidates())
    applySwap.applyResult = AppResult.Err(AppError.ValidationError("draftSetId", "Completed set"))
    vm.onEvent(SmartSwapUiEvent.RetryLoad)
    advanceUntilIdle()

    vm.onEvent(SmartSwapUiEvent.CandidateSelected("ex_alt_1"))
    vm.onEvent(SmartSwapUiEvent.ScopeSelected(SwapScope.THIS_SET_ONLY))
    vm.onEvent(SmartSwapUiEvent.ConfirmSwapClicked)
    advanceUntilIdle()

    assertTrue(vm.uiState.value.applyError?.contains("Completed set") == true)
    assertEquals(SmartSwapStep.CONFIRMATION, vm.uiState.value.step)
  }

  @Test
  fun defaultSameFamilyOnlyNavArg_initializesSameFamilyFilterTrue() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    val applySwap = FakeApplySwapUseCase(AppResult.Ok(sampleCandidates()))
    val vm = SmartSwapViewModel(
      applySwapUseCase = applySwap,
      draftStore = FakeDraftStore(seedDraft(isSupersetGroup = false)),
      exerciseStore = FakeExerciseStore(),
      preferencesStore = FakePreferencesStore(UserPreferences(unitSystem = UnitSystem.METRIC)),
      dispatchers = FakeDispatcherProvider(testDispatcher),
      savedStateHandle = SavedStateHandle(
        mapOf(
          "draftSetId" to "set_1",
          "defaultSameFamilyOnly" to true,
        ),
      ),
    )
    advanceUntilIdle()

    assertTrue(vm.uiState.value.sameFamilyOnly)
    assertTrue(applySwap.recordedCandidateQueries.first().second.sameFamilyOnly)
  }

  @Test
  fun groupsSameFamilyAndCrossFamilyCandidatesAndSurfacesHiddenCount() = runTest {
    val testDispatcher = StandardTestDispatcher(testScheduler)
    val candidates = sampleCandidates() + SwapCandidate(
      exerciseId = "ex_hidden_alt",
      canonicalName = "Hidden Floor Press",
      familyId = "fam_press",
      familyName = "Horizontal Press",
      overlapScorePct = 85.0,
      sameFamily = true,
      sameSubRegion = true,
      equipmentType = EquipmentType.BARBELL,
      isHidden = true,
      predictedTarget = PredictedSetTarget(predictionTier = 0),
    )
    val applySwap = FakeApplySwapUseCase(AppResult.Ok(candidates))
    val vm = createViewModel(
      applySwap = applySwap,
      dispatcher = FakeDispatcherProvider(testDispatcher),
    )
    advanceUntilIdle()

    val state = vm.uiState.value
    assertEquals(1, state.hiddenMatchCount)
    val content = (state.loadState as UiLoadState.Success).data
    assertTrue(content.sameFamilyCandidates.any { it.exerciseId == "ex_alt_1" })
    assertTrue(content.muscleSections.isNotEmpty())
  }
}
