package me.fru1t.gitgood.feature.workout.scrim

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.workout.PredictedSetTarget
import me.fru1t.gitgood.core.contracts.workout.QuickAddPill
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.contracts.workout.ScrimCalibrationCard
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.store.FakeExerciseStore
import me.fru1t.gitgood.core.testing.store.FakePreferencesStore
import me.fru1t.gitgood.core.testing.usecase.FakeCompleteSetUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeMutateDraftUseCase
import me.fru1t.gitgood.core.testing.usecase.FakeObserveExerciseScrimUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.workout.entry.SetEntryOverlayState
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSet
import me.fru1t.gitgood.feature.workout.sampleExerciseScrimContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseScrimActionsViewModelTest {

  @Test
  fun setEntryOverlays_openAttributesAndMetricsCleanly() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val mutateDraft = FakeMutateDraftUseCase()
    val vm = ExerciseScrimViewModel(
      observeExerciseScrimUseCase = FakeObserveExerciseScrimUseCase(sampleScrimTestContext()),
      mutateDraftUseCase = mutateDraft,
      completeSetUseCase = FakeCompleteSetUseCase(),
      exerciseStore = FakeExerciseStore(),
      preferencesStore = FakePreferencesStore(),
      timerServiceController = FakeTimerServiceController(),
      savedStateHandle = SavedStateHandle(mapOf("draftExerciseId" to "dex_1")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(ExerciseScrimUiEvent.OpenAttributesPopover("set_1"))
    val attrContent = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(attrContent.activeSetOverlay is SetEntryOverlayState.AttributesPopover)

    vm.onEvent(ExerciseScrimUiEvent.SetEntry(SetEntryUiEvent.ToggleAttribute("set_1", SetAttribute.FAILURE)))
    advanceUntilIdle()
    assertTrue(mutateDraft.recordedCalls.contains("toggleSetAttribute(set_1, FAILURE)"))

    vm.onEvent(ExerciseScrimUiEvent.OpenMetricEditor("set_1", focusAnchor = true, isCustomAchievedCompletion = false))
    val metricContent = (vm.uiState.value.loadState as UiLoadState.Success).data
    assertTrue(metricContent.activeSetOverlay is SetEntryOverlayState.MetricEditor)

    vm.onEvent(
      ExerciseScrimUiEvent.SetEntry(
        SetEntryUiEvent.SaveMetrics("set_1", false, 145.0, 8, null, null, null),
      ),
    )
    advanceUntilIdle()
    assertEquals(SetEntryOverlayState.None, (vm.uiState.value.loadState as UiLoadState.Success).data.activeSetOverlay)
  }

  @Test
  fun quickAddClicked_forwardsSelectedPinnedTupleKeyAndFormatsBwAndTier0Pills() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val mutateDraft = FakeMutateDraftUseCase()
    val ctx = sampleScrimTestContext().copy(selectedPinnedTupleKey = "tempo_s=3")
    val vm = ExerciseScrimViewModel(
      observeExerciseScrimUseCase = FakeObserveExerciseScrimUseCase(ctx),
      mutateDraftUseCase = mutateDraft,
      completeSetUseCase = FakeCompleteSetUseCase(),
      exerciseStore = FakeExerciseStore(),
      preferencesStore = FakePreferencesStore(),
      timerServiceController = FakeTimerServiceController(),
      savedStateHandle = SavedStateHandle(mapOf("draftExerciseId" to "dex_1")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(ExerciseScrimUiEvent.QuickAddClicked(QuickAddPillType.WARMUP_SINGLE))
    advanceUntilIdle()
    assertTrue(
      mutateDraft.recordedCalls.contains("addPlannedSets(dex_1, QuickAdd(pillType=WARMUP_SINGLE, pinnedTupleKey=tempo_s=3))"),
    )

    val bwPill = ScrimInputAndPreviewMapper.mapQuickAddPill(
      pill = QuickAddPill(
        type = QuickAddPillType.WARMUP_SINGLE,
        label = "Warmup (1×8)",
        previewSets = listOf(PredictedSetTarget(predictedAnchor = 0.0, predictedReactive = 8)),
        enabled = true,
      ),
      profile = MeasurementProfile.P01,
      inputUnit = InputUnit.LB,
      unitSystem = UnitSystem.IMPERIAL,
      bodyweightFraction = 1.0,
    )
    assertEquals("BW × 8r", bwPill.previewSummary)

    val tier0Pill = ScrimInputAndPreviewMapper.mapQuickAddPill(
      pill = QuickAddPill(
        type = QuickAddPillType.STRENGTH,
        label = "Strength (1×5)",
        previewSets = listOf(PredictedSetTarget(predictedAnchor = null, predictedReactive = 5)),
        enabled = true,
      ),
      profile = MeasurementProfile.P01,
      inputUnit = InputUnit.LB,
      unitSystem = UnitSystem.IMPERIAL,
      bodyweightFraction = 0.0,
    )
    assertEquals("0 lb × 5r", tier0Pill.previewSummary)
    assertEquals("0", tier0Pill.anchorValue)
    assertEquals("lb", tier0Pill.anchorUnit)
    assertEquals("5", tier0Pill.reactiveValue)
    assertEquals("reps", tier0Pill.reactiveUnit)
  }

  @Test
  fun setupNotesOverride_updatesDraftOverrideWithoutMutatingGlobalExercise_andTargetPropagationWorks() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion()
    val exStore = FakeExerciseStore(
      initialExercises = listOf(ex),
      initialVersions = listOf(ver),
      initialFamilies = listOf(SyntheticFixtures.exerciseFamily()),
    )
    val mutateDraft = FakeMutateDraftUseCase()
    val baseCtx = sampleScrimTestContext(setupNotes = "Template specific cue")
    val overrideCtx = baseCtx.copy(
      hasSetupNotesOverride = true,
      todaySets = baseCtx.todaySets + baseCtx.todaySets.first().copy(setId = "set_2", sequenceIndex = 1),
    )
    val vm = ExerciseScrimViewModel(
      observeExerciseScrimUseCase = FakeObserveExerciseScrimUseCase(overrideCtx),
      mutateDraftUseCase = mutateDraft,
      completeSetUseCase = FakeCompleteSetUseCase(),
      exerciseStore = exStore,
      preferencesStore = FakePreferencesStore(),
      timerServiceController = FakeTimerServiceController(),
      savedStateHandle = SavedStateHandle(mapOf("draftExerciseId" to "dex_1")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    vm.onEvent(ExerciseScrimUiEvent.SetupNotesChanged("Updated template cue"))
    vm.onEvent(ExerciseScrimUiEvent.SaveSetupNotes)
    advanceUntilIdle()
    assertTrue(mutateDraft.recordedCalls.contains("setExerciseSetupNotesOverride(dex_1, Updated template cue)"))
    assertEquals(ex.setupNotes, exStore.getExerciseWithVersions(ex.uuid)?.exercise?.setupNotes)

    // Saving planned target on set_1 when set_2 remains triggers propagation prompt in Scrim
    vm.onEvent(
      ExerciseScrimUiEvent.SetEntry(
        SetEntryUiEvent.SavePlannedTarget(
          setId = "set_1", anchorValue = 145.0, reactiveValue = 8,
          leftReactive = null, rightReactive = null, pinAnchor = true, pinReactive = false,
        ),
      ),
    )
    advanceUntilIdle()
    val prompt = (vm.uiState.value.loadState as UiLoadState.Success).data.targetPropagationPrompt
    assertEquals("Apply 145 lb to 1 remaining set?", prompt?.summaryLabel)

    vm.onEvent(ExerciseScrimUiEvent.ApplyTargetPropagation)
    advanceUntilIdle()
    assertTrue(mutateDraft.recordedCalls.any { it.startsWith("propagatePlannedTargetToRemainingSets(set_1") })
  }

  @Test
  fun timedCardioProfile_doesNotShowInfinityAbove30AndFormatsPaceAndDuration() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val (ex, ver) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_run",
      canonicalName = "Treadmill Run",
      profile = MeasurementProfile.P06,
    )
    val station = SyntheticFixtures.stationSnapshot()
    val ctx = sampleExerciseScrimContext(
      draftExerciseId = "dex_run",
      exerciseId = ex.uuid,
      canonicalName = ex.canonicalName,
      draftRestSeconds = 60,
      activeVersion = ver,
      stationSnapshot = station,
      targetZone = CardioZone.ZONE_2,
      todaySets = listOf(
        sampleActiveDraftSet(
          setId = "set_run_1",
          draftExerciseId = "dex_run",
          exerciseId = ex.uuid,
          exerciseCanonicalName = ex.canonicalName,
          exerciseVersionId = ver.id,
          plannedAnchor = 3.218688, // 8:20 /mi
          plannedReactive = 720, // 12:00
          stationSnapshot = station,
        ),
      ),
      calibrationCard = ScrimCalibrationCard(predictionTier = 1, sessionCount = 2),
    )
    val vm = ExerciseScrimViewModel(
      observeExerciseScrimUseCase = FakeObserveExerciseScrimUseCase(ctx),
      mutateDraftUseCase = FakeMutateDraftUseCase(),
      completeSetUseCase = FakeCompleteSetUseCase(),
      exerciseStore = FakeExerciseStore(),
      preferencesStore = FakePreferencesStore(),
      timerServiceController = FakeTimerServiceController(),
      savedStateHandle = SavedStateHandle(mapOf("draftExerciseId" to "dex_run")),
      dispatchers = FakeDispatcherProvider(dispatcher),
    )
    advanceUntilIdle()

    val content = (vm.uiState.value.loadState as UiLoadState.Success).data
    val setUi = content.todaySets.single()
    assertFalse(setUi.isTooLightReactive)
    assertEquals("12:00", setUi.reactiveValueText)
    assertEquals("8:20", setUi.anchorValueText)
    assertEquals("/mi", setUi.anchorUnitText)
  }
}
